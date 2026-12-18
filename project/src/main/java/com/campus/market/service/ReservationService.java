package com.campus.market.service;

import com.campus.market.domain.NotificationType;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 预约与交易服务。创建预约、确认、取消、失效和完成均在同步事务中同时更新预约与商品状态。 */
public final class ReservationService {

  private static final Duration CONFIRM_WINDOW = Duration.ofHours(24);
  private static final Duration MAX_EXPECTED_AHEAD = Duration.ofDays(30);

  private final MarketData data;
  private final TimeProvider time;
  private final AccessGuard guard;
  private final NotificationService notifications;
  private final AuditService audit;

  public ReservationService(
      MarketData data,
      TimeProvider time,
      AccessGuard guard,
      NotificationService notifications,
      AuditService audit) {
    this.data = data;
    this.time = time;
    this.guard = guard;
    this.notifications = notifications;
    this.audit = audit;
  }

  /** 买家对已发布商品发起预约。并发预约同一商品时只有第一个请求能成功。 */
  public Reservation reserve(
      long buyerId, long productId, LocalDateTime expectedTime, String note) {
    synchronized (data) {
      final User buyer = guard.requireRole(buyerId, Role.BUYER);
      Product product =
          data.findProduct(productId).orElseThrow(() -> new NotFoundException("商品不存在或已被删除"));
      Reservation existing = data.activeReservationForProduct(productId).orElse(null);
      if (existing != null && existing.getBuyerId() == buyerId) {
        return existing;
      }
      if (product.getSellerId() == buyerId) {
        throw new PermissionException("不能预约自己发布的商品");
      }
      if (product.getStatus() != ProductStatus.PUBLISHED || product.isViolationFlag()) {
        throw new ConflictException("商品当前不可预约，可能已被预约、下架或售出");
      }
      if (existing != null) {
        throw new ConflictException("商品已被其他买家预约");
      }
      LocalDateTime now = time.now();
      if (expectedTime == null || !expectedTime.isAfter(now)) {
        throw new ValidationException("期望交易时间必须晚于当前时间");
      }
      if (expectedTime.isAfter(now.plus(MAX_EXPECTED_AHEAD))) {
        throw new ValidationException("期望交易时间不能超过 30 天");
      }
      String cleanNote = Validators.optionalText(note, "预约备注", 200);
      Reservation reservation = new Reservation();
      reservation.setReservationId(data.nextId("reservation"));
      reservation.setProductId(productId);
      reservation.setBuyerId(buyerId);
      reservation.setStatus(ReservationStatus.PENDING);
      reservation.setExpectedTime(expectedTime);
      reservation.setNote(cleanNote);
      reservation.setVersion(1);
      reservation.setCreatedAt(now);
      reservation.setExpiresAt(now.plus(CONFIRM_WINDOW));
      data.getReservations().add(reservation);
      product.setStatus(ProductStatus.RESERVED);
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(now);
      notifications.notify(
          product.getSellerId(),
          NotificationType.RESERVATION,
          "收到新的预约",
          "买家 " + buyer.getUsername() + " 预约了你的商品《" + product.getTitle() + "》，请在 24 小时内处理。",
          "RESERVATION",
          reservation.getReservationId(),
          "RESERVATION_CREATED:" + reservation.getReservationId());
      audit.record(
          buyerId,
          buyer.getUsername(),
          Role.BUYER,
          "RESERVATION",
          reservation.getReservationId(),
          "RESERVE",
          "SUCCESS",
          "预约商品 " + productId);
      data.save();
      return reservation;
    }
  }

