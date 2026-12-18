package com.campus.market.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.Role;
import com.campus.market.domain.SortOrder;
import com.campus.market.domain.User;
import com.campus.market.domain.value.ProductQuery;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PersistenceTest {

  @TempDir Path tempDir;

  @Test
  void dataSurvivesRestartAndKeepsUserSubtypes() throws Exception {
    Path file = tempDir.resolve("data").resolve("market.json");
    TimeProvider clock = () -> LocalDateTime.of(2026, 3, 1, 9, 0);
    Marketplace first = new Marketplace(new JsonDataStore(file), clock, 1_000, false, true);
    final int products =
        first.catalog().listAllProducts(first.login("admin", "admin123").getUserId()).size();
    first.logout();
    first.close();

    assertTrue(Files.exists(file));
    String json = Files.readString(file, StandardCharsets.UTF_8);
    assertFalse(json.contains("buyer123"));
    assertTrue(json.contains("pbkdf2$"));
    assertTrue(json.contains("\"userType\""));

    Marketplace second = new Marketplace(new JsonDataStore(file), clock, 1_000, false, true);
    User buyer = second.login("xiaobei", "buyer123");
    assertEquals(Role.BUYER, buyer.getRole());
    User seller = second.login("linxiao", "seller123");
    assertEquals(Role.SELLER, seller.getRole());
    assertEquals(
        products,
        second.catalog().listAllProducts(second.login("admin", "admin123").getUserId()).size());
    Product reserved =
        second
            .catalog()
            .search(
                new ProductQuery("", 0, null, null, null, null, SortOrder.PUBLISHED_DESC, 1, 20),
                buyer.getUserId())
            .items()
            .stream()
            .findFirst()
            .orElse(null);
    assertNotNull(reserved);
    assertFalse(second.notifications().listFor(seller.getUserId()).isEmpty());
    second.close();
  }

  @Test
  void jsonStoreCreatesParentDirectoriesAndDoesNotLeaveTemporaryFile() throws Exception {
    Path file = tempDir.resolve("nested").resolve("deep").resolve("market.json");
    JsonDataStore store = new JsonDataStore(file);
    MarketData data = new MarketData();
    data.attach(store);
    data.nextId("user");
    store.save(data);
    assertTrue(Files.exists(file));
    assertFalse(Files.exists(file.resolveSibling("market.json.tmp")));
    assertNotNull(store.load());
  }
}
