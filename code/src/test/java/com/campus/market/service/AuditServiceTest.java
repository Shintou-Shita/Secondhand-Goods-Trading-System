package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.OperationLog;
import com.campus.market.domain.value.LogQuery;
import com.campus.market.domain.value.PageResult;
import com.campus.market.exception.AuthException;
import com.campus.market.exception.PermissionException;
import org.junit.jupiter.api.Test;

class AuditServiceTest extends ServiceTestBase {

  @Test
  void adminCanQueryLogsWithFiltersAndPagination() {
    PageResult<OperationLog> result =
        market
            .audit()
            .query(admin.getUserId(), new LogQuery(null, null, "", "PRODUCT", "REVIEW", 1, 2));
    assertTrue(result.total() >= 1);
    assertEquals(2, result.pageSize());
    assertTrue(result.items().stream().allMatch(log -> log.getObjectType().equals("PRODUCT")));
  }

  @Test
  void nonAdminCannotQueryLogs() {
    assertThrows(
        PermissionException.class,
        () -> market.audit().query(buyer.getUserId(), new LogQuery(null, null, "", "", "", 1, 20)));
  }

  @Test
  void failedLoginIsLoggedWithoutPassword() {
    assertThrows(AuthException.class, () -> market.login("buyer1", "wrong-password-123"));
    PageResult<OperationLog> result =
        market
            .audit()
            .query(admin.getUserId(), new LogQuery(null, null, "buyer1", "USER", "LOGIN", 1, 20));
    assertTrue(result.total() >= 1);
    assertTrue(result.items().stream().allMatch(log -> log.getResult().equals("FAILED")));
    assertFalse(
        result.items().stream().anyMatch(log -> log.getDetail().contains("wrong-password-123")));
  }

  @Test
  void timeAndOperatorFiltersWork() {
    clock.advance(java.time.Duration.ofMinutes(5));
    market.login("admin", "admin123");
    PageResult<OperationLog> result =
        market
            .audit()
            .query(
                admin.getUserId(),
                new LogQuery(
                    clock.now().minusMinutes(1),
                    clock.now().plusMinutes(1),
                    String.valueOf(admin.getUserId()),
                    "",
                    "",
                    1,
                    50));
    assertTrue(result.total() >= 1);
    assertTrue(
        result.items().stream()
            .allMatch(log -> !log.getCreatedAt().isBefore(clock.now().minusMinutes(1))));
  }
}
