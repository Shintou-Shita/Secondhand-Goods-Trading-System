package com.campus.market.domain;

/** 审核任务状态。 */
public enum ReviewStatus {
  PENDING("待审核"),
  APPROVED("已通过"),
  REJECTED("已驳回");

  private final String label;

  ReviewStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
