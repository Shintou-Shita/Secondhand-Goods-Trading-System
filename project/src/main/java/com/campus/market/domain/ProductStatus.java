package com.campus.market.domain;

/** 商品状态机中的状态。状态迁移由服务层统一控制。 */
public enum ProductStatus {
  DRAFT("草稿"),
  PENDING_REVIEW("待审核"),
  REJECTED("审核未通过"),
  PUBLISHED("已发布"),
  RESERVED("已预约"),
  SOLD("已售出"),
  OFF_SHELF("已下架"),
  VIOLATED_OFF("违规下架");

  private final String label;

  ProductStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  public boolean isPubliclyListed() {
    return this == PUBLISHED;
  }

  public boolean isDirectlyViewable() {
    return this == PUBLISHED || this == RESERVED;
  }

  public boolean isKeyFieldEditable() {
    return this == DRAFT || this == REJECTED || this == OFF_SHELF;
  }
}
