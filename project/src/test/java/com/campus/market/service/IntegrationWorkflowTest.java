package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Notification;
import com.campus.market.domain.OperationLog;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Report;
import com.campus.market.domain.ReportStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.domain.value.LogQuery;
import com.campus.market.domain.value.PageResult;
import com.campus.market.domain.value.SellerStatistics;
import org.junit.jupiter.api.Test;

/**
 * 自顶向下集成测试：从 Marketplace 门面入口贯通认证、商品、审核、预约、举报、通知、统计和日志 8 个服务模块。
 */
class IntegrationWorkflowTest extends ServiceTestBase {

  @Test
  void fullProductReservationReportWorkflowSpansEightModules() {
    User newBuyer =
        market
            .auth()
            .register(
                "integrationBuyer",
                "13600000009",
                "integration@test.local",
                "buyer123",
                Role.BUYER);

    Product product =
        market.catalog().createDraft(seller.getUserId(), draft("集成测试商品", "66.00"));
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    market
        .reviews()
        .review(
            admin.getUserId(), task.getTaskId(), ReviewStatus.APPROVED, null, product.getVersion());
    assertEquals(ProductStatus.PUBLISHED, product.getStatus());

    Reservation reservation =
        market
            .reservations()
            .reserve(
                newBuyer.getUserId(),
                product.getProductId(),
                clock.now().plusDays(1),
                "集成测试预约");
    market.reservations().confirm(seller.getUserId(), reservation.getReservationId());
    market.reservations().complete(newBuyer.getUserId(), reservation.getReservationId());
    assertEquals(ReservationStatus.COMPLETED, reservation.getStatus());
    assertEquals(ProductStatus.SOLD, product.getStatus());

    assertFalse(market.notifications().listFor(seller.getUserId()).isEmpty());
    Notification latest = market.notifications().listFor(newBuyer.getUserId()).get(0);
    market.notifications().markRead(latest.getNotificationId(), newBuyer.getUserId());
    assertEquals(0, market.notifications().unreadCount(newBuyer.getUserId()));

    Report report =
        market
            .reports()
            .submit(
                newBuyer.getUserId(),
                publishedProduct.getProductId(),
                "虚假描述",
                "商品描述与实物情况不符，请管理员核实处理。");
    market
        .reports()
        .handle(
            admin.getUserId(),
            report.getReportId(),
            ReportStatus.CONFIRMED,
            "确认违规",
            report.getVersion());
    assertEquals(ReportStatus.CONFIRMED, report.getStatus());
    assertEquals(ProductStatus.VIOLATED_OFF, publishedProduct.getStatus());

    SellerStatistics statistics =
        market
            .statistics()
            .summary(seller.getUserId(), clock.now().minusDays(1), clock.now().plusHours(1));
    assertEquals(2, statistics.totalProducts());
    assertEquals(1, statistics.getProductStatusCounts().get(ProductStatus.SOLD));
    assertEquals(1, statistics.getProductStatusCounts().get(ProductStatus.VIOLATED_OFF));
    assertEquals(1, statistics.getCompletedCount());

    PageResult<OperationLog> logs =
        market
            .audit()
            .query(admin.getUserId(), new LogQuery(null, null, "", "", "", 1, 100));
    assertTrue(logs.total() > 0);
    assertTrue(logs.items().stream().anyMatch(log -> "COMPLETE".equals(log.getAction())));
    assertTrue(logs.items().stream().anyMatch(log -> "CONFIRM_REPORT".equals(log.getAction())));
  }
}
