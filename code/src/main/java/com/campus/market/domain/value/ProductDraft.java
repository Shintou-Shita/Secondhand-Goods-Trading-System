package com.campus.market.domain.value;

import com.campus.market.domain.ProductCondition;
import java.math.BigDecimal;
import java.util.List;

/** 商品草稿表单。用于创建和编辑商品的可变字段集合。 */
public record ProductDraft(
    long categoryId,
    String title,
    String description,
    BigDecimal price,
    ProductCondition condition,
    String campus,
    List<String> imageUrls) {

  public ProductDraft {
    imageUrls = imageUrls == null ? List.of() : List.copyOf(imageUrls);
  }
}
