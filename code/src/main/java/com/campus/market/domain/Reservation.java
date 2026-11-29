package com.campus.market.domain;

import java.time.LocalDateTime;

/** 预约。同一商品同时最多存在一条待确认或已确认的预约。 */
public class Reservation {

  private long reservationId;
  private long productId;
  private long buyerId;
  private ReservationStatus status = ReservationStatus.PENDING;
  private LocalDateTime expectedTime;
  private String note;
  private String cancelReason;
  private int version = 1;
  private LocalDateTime createdAt;
  private LocalDateTime expiresAt;
  private LocalDateTime confirmedAt;
  private LocalDateTime completedAt;
  private LocalDateTime cancelledAt;

  public Reservation() {
    // Gson 反序列化需要无参构造器。
  }

  public long getReservationId() {
    return reservationId;
  }

  public void setReservationId(long reservationId) {
    this.reservationId = reservationId;
  }

  public long getProductId() {
    return productId;
  }

  public void setProductId(long productId) {
    this.productId = productId;
  }

  public long getBuyerId() {
    return buyerId;
  }

  public void setBuyerId(long buyerId) {
    this.buyerId = buyerId;
  }

  public ReservationStatus getStatus() {
    return status;
  }

  public void setStatus(ReservationStatus status) {
    this.status = status;
  }

  public LocalDateTime getExpectedTime() {
    return expectedTime;
  }

  public void setExpectedTime(LocalDateTime expectedTime) {
    this.expectedTime = expectedTime;
  }

  public String getNote() {
    return note;
  }

  public void setNote(String note) {
    this.note = note;
  }

  public String getCancelReason() {
    return cancelReason;
  }

  public void setCancelReason(String cancelReason) {
    this.cancelReason = cancelReason;
  }

  public int getVersion() {
    return version;
  }

  public void setVersion(int version) {
    this.version = version;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getExpiresAt() {
    return expiresAt;
  }

  public void setExpiresAt(LocalDateTime expiresAt) {
    this.expiresAt = expiresAt;
  }

  public LocalDateTime getConfirmedAt() {
    return confirmedAt;
  }

  public void setConfirmedAt(LocalDateTime confirmedAt) {
    this.confirmedAt = confirmedAt;
  }

  public LocalDateTime getCompletedAt() {
    return completedAt;
  }

  public void setCompletedAt(LocalDateTime completedAt) {
    this.completedAt = completedAt;
  }

  public LocalDateTime getCancelledAt() {
    return cancelledAt;
  }

  public void setCancelledAt(LocalDateTime cancelledAt) {
    this.cancelledAt = cancelledAt;
  }

  public boolean isActive() {
    return status.isActive();
  }

  public boolean isExpired(LocalDateTime now) {
    return status == ReservationStatus.PENDING && expiresAt != null && !expiresAt.isAfter(now);
  }
}
