package com.campus.market.domain;

/** 预约状态。待确认预约 24 小时未处理时转为已失效。 */
public enum ReservationStatus {
  PENDING("待确认"),
  CONFIRMED("已确认"),
  COMPLETED("已完成"),
  CANCELLED("已取消"),
  EXPIRED("已失效");

  private final String label;

  ReservationStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  public boolean isActive() {
    return this == PENDING || this == CONFIRMED;
  }

  public boolean isTerminal() {
    return this == COMPLETED || this == CANCELLED || this == EXPIRED;
  }
}
