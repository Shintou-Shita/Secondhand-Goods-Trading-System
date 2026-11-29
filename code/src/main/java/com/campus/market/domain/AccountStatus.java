package com.campus.market.domain;

/** 账号状态。停用账号不能继续执行写操作。 */
public enum AccountStatus {
  ACTIVE("正常"),
  DISABLED("已停用");

  private final String label;

  AccountStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
