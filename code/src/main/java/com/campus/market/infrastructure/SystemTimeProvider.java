package com.campus.market.infrastructure;

import java.time.LocalDateTime;

/** 生产环境时间源。 */
public final class SystemTimeProvider implements TimeProvider {

  @Override
  public LocalDateTime now() {
    return LocalDateTime.now();
  }
}
