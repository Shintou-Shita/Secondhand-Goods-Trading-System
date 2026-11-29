package com.campus.market.domain;

/** 登录会话。会话保存在内存中，30 分钟无操作后失效。 */
public class Session {

  private final long userId;
  private final String username;
  private final Role role;
  private final java.time.LocalDateTime loginAt;
  private java.time.LocalDateTime lastActiveAt;

  public Session(User user, java.time.LocalDateTime now) {
    this.userId = user.getUserId();
    this.username = user.getUsername();
    this.role = user.getRole();
    this.loginAt = now;
    this.lastActiveAt = now;
  }

  public long getUserId() {
    return userId;
  }

  public String getUsername() {
    return username;
  }

  public Role getRole() {
    return role;
  }

  public java.time.LocalDateTime getLoginAt() {
    return loginAt;
  }

  public java.time.LocalDateTime getLastActiveAt() {
    return lastActiveAt;
  }

  public void touch(java.time.LocalDateTime now) {
    this.lastActiveAt = now;
  }
}
