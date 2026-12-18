package com.campus.market.infrastructure;

/** 市场数据存储抽象。测试使用内存存储，应用使用原子写入的 JSON 文件。 */
public interface DataStore {

  /**
   * 读取数据。
   *
   * @return 已存在的数据快照；首次运行时返回 null
   */
  MarketData load();

  /** 保存完整数据快照。 */
  void save(MarketData data);
}
