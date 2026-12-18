package com.campus.market.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Category;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** JSON 持久化回归测试：确认中文内容以 UTF-8 正确写入并读回。 */
class JsonDataStoreTest {

  @TempDir Path tempDir;

  @Test
  void chineseCategoryNameIsPersistedAsUtf8AndLoadedBack() throws Exception {
    Path file = tempDir.resolve("market.json");
    JsonDataStore store = new JsonDataStore(file);
    MarketData data = new MarketData();
    data.attach(store);
    Category category = new Category(data.nextId("category"), "数码电子");
    data.getCategories().add(category);

    store.save(data);

    String raw = Files.readString(file, StandardCharsets.UTF_8);
    assertTrue(raw.contains("数码电子"));
    MarketData loaded = store.load();
    assertNotNull(loaded);
    assertEquals("数码电子", loaded.getCategories().get(0).getName());
  }
}
