package com.campus.market.domain;

import java.time.LocalDateTime;

/** 商品举报。 */
public class Report {

  private long reportId;
  private long productId;
  private long reporterId;
  private String reason;
  private String detail;
  private ReportStatus status = ReportStatus.PENDING;
  private Long handlerId;
  private String handleNote;
  private int version = 1;
  private LocalDateTime createdAt;
  private LocalDateTime handledAt;

  public Report() {
    // Gson 反序列化需要无参构造器。
  }

  public long getReportId() {
    return reportId;
  }

  public void setReportId(long reportId) {
    this.reportId = reportId;
  }

  public long getProductId() {
    return productId;
  }

  public void setProductId(long productId) {
    this.productId = productId;
  }

  public long getReporterId() {
    return reporterId;
  }

  public void setReporterId(long reporterId) {
    this.reporterId = reporterId;
  }

  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = reason;
  }

  public String getDetail() {
    return detail;
  }

  public void setDetail(String detail) {
    this.detail = detail;
  }

  public ReportStatus getStatus() {
    return status;
  }

  public void setStatus(ReportStatus status) {
    this.status = status;
  }

  public Long getHandlerId() {
    return handlerId;
  }

  public void setHandlerId(Long handlerId) {
    this.handlerId = handlerId;
  }

  public String getHandleNote() {
    return handleNote;
  }

  public void setHandleNote(String handleNote) {
    this.handleNote = handleNote;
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

  public LocalDateTime getHandledAt() {
    return handledAt;
  }

  public void setHandledAt(LocalDateTime handledAt) {
    this.handledAt = handledAt;
  }
}
