package com.campus.market.service;

import com.campus.market.domain.NotificationType;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Report;
import com.campus.market.domain.ReportStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.PermissionException;
import com.campus.market.exception.ValidationException;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.TimeProvider;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** 举报与违规处置服务。 */
public final class ReportService {

  private static final Duration REPORT_DEDUPLICATION_WINDOW = Duration.ofHours(24);

  private final MarketData data;
  private final TimeProvider time;
  private final AccessGuard guard;
  private final NotificationService notifications;
  private final AuditService audit;
  private final ReservationService reservations;

  public ReportService(
      MarketData data,
      TimeProvider time,
      AccessGuard guard,
      NotificationService notifications,
      AuditService audit,
      ReservationService reservations) {
    this.data = data;
    this.time = time;
    this.guard = guard;
    this.notifications = notifications;
    this.audit = audit;
    this.reservations = reservations;
  }

  /** 买家或卖家举报商品。同一举报人 24 小时内相同说明的重复举报返回原记录。 */
  public Report submit(long reporterId, long productId, String reason, String detail) {
    synchronized (data) {
      final User reporter = guard.requireRole(reporterId, Role.BUYER, Role.SELLER);
      Product product =
          data.findProduct(productId).orElseThrow(() -> new NotFoundException("举报的商品不存在"));
      if (product.getSellerId() == reporterId) {
        throw new PermissionException("不能举报自己发布的商品");
      }
      if (product.isViolationFlag()) {
        throw new ConflictException("该商品已被确认违规并隐藏");
      }
      if (product.getStatus() != ProductStatus.PUBLISHED
          && product.getStatus() != ProductStatus.RESERVED
          && product.getStatus() != ProductStatus.SOLD) {
        throw new ConflictException("当前商品状态不支持举报");
      }
      final String cleanReason = Validators.requireText(reason, "举报原因", 2, 50);
      String cleanDetail = Validators.requireText(detail, "举报说明", 5, 500);
      LocalDateTime now = time.now();
      Optional<Report> sameProduct =
          data.getReports().stream()
              .filter(report -> report.getProductId() == productId)
              .filter(report -> report.getReporterId() == reporterId)
              .filter(
                  report -> !report.getCreatedAt().isBefore(now.minus(REPORT_DEDUPLICATION_WINDOW)))
              .findFirst();
      if (sameProduct.isPresent()) {
        Report existing = sameProduct.get();
        if (existing.getStatus() == ReportStatus.PENDING
            || existing.getDetail().equals(cleanDetail)) {
          return existing;
        }
      }
      Report report = new Report();
      report.setReportId(data.nextId("report"));
      report.setProductId(productId);
      report.setReporterId(reporterId);
      report.setReason(cleanReason);
      report.setDetail(cleanDetail);
      report.setStatus(ReportStatus.PENDING);
      report.setVersion(1);
      report.setCreatedAt(now);
      data.getReports().add(report);
      data.save();
      audit.record(
          reporterId,
          reporter.getUsername(),
          reporter.getRole(),
          "REPORT",
          report.getReportId(),
          "SUBMIT_REPORT",
          "SUCCESS",
          "举报商品 " + productId + "，原因：" + cleanReason);
      return report;
    }
  }

  public List<Report> pendingReports(long adminId) {
    synchronized (data) {
      guard.requireRole(adminId, Role.ADMIN);
      return data.getReports().stream()
          .filter(report -> report.getStatus() == ReportStatus.PENDING)
          .sorted(Comparator.comparing(Report::getCreatedAt).thenComparingLong(Report::getReportId))
          .toList();
    }
  }

  public List<Report> allReports(long adminId) {
    synchronized (data) {
      guard.requireRole(adminId, Role.ADMIN);
      return data.getReports().stream()
          .sorted(
              Comparator.comparing(Report::getCreatedAt)
                  .thenComparingLong(Report::getReportId)
                  .reversed())
          .toList();
    }
  }

  public List<Report> reportsForProduct(long productId) {
    synchronized (data) {
      return data.getReports().stream()
          .filter(report -> report.getProductId() == productId)
          .toList();
    }
  }

