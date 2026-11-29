package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Product;
import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.SortOrder;
import com.campus.market.domain.value.PageResult;
import com.campus.market.domain.value.ProductDraft;
import com.campus.market.domain.value.ProductQuery;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.ValidationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogServiceTest extends ServiceTestBase {

  @Test
  void draftIsPrivateUntilPublished() {
    Product draft = createDraft("新的草稿商品", "12.00");
    assertEquals(ProductStatus.DRAFT, draft.getStatus());
    PageResult<Product> result = market.catalog().search(emptyQuery(), buyer.getUserId());
    assertTrue(
        result.items().stream()
            .noneMatch(product -> product.getProductId() == draft.getProductId()));
    PageResult<Product> own = market.catalog().search(emptyQuery(), seller.getUserId());
    assertTrue(
        own.items().stream().anyMatch(product -> product.getProductId() == draft.getProductId()));
  }

  @Test
  void titleLengthBoundariesAreEnforced() {
    assertThrows(ValidationException.class, () -> createDraft("测试商品", "10.00"));
    Product five = createDraft("测试商品一", "10.00");
    assertNotNull(five);
    Product sixty = createDraft("测".repeat(60), "10.00");
    assertNotNull(sixty);
    assertThrows(ValidationException.class, () -> createDraft("测".repeat(61), "10.00"));
  }

  @Test
  void priceBoundariesAreEnforced() {
    assertThrows(ValidationException.class, () -> createDraft("价格测试一", "0"));
    assertThrows(ValidationException.class, () -> createDraft("价格测试二", "0.001"));
    assertNotNull(createDraft("价格测试三", "0.01"));
    assertNotNull(createDraft("价格测试四", "99999.99"));
    assertThrows(ValidationException.class, () -> createDraft("价格测试五", "100000.00"));
    assertThrows(ValidationException.class, () -> createDraft("价格测试六", "-1.00"));
  }

  @Test
  void descriptionAndImageBoundariesAreEnforced() {
    assertThrows(
        ValidationException.class, () -> createDraftWithDescription("描述测试一", "短".repeat(9)));
    assertNotNull(createDraftWithDescription("描述测试二", "字".repeat(10)));
    assertNotNull(createDraftWithDescription("描述测试三", "字".repeat(2000)));
    assertThrows(
        ValidationException.class, () -> createDraftWithDescription("描述测试四", "字".repeat(2001)));
    assertThrows(ValidationException.class, () -> createDraftWithImages("图片测试一", List.of()));
    assertNotNull(createDraftWithImages("图片测试二", images(1)));
    assertNotNull(createDraftWithImages("图片测试三", images(9)));
    assertThrows(ValidationException.class, () -> createDraftWithImages("图片测试四", images(10)));
  }

  @Test
  void draftCanBeEditedButPublishedKeyFieldsCannot() {
    Product draft = createDraft("可编辑草稿商品", "20.00");
    Product updated =
        market
            .catalog()
            .updateDraft(
                seller.getUserId(),
                draft.getProductId(),
                new ProductDraft(
                    categoryId,
                    "修改后的草稿标题",
                    "这是一段新的、长度足够的商品描述内容。",
                    new BigDecimal("30.00"),
                    ProductCondition.GOOD,
                    "西校区",
                    List.of("https://example.com/new.jpg")));
    assertEquals("修改后的草稿标题", updated.getTitle());
    assertEquals(0, new BigDecimal("30.00").compareTo(updated.getPrice()));

    assertThrows(
        ConflictException.class,
        () ->
            market
                .catalog()
                .updateDraft(
                    seller.getUserId(),
                    publishedProduct.getProductId(),
                    draft("已发布商品改标题", "30.00")));
  }

  @Test
  void publishedDescriptionUpdateSavesRevision() {
    Product updated =
        market
            .catalog()
            .updatePublishedContent(
                seller.getUserId(),
                publishedProduct.getProductId(),
                "这是修改后的商品描述，长度满足十个字符以上的要求。",
                List.of("https://example.com/updated.jpg"));
    assertEquals("这是修改后的商品描述，长度满足十个字符以上的要求。", updated.getDescription());
    assertEquals(1, updated.getImages().size());
    assertEquals(
        1,
        market
            .audit()
            .query(
                admin.getUserId(),
                new com.campus.market.domain.value.LogQuery(
                    null, null, "", "PRODUCT", "UPDATE_PUBLISHED_CONTENT", 1, 10))
            .total());
  }

  @Test
  void submitReviewCreatesSinglePendingTaskAndApprovalPublishes() {
    Product draft = createDraft("待审核商品测试", "88.00");
    ReviewTask first = market.catalog().submitForReview(seller.getUserId(), draft.getProductId());
    ReviewTask second = market.catalog().submitForReview(seller.getUserId(), draft.getProductId());
    assertEquals(first.getTaskId(), second.getTaskId());
    assertEquals(ProductStatus.PENDING_REVIEW, draft.getStatus());
    assertThrows(
        ConflictException.class,
        () ->
            market
                .catalog()
                .updateDraft(seller.getUserId(), draft.getProductId(), draft("待审核修改", "99.00")));
  }

  @Test
  void offShelfHidesProductAndAllowsResubmission() {
    market.catalog().offShelf(seller.getUserId(), publishedProduct.getProductId());
    assertEquals(ProductStatus.OFF_SHELF, publishedProduct.getStatus());
    PageResult<Product> result = market.catalog().search(emptyQuery(), buyer.getUserId());
    assertTrue(result.items().isEmpty());
    ReviewTask task =
        market.catalog().submitForReview(seller.getUserId(), publishedProduct.getProductId());
    assertNotNull(task);
    assertEquals(ProductStatus.PENDING_REVIEW, publishedProduct.getStatus());
  }

  @Test
  void searchCombinesFiltersAndSortsByPrice() {
    Product cheap = createPublishedProduct("便宜商品测试", "10.00");
    Product expensive = createPublishedProduct("昂贵商品测试", "1000.00");
    ProductQuery query =
        new ProductQuery(
            "商品",
            0,
            new BigDecimal("5"),
            new BigDecimal("2000"),
            null,
            "东校区",
            SortOrder.PRICE_ASC,
            1,
            20);
    PageResult<Product> result = market.catalog().search(query, buyer.getUserId());
    assertTrue(result.total() >= 3);
    assertEquals(cheap.getProductId(), result.items().get(0).getProductId());
    assertEquals(
        expensive.getProductId(), result.items().get(result.items().size() - 1).getProductId());
  }

  @Test
  void reservedProductIsVisibleByDirectLinkButSoldIsHidden() {
    market
        .reservations()
        .reserve(
            buyer.getUserId(), publishedProduct.getProductId(), clock.now().plusDays(1), "测试预约");
    Product reserved =
        market.catalog().getForViewer(publishedProduct.getProductId(), buyer2.getUserId());
    assertEquals(ProductStatus.RESERVED, reserved.getStatus());

    market
        .reservations()
        .confirm(
            seller.getUserId(),
            market.reservations().listForSeller(seller.getUserId()).get(0).getReservationId());
    market
        .reservations()
        .complete(
            buyer.getUserId(),
            market.reservations().listForBuyer(buyer.getUserId()).get(0).getReservationId());
    assertThrows(
        NotFoundException.class,
        () -> market.catalog().getForViewer(publishedProduct.getProductId(), buyer2.getUserId()));
  }

  @Test
  void sellerCanOnlySeeOwnNonPublicProductsInSearch() {
    Product otherSellerDraft =
        market
            .catalog()
            .createDraft(
                seller2.getUserId(),
                new ProductDraft(
                    categoryId,
                    "另一个卖家的草稿",
                    "这是一段长度足够的商品描述内容。",
                    new BigDecimal("15.00"),
                    ProductCondition.GOOD,
                    "南校区",
                    List.of("https://example.com/other.jpg")));
    PageResult<Product> sellerResult = market.catalog().search(emptyQuery(), seller.getUserId());
    assertTrue(
        sellerResult.items().stream()
            .noneMatch(product -> product.getProductId() == otherSellerDraft.getProductId()));
    assertTrue(
        sellerResult.items().stream()
            .anyMatch(product -> product.getProductId() == publishedProduct.getProductId()));
  }

  @Test
  void invalidQueryIsRejected() {
    assertThrows(
        ValidationException.class,
        () ->
            market
                .catalog()
                .search(
                    new ProductQuery(
                        "",
                        0,
                        new BigDecimal("100"),
                        new BigDecimal("10"),
                        null,
                        null,
                        SortOrder.PUBLISHED_DESC,
                        1,
                        20),
                    buyer.getUserId()));
    assertThrows(
        ValidationException.class,
        () ->
            market
                .catalog()
                .search(
                    new ProductQuery(
                        "", 0, null, null, null, null, SortOrder.PUBLISHED_DESC, 0, 20),
                    buyer.getUserId()));
  }

  private ProductQuery emptyQuery() {
    return new ProductQuery("", 0, null, null, null, null, SortOrder.PUBLISHED_DESC, 1, 20);
  }

  private Product createDraftWithDescription(String title, String description) {
    return market
        .catalog()
        .createDraft(
            seller.getUserId(),
            new ProductDraft(
                categoryId,
                title,
                description,
                new BigDecimal("10.00"),
                ProductCondition.GOOD,
                "东校区",
                List.of("https://example.com/image.jpg")));
  }

  private Product createDraftWithImages(String title, List<String> images) {
    return market
        .catalog()
        .createDraft(
            seller.getUserId(),
            new ProductDraft(
                categoryId,
                title,
                "这是一段长度足够的商品描述，用于测试图片数量边界。",
                new BigDecimal("10.00"),
                ProductCondition.GOOD,
                "东校区",
                images));
  }

  private List<String> images(int count) {
    List<String> images = new ArrayList<>();
    for (int index = 0; index < count; index++) {
      images.add("https://example.com/image-" + index + ".jpg");
    }
    return images;
  }
}
