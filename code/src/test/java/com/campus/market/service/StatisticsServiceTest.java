package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.value.SellerStatistics;
import com.campus.market.exception.ValidationException;
import java.time.Duration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class StatisticsServiceTest extends ServiceTestBase {

  @Test
  void statisticsCountProductsReservationsCompletionAndCancellation() {
    Product second = createPublishedProduct("统计商品二", "120.00");
    Product third = createPublishedProduct("统计商品三", "130.00");

    Reservation completed =
        market
            .reservations()
            .reserve(
                buyer.getUserId(), publishedProduct.getProductId(), clock.now().plusDays(1), "");
    market.reservations().confirm(seller.getUserId(), completed.getReservationId());
    market.reservations().complete(buyer.getUserId(), completed.getReservationId());

    Reservation cancelled =
        market
            .reservations()
            .reserve(buyer.getUserId(), second.getProductId(), clock.now().plusDays(1), "");
    market.reservations().cancelByBuyer(buyer.getUserId(), cancelled.getReservationId(), "取消");

    market
        .reservations()
        .reserve(buyer2.getUserId(), third.getProductId(), clock.now().plusDays(1), "");
    clock.advance(Duration.ofHours(25));
    market.reservations().expireOverdue();

    SellerStatistics statistics =
        market
            .statistics()
            .summary(seller.getUserId(), clock.now().minusDays(2), clock.now().plusHours(1));
    assertEquals(3, statistics.totalProducts());
    assertEquals(1, statistics.getProductStatusCounts().get(ProductStatus.SOLD));
    assertEquals(2, statistics.getProductStatusCounts().get(ProductStatus.PUBLISHED));
    assertEquals(3, statistics.getReservationCount());
    assertEquals(1, statistics.getCompletedCount());
    assertEquals(1, statistics.getCancelledCount());
  }

  @Test
  void statisticsAreIsolatedBySeller() {
    createPublishedProduct("统计商品四", "140.00");
    SellerStatistics statistics = market.statistics().defaultSummary(seller2.getUserId());
    assertEquals(0, statistics.totalProducts());
    assertEquals(0, statistics.getReservationCount());
  }

  @Test
  void invalidDateRangeIsRejected() {
    LocalDateTime now = clock.now();
    assertThrows(
        ValidationException.class,
        () -> market.statistics().summary(seller.getUserId(), now, now.minusDays(1)));
    assertThrows(
        ValidationException.class,
        () -> market.statistics().summary(seller.getUserId(), now.minusDays(367), now));
    assertTrue(
        market
                .statistics()
                .summary(seller.getUserId(), now.minusDays(366), now)
                .getReservationCount()
            >= 0);
  }
}