  /** 卖家在 24 小时内确认待确认预约。 */
  public Reservation confirm(long sellerId, long reservationId) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Reservation reservation = requireReservation(reservationId);
      Product product = requireProduct(reservation.getProductId());
      if (product.getSellerId() != sellerId) {
        throw new PermissionException("只能处理本人商品的预约");
      }
      if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
        return reservation;
      }
      if (reservation.getStatus() != ReservationStatus.PENDING) {
        throw new ConflictException("当前预约状态不能确认");
      }
      if (reservation.isExpired(time.now())) {
        expireOne(reservation, product);
        data.save();
        throw new ConflictException("预约已超过 24 小时，已自动失效");
      }
      if (product.getStatus() != ProductStatus.RESERVED || product.isViolationFlag()) {
        throw new ConflictException("商品状态与预约不一致，请刷新后重试");
      }
      reservation.setStatus(ReservationStatus.CONFIRMED);
      reservation.setConfirmedAt(time.now());
      reservation.setVersion(reservation.getVersion() + 1);
      notifications.notify(
          reservation.getBuyerId(),
          NotificationType.RESERVATION,
          "预约已确认",
          "卖家已确认你对《" + product.getTitle() + "》的预约，请按约定时间线下验货。",
          "RESERVATION",
          reservationId,
          "RESERVATION_CONFIRMED:" + reservationId);
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "RESERVATION",
          reservationId,
          "CONFIRM",
          "SUCCESS",
          "卖家确认预约");
      data.save();
      return reservation;
    }
  }

  /** 买家线下验货后确认完成交易。 */
  public Reservation complete(long buyerId, long reservationId) {
    synchronized (data) {
      final User buyer = guard.requireRole(buyerId, Role.BUYER);
      Reservation reservation = requireReservation(reservationId);
      final Product product = requireProduct(reservation.getProductId());
      if (reservation.getBuyerId() != buyerId) {
        throw new PermissionException("只能完成自己的预约");
      }
      if (reservation.getStatus() == ReservationStatus.COMPLETED) {
        return reservation;
      }
      if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
        throw new ConflictException("只有已确认的预约才能确认完成");
      }
      if (product.getStatus() != ProductStatus.RESERVED || product.isViolationFlag()) {
        throw new ConflictException("商品当前不可完成交易，请刷新后重试");
      }
      LocalDateTime now = time.now();
      reservation.setStatus(ReservationStatus.COMPLETED);
      reservation.setCompletedAt(now);
      reservation.setVersion(reservation.getVersion() + 1);
      product.setStatus(ProductStatus.SOLD);
      product.setSoldAt(now);
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(now);
      notifications.notify(
          product.getSellerId(),
          NotificationType.RESERVATION,
          "交易已完成",
          "买家已确认《" + product.getTitle() + "》交易完成。",
          "RESERVATION",
          reservationId,
          "RESERVATION_COMPLETED:" + reservationId);
      audit.record(
          buyerId,
          buyer.getUsername(),
          Role.BUYER,
          "RESERVATION",
          reservationId,
          "COMPLETE",
          "SUCCESS",
          "买家确认交易完成，商品 " + product.getProductId() + " 转为已售出");
      data.save();
      return reservation;
    }
  }

  /** 买家取消待确认或已确认预约。 */
  public Reservation cancelByBuyer(long buyerId, long reservationId, String reason) {
    synchronized (data) {
      final User buyer = guard.requireRole(buyerId, Role.BUYER);
      Reservation reservation = requireReservation(reservationId);
      if (reservation.getBuyerId() != buyerId) {
        throw new PermissionException("只能取消自己的预约");
      }
      if (reservation.getStatus() == ReservationStatus.CANCELLED) {
        return reservation;
      }
      if (reservation.getStatus() == ReservationStatus.COMPLETED) {
        throw new ConflictException("已完成的预约不能取消");
      }
      if (reservation.getStatus() == ReservationStatus.EXPIRED) {
        throw new ConflictException("预约已失效，不能取消");
      }
      Product product = requireProduct(reservation.getProductId());
      String cleanReason = Validators.optionalText(reason, "取消原因", 200);
      cancel(reservation, product, "买家取消", cleanReason);
      notifications.notify(
          product.getSellerId(),
          NotificationType.RESERVATION,
          "预约已取消",
          "买家取消了《" + product.getTitle() + "》的预约，商品已恢复为可预约状态。",
          "RESERVATION",
          reservationId,
          "RESERVATION_BUYER_CANCELLED:" + reservationId);
      audit.record(
          buyerId,
          buyer.getUsername(),
          Role.BUYER,
          "RESERVATION",
          reservationId,
          "CANCEL",
          "SUCCESS",
          "买家取消预约");
      data.save();
      return reservation;
    }
  }

  /** 卖家拒绝待确认预约，统一记为已取消，原因记录“卖家拒绝”。 */
  public Reservation rejectBySeller(long sellerId, long reservationId, String reason) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Reservation reservation = requireReservation(reservationId);
      Product product = requireProduct(reservation.getProductId());
      if (product.getSellerId() != sellerId) {
        throw new PermissionException("只能处理本人商品的预约");
      }
      if (reservation.getStatus() == ReservationStatus.CANCELLED
          && reservation.getCancelReason() != null
          && reservation.getCancelReason().startsWith("卖家拒绝")) {
        return reservation;
      }
      if (reservation.getStatus() != ReservationStatus.PENDING) {
        throw new ConflictException("只有待确认预约可以拒绝");
      }
      String cleanReason = Validators.optionalText(reason, "拒绝原因", 200);
      cancel(reservation, product, "卖家拒绝", cleanReason);
      notifications.notify(
          reservation.getBuyerId(),
          NotificationType.RESERVATION,
          "预约被拒绝",
          "卖家拒绝了《" + product.getTitle() + "》的预约，商品已恢复为可预约状态。",
          "RESERVATION",
          reservationId,
          "RESERVATION_SELLER_REJECTED:" + reservationId);
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "RESERVATION",
          reservationId,
          "REJECT",
          "SUCCESS",
          "卖家拒绝预约");
      data.save();
      return reservation;
    }
  }

  /** 卖家取消已确认预约，必须填写理由。 */
  public Reservation cancelBySeller(long sellerId, long reservationId, String reason) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Reservation reservation = requireReservation(reservationId);
      Product product = requireProduct(reservation.getProductId());
      if (product.getSellerId() != sellerId) {
        throw new PermissionException("只能处理本人商品的预约");
      }
      if (reservation.getStatus() == ReservationStatus.CANCELLED) {
        return reservation;
      }
      if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
        throw new ConflictException("只有已确认预约可以带理由取消");
      }
      String cleanReason = Validators.requireText(reason, "取消理由", 2, 200);
      cancel(reservation, product, "卖家取消", cleanReason);
      notifications.notify(
          reservation.getBuyerId(),
          NotificationType.RESERVATION,
          "预约被卖家取消",
          "卖家取消了《" + product.getTitle() + "》的预约，理由：" + cleanReason,
          "RESERVATION",
          reservationId,
          "RESERVATION_SELLER_CANCELLED:" + reservationId);
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "RESERVATION",
          reservationId,
          "CANCEL",
          "SUCCESS",
          "卖家取消已确认预约，理由：" + cleanReason);
      data.save();
      return reservation;
    }
  }

  /** 扫描并失效超过 24 小时未处理的待确认预约，返回处理条数。定时任务和手动测试均可调用。 */
  public int expireOverdue() {
    synchronized (data) {
      LocalDateTime now = time.now();
      List<Reservation> expired = new ArrayList<>();
      for (Reservation reservation : data.getReservations()) {
        if (reservation.isExpired(now)) {
          expired.add(reservation);
        }
      }
      for (Reservation reservation : expired) {
        Product product = requireProduct(reservation.getProductId());
        expireOne(reservation, product);
      }
      if (!expired.isEmpty()) {
        data.save();
      }
      return expired.size();
    }
  }

  /** 管理员确认违规时取消有效预约。商品已先行转为违规下架，因此这里不恢复商品。 */
  public Reservation cancelForViolation(long reservationId, long adminId, String adminName) {
    synchronized (data) {
      Reservation reservation = requireReservation(reservationId);
      if (!reservation.isActive()) {
        return reservation;
      }
      final Product product = requireProduct(reservation.getProductId());
      reservation.setStatus(ReservationStatus.CANCELLED);
      reservation.setCancelledAt(time.now());
      reservation.setCancelReason("商品违规下架");
      reservation.setVersion(reservation.getVersion() + 1);
      notifications.notify(
          reservation.getBuyerId(),
          NotificationType.RESERVATION,
          "预约因商品违规被取消",
          "你预约的商品《" + product.getTitle() + "》因违规被下架，预约已自动取消。",
          "RESERVATION",
          reservationId,
          "RESERVATION_VIOLATION_BUYER:" + reservationId);
      notifications.notify(
          product.getSellerId(),
          NotificationType.RESERVATION,
          "商品违规导致预约取消",
          "商品《" + product.getTitle() + "》因违规下架，相关预约已取消。",
          "RESERVATION",
          reservationId,
          "RESERVATION_VIOLATION_SELLER:" + reservationId);
      audit.record(
          adminId,
          adminName,
          Role.ADMIN,
          "RESERVATION",
          reservationId,
          "CANCEL_FOR_VIOLATION",
          "SUCCESS",
          "商品违规下架，取消有效预约");
      data.save();
      return reservation;
    }
  }

  public List<Reservation> listForBuyer(long buyerId) {
    synchronized (data) {
      guard.requireRole(buyerId, Role.BUYER);
      return data.getReservations().stream()
          .filter(reservation -> reservation.getBuyerId() == buyerId)
          .sorted(
              Comparator.comparing(Reservation::getCreatedAt)
                  .thenComparingLong(Reservation::getReservationId)
                  .reversed())
          .toList();
    }
  }

  public List<Reservation> listForSeller(long sellerId) {
    synchronized (data) {
      guard.requireRole(sellerId, Role.SELLER);
      return data.getReservations().stream()
          .filter(
              reservation ->
                  data.findProduct(reservation.getProductId())
                      .map(product -> product.getSellerId() == sellerId)
                      .orElse(false))
          .sorted(
              Comparator.comparing(Reservation::getCreatedAt)
                  .thenComparingLong(Reservation::getReservationId)
                  .reversed())
          .toList();
    }
  }

  public Reservation getReservation(long reservationId) {
    synchronized (data) {
      return requireReservation(reservationId);
    }
  }

  private void cancel(Reservation reservation, Product product, String actor, String detail) {
    reservation.setStatus(ReservationStatus.CANCELLED);
    reservation.setCancelledAt(time.now());
    reservation.setCancelReason(detail == null || detail.isBlank() ? actor : actor + "：" + detail);
    reservation.setVersion(reservation.getVersion() + 1);
    restoreProduct(product);
  }

  private void expireOne(Reservation reservation, Product product) {
    reservation.setStatus(ReservationStatus.EXPIRED);
    reservation.setCancelledAt(time.now());
    reservation.setCancelReason("超过 24 小时未处理，自动失效");
    reservation.setVersion(reservation.getVersion() + 1);
    restoreProduct(product);
    notifications.notify(
        reservation.getBuyerId(),
        NotificationType.RESERVATION,
        "预约已自动失效",
        "你对《" + product.getTitle() + "》的预约超过 24 小时未获确认，已自动失效。",
        "RESERVATION",
        reservation.getReservationId(),
        "RESERVATION_EXPIRED_BUYER:" + reservation.getReservationId());
    notifications.notify(
        product.getSellerId(),
        NotificationType.RESERVATION,
        "预约已自动失效",
        "商品《" + product.getTitle() + "》的待确认预约超过 24 小时未处理，已自动失效。",
        "RESERVATION",
        reservation.getReservationId(),
        "RESERVATION_EXPIRED_SELLER:" + reservation.getReservationId());
    audit.recordSystem(
        "RESERVATION", reservation.getReservationId(), "EXPIRE", "待确认预约超过 24 小时自动失效");
  }

  private void restoreProduct(Product product) {
    if (product.getStatus() == ProductStatus.RESERVED) {
      product.setStatus(ProductStatus.PUBLISHED);
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(time.now());
    }
  }

  private Reservation requireReservation(long reservationId) {
    return data.findReservation(reservationId).orElseThrow(() -> new NotFoundException("预约不存在"));
  }

  private Product requireProduct(long productId) {
    return data.findProduct(productId).orElseThrow(() -> new NotFoundException("预约关联的商品不存在"));
  }
}
