package com.campus.market.domain;

/** 商品成色。 */
public enum ProductCondition {
  NEW("全新"),
  LIKE_NEW("几乎全新"),
  GOOD("轻微使用痕迹"),
  FAIR("明显使用痕迹");

  private final String label;

  ProductCondition(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
