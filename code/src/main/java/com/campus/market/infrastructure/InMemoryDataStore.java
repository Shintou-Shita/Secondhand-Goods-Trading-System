package com.campus.market.infrastructure;

/** 测试用内存存储，不产生文件副作用。 */
public final class InMemoryDataStore implements DataStore {

  @Override
  public MarketData load() {
    return null;
  }

  @Override
  public void save(MarketData data) {
    // 内存模式无需落盘。
  }
}
