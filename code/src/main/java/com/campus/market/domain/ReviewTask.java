package com.campus.market.domain;

import java.time.LocalDateTime;

/** 商品审核任务。一个商品同一时间只保留一个待审核任务。 */
public class ReviewTask {

  private long taskId;
  private long productId;
  private ReviewStatus status = ReviewStatus.PENDING;
  private String rejectReason;
  private Long reviewerId;
  private LocalDateTime createdAt;
  private LocalDateTime reviewedAt;

  public ReviewTask() {
    // Gson 反序列化需要无参构造器。
  }

  public long getTaskId() {
    return taskId;
  }

  public void setTaskId(long taskId) {
    this.taskId = taskId;
  }

  public long getProductId() {
    return productId;
  }

  public void setProductId(long productId) {
    this.productId = productId;
  }

  public ReviewStatus getStatus() {
    return status;
  }

  public void setStatus(ReviewStatus status) {
    this.status = status;
  }

  public String getRejectReason() {
    return rejectReason;
  }

  public void setRejectReason(String rejectReason) {
    this.rejectReason = rejectReason;
  }

  public Long getReviewerId() {
    return reviewerId;
  }

  public void setReviewerId(Long reviewerId) {
    this.reviewerId = reviewerId;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getReviewedAt() {
    return reviewedAt;
  }

  public void setReviewedAt(LocalDateTime reviewedAt) {
    this.reviewedAt = reviewedAt;
  }
}
