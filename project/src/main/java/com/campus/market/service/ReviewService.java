package com.campus.market.service;

import com.campus.market.domain.NotificationType;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.ValidationException;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.TimeProvider;
import java.util.Comparator;
import java.util.List;

/** 商品审核服务。审核通过或驳回都在一个同步事务中完成商品、任务、通知和日志更新。 */
public final class ReviewService {

  private final MarketData data;
  private final TimeProvider time;
  private final AccessGuard guard;
  private final NotificationService notifications;
  private final AuditService audit;

  public ReviewService(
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

  public List<ReviewTask> pendingTasks(long adminId) {
    synchronized (data) {
      guard.requireRole(adminId, Role.ADMIN);
      return data.getReviewTasks().stream()
          .filter(task -> task.getStatus() == ReviewStatus.PENDING)
          .sorted(
              Comparator.comparing(ReviewTask::getCreatedAt)
                  .thenComparingLong(ReviewTask::getTaskId))
          .toList();
    }
  }

  public ReviewTask task(long taskId) {
    synchronized (data) {
      return data.findReviewTask(taskId).orElseThrow(() -> new NotFoundException("审核任务不存在"));
    }
  }

  /** 审核商品。productVersion 用于防止两个管理员并发审核同一商品。 */
  public ReviewTask review(
      long adminId, long taskId, ReviewStatus decision, String rejectReason, int productVersion) {
    if (decision != ReviewStatus.APPROVED && decision != ReviewStatus.REJECTED) {
      throw new ValidationException("审核结论只能是通过或驳回");
    }
    synchronized (data) {
      final User admin = guard.requireRole(adminId, Role.ADMIN);
      ReviewTask task =
          data.findReviewTask(taskId).orElseThrow(() -> new NotFoundException("审核任务不存在"));
      if (task.getStatus() != ReviewStatus.PENDING) {
        throw new ConflictException("该审核任务已处理，请刷新列表");
      }
      Product product =
          data.findProduct(task.getProductId())
              .orElseThrow(() -> new NotFoundException("审核任务关联的商品不存在"));
      if (product.getStatus() != ProductStatus.PENDING_REVIEW) {
        throw new ConflictException("商品当前不在待审核状态，请刷新后重试");
      }
      if (product.getVersion() != productVersion) {
        throw new ConflictException("商品已被其他操作更新，请刷新后重试");
      }
      if (decision == ReviewStatus.REJECTED) {
        if (rejectReason == null || rejectReason.isBlank()) {
          throw new ValidationException("驳回商品时必须填写理由");
        }
        Validators.requireText(rejectReason, "驳回理由", 2, 200);
      }
      task.setStatus(decision);
      task.setReviewerId(adminId);
      task.setReviewedAt(time.now());
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(time.now());
      if (decision == ReviewStatus.APPROVED) {
        product.setStatus(ProductStatus.PUBLISHED);
        product.setPublishedAt(time.now());
        product.setRejectReason(null);
        task.setRejectReason(null);
        notifications.notify(
            product.getSellerId(),
            NotificationType.REVIEW,
            "商品审核通过",
            "你的商品《" + product.getTitle() + "》已通过审核并发布。",
            "PRODUCT",
            product.getProductId(),
            "REVIEW_APPROVED:" + taskId);
        audit.record(
            adminId,
            admin.getUsername(),
            Role.ADMIN,
            "PRODUCT",
            product.getProductId(),
            "REVIEW_APPROVE",
            "SUCCESS",
            "审核通过任务 " + taskId);
      } else {
        String reason = Validators.requireText(rejectReason, "驳回理由", 2, 200);
        product.setStatus(ProductStatus.REJECTED);
        product.setRejectReason(reason);
        task.setRejectReason(reason);
        notifications.notify(
            product.getSellerId(),
            NotificationType.REVIEW,
            "商品审核未通过",
            "你的商品《" + product.getTitle() + "》未通过审核，原因：" + reason + "。修改后可重新提交。",
            "PRODUCT",
            product.getProductId(),
            "REVIEW_REJECTED:" + taskId);
        audit.record(
            adminId,
            admin.getUsername(),
            Role.ADMIN,
            "PRODUCT",
            product.getProductId(),
            "REVIEW_REJECT",
            "SUCCESS",
            "驳回任务 " + taskId + "，理由：" + reason);
      }
      data.save();
      return task;
    }
  }
}
