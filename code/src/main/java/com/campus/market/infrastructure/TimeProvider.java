package com.campus.market.infrastructure;

import java.time.LocalDateTime;

/** 时间源抽象，便于对 24 小时超时、30 分钟会话等规则进行确定性测试。 */
public interface TimeProvider {

  LocalDateTime now();
}