  /** 管理员处理举报。确认违规时，未售出商品转为违规下架并取消有效预约；已售出商品仅增加违规标记。 */
  public Report handle(
      long adminId, long reportId, ReportStatus decision, String note, int reportVersion) {
    if (decision != ReportStatus.REJECTED && decision != ReportStatus.CONFIRMED) {
      throw new ValidationException("处理结论只能是驳回或确认违规");
    }
    synchronized (data) {
      final User admin = guard.requireRole(adminId, Role.ADMIN);
      Report report = data.findReport(reportId).orElseThrow(() -> new NotFoundException("举报不存在"));
      if (report.getStatus() != ReportStatus.PENDING) {
        throw new ConflictException("该举报已处理，请刷新列表");
      }
      if (report.getVersion() != reportVersion) {
        throw new ConflictException("举报记录已被其他管理员处理，请刷新后重试");
      }
      final Product product =
          data.findProduct(report.getProductId())
              .orElseThrow(() -> new NotFoundException("举报关联的商品不存在"));
      String cleanNote = Validators.optionalText(note, "处理说明", 200);
      report.setStatus(decision);
      report.setHandlerId(adminId);
      report.setHandleNote(cleanNote);
      report.setHandledAt(time.now());
      report.setVersion(report.getVersion() + 1);
      if (decision == ReportStatus.REJECTED) {
        notifications.notify(
            report.getReporterId(),
            NotificationType.REPORT,
            "举报已驳回",
            "你对商品《" + product.getTitle() + "》的举报经核实不成立。",
            "REPORT",
            reportId,
            "REPORT_REJECTED:" + reportId);
        audit.record(
            adminId,
            admin.getUsername(),
            Role.ADMIN,
            "REPORT",
            reportId,
            "REJECT_REPORT",
            "SUCCESS",
            "驳回举报：" + cleanNote);
      } else {
        boolean sold = product.getStatus() == ProductStatus.SOLD;
        if (sold) {
          product.setViolationFlag(true);
          product.setVersion(product.getVersion() + 1);
          product.setUpdatedAt(time.now());
          notifications.notify(
              product.getSellerId(),
              NotificationType.REPORT,
              "已售出商品被确认违规",
              "商品《" + product.getTitle() + "》被确认违规，已从前台隐藏；交易状态保持已售出。",
              "PRODUCT",
              product.getProductId(),
              "SOLD_VIOLATION:" + product.getProductId());
        } else {
          product.setStatus(ProductStatus.VIOLATED_OFF);
          product.setViolationFlag(true);
          product.setVersion(product.getVersion() + 1);
          product.setUpdatedAt(time.now());
          data.activeReservationForProduct(product.getProductId())
              .ifPresent(
                  reservation ->
                      reservations.cancelForViolation(
                          reservation.getReservationId(), adminId, admin.getUsername()));
          notifications.notify(
              product.getSellerId(),
              NotificationType.REPORT,
              "商品因违规被下架",
              "商品《" + product.getTitle() + "》被确认违规并已下架。",
              "PRODUCT",
              product.getProductId(),
              "PRODUCT_VIOLATED:" + product.getProductId());
        }
        notifications.notify(
            report.getReporterId(),
            NotificationType.REPORT,
            "举报已确认",
            "你对商品《" + product.getTitle() + "》的举报已确认违规，感谢你的反馈。",
            "REPORT",
            reportId,
            "REPORT_CONFIRMED:" + reportId);
        audit.record(
            adminId,
            admin.getUsername(),
            Role.ADMIN,
            "REPORT",
            reportId,
            "CONFIRM_REPORT",
            "SUCCESS",
            "确认违规，商品 " + product.getProductId() + (sold ? " 增加违规标记" : " 违规下架"));
      }
      data.save();
      return report;
    }
  }

  /**
   * 管理员停用卖家账号，并级联下架该卖家待审核、已发布、已预约商品，取消有效预约。
   *
   * @return 受影响商品数量
   */
  public int disableSeller(long adminId, long sellerId, String reason) {
    synchronized (data) {
      final User admin = guard.requireRole(adminId, Role.ADMIN);
      User seller = data.findUser(sellerId).orElseThrow(() -> new NotFoundException("卖家账号不存在"));
      if (seller.getRole() != Role.SELLER) {
        throw new ValidationException("只能停用卖家账号");
      }
      if (seller.getStatus() == com.campus.market.domain.AccountStatus.DISABLED) {
        throw new ConflictException("该卖家账号已是停用状态");
      }
      String cleanReason = Validators.requireText(reason, "停用原因", 2, 200);
      seller.setStatus(com.campus.market.domain.AccountStatus.DISABLED);
      int affected = 0;
      for (Product product : data.getProducts()) {
        if (product.getSellerId() != sellerId) {
          continue;
        }
        boolean shouldOff =
            product.getStatus() == ProductStatus.PENDING_REVIEW
                || product.getStatus() == ProductStatus.PUBLISHED
                || product.getStatus() == ProductStatus.RESERVED;
        if (shouldOff) {
          product.setStatus(ProductStatus.VIOLATED_OFF);
          product.setViolationFlag(true);
          product.setVersion(product.getVersion() + 1);
          product.setUpdatedAt(time.now());
          affected++;
          data.activeReservationForProduct(product.getProductId())
              .ifPresent(
                  reservation ->
                      reservations.cancelForViolation(
                          reservation.getReservationId(), adminId, admin.getUsername()));
        }
        for (ReviewTask task : data.getReviewTasks()) {
          if (task.getProductId() == product.getProductId()
              && task.getStatus() == ReviewStatus.PENDING) {
            task.setStatus(ReviewStatus.REJECTED);
            task.setRejectReason("卖家账号被停用");
            task.setReviewerId(adminId);
            task.setReviewedAt(time.now());
          }
        }
      }
      notifications.notify(
          sellerId,
          NotificationType.ACCOUNT,
          "账号已被停用",
          "你的卖家账号已被停用，原因：" + cleanReason + "。相关商品已下架。",
          "USER",
          sellerId,
          "SELLER_DISABLED:" + sellerId);
      audit.record(
          adminId,
          admin.getUsername(),
          Role.ADMIN,
          "USER",
          sellerId,
          "DISABLE_SELLER",
          "SUCCESS",
          "停用卖家并下架 " + affected + " 件商品，原因：" + cleanReason);
      data.save();
      return affected;
    }
  }

  public Report report(long reportId) {
    synchronized (data) {
      return data.findReport(reportId).orElseThrow(() -> new NotFoundException("举报不存在"));
    }
  }

  public Product productOf(Report report) {
    return data.findProduct(report.getProductId())
        .orElseThrow(() -> new NotFoundException("举报关联的商品不存在"));
  }

  public List<Reservation> relatedReservations(long productId) {
    return data.reservationsForProduct(productId);
  }
}
