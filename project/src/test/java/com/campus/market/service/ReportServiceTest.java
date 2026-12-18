package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.AccountStatus;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Report;
import com.campus.market.domain.ReportStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.PermissionException;
import org.junit.jupiter.api.Test;

class ReportServiceTest extends ServiceTestBase {

  @Test
  void buyerCanSubmitReportAndDuplicatePendingReturnsOriginal() {
    Report report =
        market
            .reports()
            .submit(buyer.getUserId(), publishedProduct.getProductId(), "描述不符", "图片有明显划痕");
    Report duplicate =
        market
            .reports()
            .submit(buyer.getUserId(), publishedProduct.getProductId(), "描述不符", "图片有明显划痕");
    assertEquals(report.getReportId(), duplicate.getReportId());
    assertEquals(1, market.reports().pendingReports(admin.getUserId()).size());
  }

  @Test
  void sellerCannotReportOwnProduct() {
    assertThrows(
        PermissionException.class,
        () ->
            market
                .reports()
                .submit(seller.getUserId(), publishedProduct.getProductId(), "测试原因", "测试说明内容"));
  }

  @Test
  void adminCanRejectReport() {
    Report report =
        market
            .reports()
            .submit(buyer.getUserId(), publishedProduct.getProductId(), "价格问题", "价格与描述不符");
    market
        .reports()
        .handle(
            admin.getUserId(),
            report.getReportId(),
            ReportStatus.REJECTED,
            "核实后无问题",
            report.getVersion());
    assertEquals(ReportStatus.REJECTED, report.getStatus());
    assertTrue(
        market.notifications().listFor(buyer.getUserId()).stream()
            .anyMatch(notification -> notification.getTitle().contains("举报已驳回")));
  }

  @Test
  void confirmedViolationOffShelvesProductAndCancelsReservation() {
    final Reservation reservation = reserveAndConfirm();
    Report report =
        market
            .reports()
            .submit(buyer2.getUserId(), publishedProduct.getProductId(), "违规商品", "商品包含违禁内容");
    market
        .reports()
        .handle(
            admin.getUserId(),
            report.getReportId(),
            ReportStatus.CONFIRMED,
            "确认违规",
            report.getVersion());
    assertEquals(ProductStatus.VIOLATED_OFF, publishedProduct.getStatus());
    assertTrue(publishedProduct.isViolationFlag());
    assertEquals(ReservationStatus.CANCELLED, reservation.getStatus());
    assertEquals("商品违规下架", reservation.getCancelReason());
  }

  @Test
  void soldProductKeepsSoldStatusAndGetsViolationFlag() {
    Reservation reservation = reserveAndConfirm();
    market.reservations().complete(buyer.getUserId(), reservation.getReservationId());
    assertEquals(ProductStatus.SOLD, publishedProduct.getStatus());
    Report report =
        market
            .reports()
            .submit(buyer2.getUserId(), publishedProduct.getProductId(), "售后问题", "商品存在严重隐瞒瑕疵");
    market
        .reports()
        .handle(
            admin.getUserId(),
            report.getReportId(),
            ReportStatus.CONFIRMED,
            "确认违规",
            report.getVersion());
    assertEquals(ProductStatus.SOLD, publishedProduct.getStatus());
    assertTrue(publishedProduct.isViolationFlag());
    assertThrows(
        NotFoundException.class,
        () -> market.catalog().getForViewer(publishedProduct.getProductId(), buyer2.getUserId()));
  }

  @Test
  void disablingSellerCascadesProductsReviewsAndReservations() {
    final Product pendingProduct = createDraft("待审核商品己", "88.00");
    final ReviewTask pendingTask =
        market.catalog().submitForReview(seller.getUserId(), pendingProduct.getProductId());
    final Reservation reservation = reserveAndConfirm();
    int affected = market.reports().disableSeller(admin.getUserId(), seller.getUserId(), "多次严重违规");
    assertTrue(affected >= 2);
    assertEquals(AccountStatus.DISABLED, seller.getStatus());
    assertEquals(ProductStatus.VIOLATED_OFF, publishedProduct.getStatus());
    assertEquals(ProductStatus.VIOLATED_OFF, pendingProduct.getStatus());
    assertEquals(ReviewStatus.REJECTED, pendingTask.getStatus());
    assertEquals(ReservationStatus.CANCELLED, reservation.getStatus());
    assertThrows(
        com.campus.market.exception.AuthException.class,
        () -> market.login("seller1", "seller123"));
  }

  @Test
  void reportCanOnlyBeHandledOnce() {
    Report report =
        market
            .reports()
            .submit(buyer.getUserId(), publishedProduct.getProductId(), "重复处理", "第一次说明内容");
    market
        .reports()
        .handle(
            admin.getUserId(),
            report.getReportId(),
            ReportStatus.REJECTED,
            "",
            report.getVersion());
    assertThrows(
        ConflictException.class,
        () ->
            market
                .reports()
                .handle(
                    admin.getUserId(),
                    report.getReportId(),
                    ReportStatus.CONFIRMED,
                    "",
                    report.getVersion()));
  }

  @Test
  void reportIsHiddenAfterViolation() {
    Report report =
        market
            .reports()
            .submit(buyer.getUserId(), publishedProduct.getProductId(), "隐藏测试", "确认后应隐藏商品");
    market
        .reports()
        .handle(
            admin.getUserId(),
            report.getReportId(),
            ReportStatus.CONFIRMED,
            "",
            report.getVersion());
    assertFalse(publishedProduct.isDirectlyViewable());
  }

  private Reservation reserveAndConfirm() {
    Reservation reservation =
        market
            .reservations()
            .reserve(
                buyer.getUserId(),
                publishedProduct.getProductId(),
                clock.now().plusDays(1),
                "测试预约");
    market.reservations().confirm(seller.getUserId(), reservation.getReservationId());
    return reservation;
  }
}
