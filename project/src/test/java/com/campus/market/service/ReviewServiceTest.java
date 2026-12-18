package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.PermissionException;
import com.campus.market.exception.ValidationException;
import org.junit.jupiter.api.Test;

class ReviewServiceTest extends ServiceTestBase {

  @Test
  void approvalPublishesProductAndNotifiesSeller() {
    Product product = createDraft("待审核商品甲", "66.00");
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    market
        .reviews()
        .review(
            admin.getUserId(), task.getTaskId(), ReviewStatus.APPROVED, null, product.getVersion());
    assertEquals(ProductStatus.PUBLISHED, product.getStatus());
    assertNotNull(product.getPublishedAt());
    assertTrue(
        market.notifications().listFor(seller.getUserId()).stream()
            .anyMatch(notification -> notification.getTitle().contains("审核通过")));
  }

  @Test
  void rejectionRequiresReasonAndMarksProductRejected() {
    Product product = createDraft("待审核商品乙", "67.00");
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    assertThrows(
        ValidationException.class,
        () ->
            market
                .reviews()
                .review(
                    admin.getUserId(),
                    task.getTaskId(),
                    ReviewStatus.REJECTED,
                    " ",
                    product.getVersion()));
    market
        .reviews()
        .review(
            admin.getUserId(),
            task.getTaskId(),
            ReviewStatus.REJECTED,
            "图片不清晰，请补充实拍图",
            product.getVersion());
    assertEquals(ProductStatus.REJECTED, product.getStatus());
    assertEquals("图片不清晰，请补充实拍图", product.getRejectReason());
  }

  @Test
  void onlyAdminCanListOrReviewTasks() {
    Product product = createDraft("待审核商品丙", "68.00");
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    assertThrows(
        PermissionException.class, () -> market.reviews().pendingTasks(seller.getUserId()));
    assertThrows(
        PermissionException.class,
        () ->
            market
                .reviews()
                .review(
                    seller.getUserId(),
                    task.getTaskId(),
                    ReviewStatus.APPROVED,
                    null,
                    product.getVersion()));
  }

  @Test
  void staleProductVersionIsRejected() {
    Product product = createDraft("待审核商品丁", "69.00");
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    assertThrows(
        ConflictException.class,
        () ->
            market
                .reviews()
                .review(
                    admin.getUserId(),
                    task.getTaskId(),
                    ReviewStatus.APPROVED,
                    null,
                    product.getVersion() - 1));
    assertEquals(ReviewStatus.PENDING, task.getStatus());
  }

  @Test
  void taskCanOnlyBeHandledOnce() {
    Product product = createDraft("待审核商品戊", "70.00");
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    market
        .reviews()
        .review(
            admin.getUserId(), task.getTaskId(), ReviewStatus.APPROVED, null, product.getVersion());
    assertThrows(
        ConflictException.class,
        () ->
            market
                .reviews()
                .review(
                    admin.getUserId(),
                    task.getTaskId(),
                    ReviewStatus.REJECTED,
                    "再次处理",
                    product.getVersion()));
  }
}
