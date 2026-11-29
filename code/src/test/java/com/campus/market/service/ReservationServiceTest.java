package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.PermissionException;
import com.campus.market.exception.ValidationException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ReservationServiceTest extends ServiceTestBase {

  @Test
  void reserveCreatesPendingAndLocksProduct() {
    Reservation reservation = reserve(buyer, "明天下午交易");
    assertEquals(ReservationStatus.PENDING, reservation.getStatus());
    assertEquals(ProductStatus.RESERVED, publishedProduct.getStatus());
    assertEquals(1, market.reservations().listForBuyer(buyer.getUserId()).size());
    assertTrue(
        market.notifications().listFor(seller.getUserId()).stream()
            .anyMatch(notification -> notification.getTitle().contains("新的预约")));
  }

  @Test
  void duplicateBuyerRequestReturnsExistingReservation() {
    Reservation first = reserve(buyer, "第一次");
    Reservation second = reserve(buyer, "第二次");
    assertEquals(first.getReservationId(), second.getReservationId());
    assertEquals(1, market.reservations().listForBuyer(buyer.getUserId()).size());
  }

  @Test
  void onlyBuyerCanReserveAndExpectedTimeIsValidated() {
    assertThrows(
        PermissionException.class,
        () ->
            market
                .reservations()
                .reserve(
                    seller.getUserId(),
                    publishedProduct.getProductId(),
                    clock.now().plusDays(1),
                    ""));
    assertThrows(
        ValidationException.class,
        () ->
            market
                .reservations()
                .reserve(
                    buyer.getUserId(),
                    publishedProduct.getProductId(),
                    clock.now().minusMinutes(1),
                    ""));
    assertThrows(
        ValidationException.class,
        () ->
            market
                .reservations()
                .reserve(
                    buyer.getUserId(),
                    publishedProduct.getProductId(),
                    clock.now().plusDays(31),
                    ""));
  }

  @Test
  void anotherBuyerCannotReserveAnAlreadyReservedProduct() {
    reserve(buyer, "先到先得");
    assertThrows(ConflictException.class, () -> reserve(buyer2, "来晚了"));
  }

  @Test
  void concurrentReservationAttemptsProduceExactlyOneWinner() throws Exception {
    int buyers = 200;
    List<User> bulkBuyers = new ArrayList<>();
    for (int index = 0; index < buyers; index++) {
      bulkBuyers.add(
          market
              .auth()
              .register(
                  "bulk" + index,
                  String.format("136%08d", index),
                  "bulk" + index + "@test.local",
                  "buyer123",
                  Role.BUYER));
    }
    ExecutorService pool = Executors.newFixedThreadPool(buyers);
    CountDownLatch ready = new CountDownLatch(buyers);
    CountDownLatch start = new CountDownLatch(1);
    CountDownLatch done = new CountDownLatch(buyers);
    AtomicInteger success = new AtomicInteger();
    AtomicInteger rejected = new AtomicInteger();
    for (User bulkBuyer : bulkBuyers) {
      pool.submit(
          () -> {
            ready.countDown();
            try {
              start.await();
              market
                  .reservations()
                  .reserve(
                      bulkBuyer.getUserId(),
                      publishedProduct.getProductId(),
                      clock.now().plusDays(1),
                      "并发测试");
              success.incrementAndGet();
            } catch (InterruptedException ex) {
              Thread.currentThread().interrupt();
            } catch (RuntimeException ex) {
              rejected.incrementAndGet();
            } finally {
              done.countDown();
            }
          });
    }
    assertTrue(ready.await(10, TimeUnit.SECONDS));
    start.countDown();
    assertTrue(done.await(30, TimeUnit.SECONDS));
    pool.shutdownNow();
    assertEquals(1, success.get());
    assertEquals(buyers - 1, rejected.get());
    assertEquals(ProductStatus.RESERVED, publishedProduct.getStatus());
    assertEquals(1, market.reservations().listForSeller(seller.getUserId()).size());
  }

  @Test
  void sellerConfirmKeepsProductReservedAndNotifiesBuyer() {
    Reservation reservation = reserve(buyer, "");
    market.reservations().confirm(seller.getUserId(), reservation.getReservationId());
    assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
    assertEquals(ProductStatus.RESERVED, publishedProduct.getStatus());
    assertTrue(
        market.notifications().listFor(buyer.getUserId()).stream()
            .anyMatch(notification -> notification.getTitle().contains("预约已确认")));
  }

  @Test
  void confirmationAfterTwentyFourHoursFailsAndExpiresReservation() {
    Reservation reservation = reserve(buyer, "");
    clock.advance(Duration.ofHours(25));
    assertThrows(
        ConflictException.class,
        () -> market.reservations().confirm(seller.getUserId(), reservation.getReservationId()));
    assertEquals(ReservationStatus.EXPIRED, reservation.getStatus());
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());
  }

  @Test
  void completionMarksReservationAndProductSold() {
    Reservation reservation = reserve(buyer, "");
    market.reservations().confirm(seller.getUserId(), reservation.getReservationId());
    market.reservations().complete(buyer.getUserId(), reservation.getReservationId());
    assertEquals(ReservationStatus.COMPLETED, reservation.getStatus());
    assertEquals(ProductStatus.SOLD, publishedProduct.getStatus());
    assertNotNull(reservation.getCompletedAt());
  }

  @Test
  void buyerCanCancelPendingOrConfirmedReservation() {
    Reservation pending = reserve(buyer, "");
    market.reservations().cancelByBuyer(buyer.getUserId(), pending.getReservationId(), "计划有变");
    assertEquals(ReservationStatus.CANCELLED, pending.getStatus());
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());

    Reservation confirmed = reserve(buyer2, "");
    market.reservations().confirm(seller.getUserId(), confirmed.getReservationId());
    market.reservations().cancelByBuyer(buyer2.getUserId(), confirmed.getReservationId(), "不需要了");
    assertEquals(ReservationStatus.CANCELLED, confirmed.getStatus());
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());
  }

  @Test
  void sellerRejectAndCancelRulesAreEnforced() {
    Reservation pending = reserve(buyer, "");
    market.reservations().rejectBySeller(seller.getUserId(), pending.getReservationId(), "暂时不卖了");
    assertEquals(ReservationStatus.CANCELLED, pending.getStatus());
    assertTrue(pending.getCancelReason().startsWith("卖家拒绝"));
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());

    Reservation confirmed = reserve(buyer2, "");
    market.reservations().confirm(seller.getUserId(), confirmed.getReservationId());
    assertThrows(
        ValidationException.class,
        () ->
            market
                .reservations()
                .cancelBySeller(seller.getUserId(), confirmed.getReservationId(), " "));
    market.reservations().cancelBySeller(seller.getUserId(), confirmed.getReservationId(), "商品损坏");
    assertEquals(ReservationStatus.CANCELLED, confirmed.getStatus());
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());
  }

  @Test
  void expireOverdueProcessesOnlyPendingReservations() {
    Reservation reservation = reserve(buyer, "");
    clock.advance(Duration.ofHours(24));
    int expired = market.reservations().expireOverdue();
    assertEquals(1, expired);
    assertEquals(ReservationStatus.EXPIRED, reservation.getStatus());
    assertEquals(ProductStatus.PUBLISHED, publishedProduct.getStatus());
    assertEquals(0, market.reservations().expireOverdue());
  }

  private Reservation reserve(User user, String note) {
    return market
        .reservations()
        .reserve(user.getUserId(), publishedProduct.getProductId(), clock.now().plusDays(1), note);
  }
}
