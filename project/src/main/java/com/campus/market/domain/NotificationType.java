package com.campus.market.domain;

/** 站内通知类型。 */
public enum NotificationType {
  REVIEW("审核"),
  RESERVATION("预约"),
  REPORT("举报"),
  ACCOUNT("账号"),
  SYSTEM("系统");

  private final String label;

  NotificationType(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
