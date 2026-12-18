package com.campus.market.service;

import com.campus.market.domain.Session;
import com.campus.market.domain.User;
import com.campus.market.exception.AuthException;
import com.campus.market.infrastructure.TimeProvider;
import java.time.Duration;

/** 会话管理器。会话在 30 分钟无操作后失效。 */
public final class SessionManager {

  public static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(30);

  private final TimeProvider time;
  private final Duration timeout;
  private Session session;

  public SessionManager(TimeProvider time) {
    this(time, DEFAULT_TIMEOUT);
  }

  public SessionManager(TimeProvider time, Duration timeout) {
    this.time = time;
    this.timeout = timeout;
  }

  public Session start(User user) {
    this.session = new Session(user, time.now());
    return session;
  }

  public void logout() {
    this.session = null;
  }

  /** 判断当前会话是否已经超时，不刷新活跃时间。 */
  public boolean isExpired() {
    if (session == null) {
      return true;
    }
    return !session.getLastActiveAt().plus(timeout).isAfter(time.now());
  }

  /** 获取当前会话；若已超时则自动清理并返回 null。 */
  public Session current() {
    if (isExpired()) {
      session = null;
      return null;
    }
    session.touch(time.now());
    return session;
  }

  /** 只读查看会话，不刷新活跃时间。 */
  public Session peek() {
    if (isExpired()) {
      session = null;
      return null;
    }
    return session;
  }

  public Session require() {
    Session current = current();
    if (current == null) {
      throw new AuthException("会话已过期，请重新登录");
    }
    return current;
  }

  public Duration timeout() {
    return timeout;
  }
}
