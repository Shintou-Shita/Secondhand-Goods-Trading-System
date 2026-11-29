package com.campus.market.infrastructure;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** JSON 文件存储。每次保存先写临时文件再原子替换，避免进程中断留下半截 JSON。 */
public final class JsonDataStore implements DataStore {

  private final Path file;
  private final Gson gson = GsonFactory.create();

  public JsonDataStore(Path file) {
    this.file = file.toAbsolutePath().normalize();
  }

  public Path file() {
    return file;
  }

  @Override
  public MarketData load() {
    if (!Files.exists(file) || file.toFile().length() == 0L) {
      return null;
    }
    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      MarketData data = gson.fromJson(reader, MarketData.class);
      if (data == null) {
        return null;
      }
      data.attach(this);
      return data;
    } catch (IOException | RuntimeException ex) {
      throw new IllegalStateException("读取数据文件失败：" + file, ex);
    }
  }

  @Override
  public void save(MarketData data) {
    try {
      Path parent = file.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
      try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
        gson.toJson(data, writer);
      }
      try {
        Files.move(
            temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException ex) {
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException ex) {
      throw new IllegalStateException("保存数据文件失败：" + file, ex);
    }
  }
}
