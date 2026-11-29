package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.exception.AuthException;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.ValidationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class AuthServiceTest extends ServiceTestBase {

  @Test
  void registerCreatesHashedBuyerAndSeller() {
    User newBuyer =
        market
            .auth()
            .register("newbuyer", "13600000001", "newbuyer@test.local", "buyer123", Role.BUYER);
    User newSeller =
        market
            .auth()
            .register("newseller", "13600000002", "newseller@test.local", "seller123", Role.SELLER);
    assertEquals(Role.BUYER, newBuyer.getRole());
    assertEquals(Role.SELLER, newSeller.getRole());
    assertTrue(newBuyer.getPasswordHash().startsWith("pbkdf2$"));
    assertFalse(newBuyer.getPasswordHash().contains("buyer123"));
    assertNotNull(newBuyer.getCreatedAt());
  }

  @Test
  void duplicateUsernamePhoneAndEmailAreRejected() {
    assertThrows(
        ConflictException.class,
        () ->
            market
                .auth()
                .register("buyer1", "13600000003", "other@test.local", "buyer123", Role.BUYER));
    assertThrows(
        ConflictException.class,
        () ->
            market
                .auth()
                .register("otherbuyer", "13700000001", "other@test.local", "buyer123", Role.BUYER));
    assertThrows(
        ConflictException.class,
        () ->
            market
                .auth()
                .register(
                    "otherbuyer", "13600000003", "buyer1@test.local", "buyer123", Role.BUYER));
  }

  @Test
  void registrationValidationRejectsIllegalFields() {
    assertThrows(
        ValidationException.class,
        () -> market.auth().register("ab", "13600000003", "ab@test.local", "buyer123", Role.BUYER));
    assertThrows(
        ValidationException.class,
        () ->
            market.auth().register("goodname", "12345", "good@test.local", "buyer123", Role.BUYER));
    assertThrows(
        ValidationException.class,
        () ->
            market.auth().register("goodname", "13600000003", "bad-email", "buyer123", Role.BUYER));
    assertThrows(
        ValidationException.class,
        () ->
            market
                .auth()
                .register("goodname", "13600000003", "good@test.local", "abcdefgh", Role.BUYER));
    assertThrows(
        ValidationException.class,
        () ->
            market
                .auth()
                .register("goodname", "13600000003", "good@test.local", "12345678", Role.BUYER));
    assertThrows(
        ValidationException.class,
        () ->
            market
                .auth()
                .register("admin2", "13600000003", "admin2@test.local", "admin123", Role.ADMIN));
  }

  @Test
  void loginAcceptsUsernameOrPhoneAndCreatesSession() {
    User byName = market.login("buyer1", "buyer123");
    assertEquals(buyer.getUserId(), byName.getUserId());
    assertNotNull(market.sessions().peek());
    market.logout();
    User byPhone = market.login("13700000001", "buyer123");
    assertEquals(buyer.getUserId(), byPhone.getUserId());
  }

  @Test
  void fiveFailuresLockAccountForThirtyMinutes() {
    for (int attempt = 0; attempt < 5; attempt++) {
      assertThrows(AuthException.class, () -> market.login("buyer1", "wrong123"));
    }
    assertThrows(AuthException.class, () -> market.login("buyer1", "buyer123"));
    clock.advance(Duration.ofMinutes(31));
    User user = market.login("buyer1", "buyer123");
    assertEquals(buyer.getUserId(), user.getUserId());
  }

  @Test
  void disabledAccountCannotLogin() {
    market.reports().disableSeller(admin.getUserId(), seller.getUserId(), "多次违规");
    assertThrows(AuthException.class, () -> market.login("seller1", "seller123"));
  }

  @Test
  void sessionExpiresAfterThirtyMinutesOfInactivity() {
    market.login("buyer1", "buyer123");
    clock.advance(Duration.ofMinutes(30));
    assertNull(market.sessions().peek());
    assertTrue(market.isSessionExpired());
  }

  @Test
  void sessionActivityRefreshesIdleTimer() {
    market.login("buyer1", "buyer123");
    clock.advance(Duration.ofMinutes(20));
    assertNotNull(market.sessions().current());
    clock.advance(Duration.ofMinutes(20));
    assertNotNull(market.sessions().peek());
  }
}
