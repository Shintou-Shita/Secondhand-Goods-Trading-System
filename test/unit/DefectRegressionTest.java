package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.campus.market.domain.Product;
import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.SortOrder;
import com.campus.market.domain.value.PageResult;
import com.campus.market.domain.value.ProductDraft;
import com.campus.market.domain.value.ProductQuery;
import com.campus.market.exception.ValidationException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 针对实验四定位并修复的缺陷编写回归测试。 */
class DefectRegressionTest extends ServiceTestBase {

  @Test
  void missingCategoryFallsBackToUncategorizedInsteadOfThrowingNpe() {
    assertEquals("未分类", market.catalog().categoryName(999_999L));
  }

  @Test
  void searchAcceptsNullCampusAsNoFilter() {
    ProductQuery query =
        new ProductQuery("", 0, null, null, null, null, SortOrder.PUBLISHED_DESC, 1, 20);
    PageResult<Product> result = market.catalog().search(query, buyer.getUserId());
    assertEquals(1, result.total());
    assertEquals(publishedProduct.getProductId(), result.items().get(0).getProductId());
  }

  @Test
  void reserveWithNullExpectedTimeIsRejectedAsValidationError() {
    assertThrows(
        ValidationException.class,
        () ->
            market
                .reservations()
                .reserve(
                    buyer.getUserId(), publishedProduct.getProductId(), null, "集成测试预约"));
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());
  }

  @Test
  void priceWithThreeDecimalPlacesIsRejected() {
    ProductDraft badPrice =
        new ProductDraft(
            categoryId,
            "三位小数价格测试",
            "这是一段长度足够的商品描述，用于验证价格小数位校验。",
            new BigDecimal("10.001"),
            ProductCondition.LIKE_NEW,
            "东校区",
            List.of("https://example.com/image.jpg"));
    assertThrows(
        ValidationException.class,
        () -> market.catalog().createDraft(seller.getUserId(), badPrice));
  }

  @Test
  void priceWithTwoDecimalPlacesIsAccepted() {
    ProductDraft goodPrice =
        new ProductDraft(
            categoryId,
            "两位小数价格测试",
            "这是一段长度足够的商品描述，用于验证价格小数位校验。",
            new BigDecimal("10.01"),
            ProductCondition.LIKE_NEW,
            "东校区",
            List.of("https://example.com/image.jpg"));
    Product product = market.catalog().createDraft(seller.getUserId(), goodPrice);
    assertNotNull(product);
    assertEquals(0, new BigDecimal("10.01").compareTo(product.getPrice()));
  }
}
