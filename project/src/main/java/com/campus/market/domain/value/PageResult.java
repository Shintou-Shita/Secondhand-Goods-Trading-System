package com.campus.market.domain.value;

import java.util.List;

/** 分页结果。 */
public record PageResult<T>(List<T> items, int total, int page, int pageSize) {

  public PageResult {
    items = List.copyOf(items);
  }

  public int totalPages() {
    if (total == 0) {
      return 0;
    }
    return (total + pageSize - 1) / pageSize;
  }

  public boolean hasPrevious() {
    return page > 1;
  }

  public boolean hasNext() {
    return page < totalPages();
  }
}
