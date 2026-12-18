package com.campus.market.domain;

/** 举报处理状态。 */
public enum ReportStatus {
  PENDING("待处理"),
  REJECTED("已驳回"),
  CONFIRMED("已确认违规");

  private final String label;

  ReportStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
