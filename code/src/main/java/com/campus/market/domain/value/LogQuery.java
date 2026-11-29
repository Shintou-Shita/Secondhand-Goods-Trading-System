package com.campus.market.domain.value;

import java.time.LocalDateTime;

/** 管理员查询操作日志的条件。 */
public record LogQuery(
    LocalDateTime from,
    LocalDateTime to,
    String operatorKeyword,
    String objectType,
    String actionKeyword,
    int page,
    int pageSize) {

  public LogQuery {
    page = Math.max(page, 1);
    pageSize = pageSize <= 0 ? 50 : Math.min(pageSize, 200);
  }
}
