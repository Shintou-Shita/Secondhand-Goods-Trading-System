package com.campus.market.fuzz;

import com.campus.market.Marketplace;
import com.campus.market.domain.SortOrder;
import com.campus.market.domain.value.ProductQuery;
import com.campus.market.exception.MarketException;
import com.code_intelligence.jazzer.junit.FuzzTest;
import java.time.LocalDateTime;

/** 对商品组合查询入口进行模糊测试，重点覆盖可为空的筛选项。 */
class CatalogSearchFuzzTest {

  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 1, 1, 10, 0);
  private static final Marketplace MARKET = Marketplace.demo(() -> FIXED_TIME);

  /**
   * 随机生成关键词、校区调用组合查询。selector 能被 5 整除时传入 null 校区，用于探索可为空的筛选字段。
   */
  @FuzzTest(maxDuration = "15s")
  void searchWithNullableCampus(String keyword, String campusText, byte selector) {
    String campus = selector % 5 == 0 ? null : campusText;
    String safeKeyword =
        keyword == null
            ? null
            : keyword.length() > 50 ? keyword.substring(0, 50) : keyword;
    ProductQuery query =
        new ProductQuery(
            safeKeyword, 0, null, null, null, campus, SortOrder.PUBLISHED_DESC, 1, 20);
    try {
      MARKET.catalog().search(query, null);
    } catch (MarketException expected) {
      // 预期中的业务校验异常不算崩溃。
    }
  }
}
