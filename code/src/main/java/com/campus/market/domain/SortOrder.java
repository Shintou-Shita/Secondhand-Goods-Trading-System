package com.campus.market.domain;

/** 商品查询排序方式。 */
public enum SortOrder {
  PUBLISHED_DESC("最新发布"),
  PRICE_ASC("价格从低到高"),
  PRICE_DESC("价格从高到低");

  private final String label;

  SortOrder(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
