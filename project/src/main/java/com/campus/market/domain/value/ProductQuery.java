package com.campus.market.domain.value;

import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.SortOrder;
import java.math.BigDecimal;

/** 商品组合查询条件。categoryId 为 0 表示不限分类。 */
public record ProductQuery(
    String keyword,
    long categoryId,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    ProductCondition condition,
    String campus,
    SortOrder sort,
    int page,
    int pageSize) {

  public ProductQuery {
    sort = sort == null ? SortOrder.PUBLISHED_DESC : sort;
  }
}
