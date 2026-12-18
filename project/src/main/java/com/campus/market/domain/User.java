package com.campus.market.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/** 用户基类。实验二的类图使用 User 继承体系描述三种角色；实现中保留该继承关系， 同时用 Role 枚举便于持久化适配器和权限判断。 */
public abstract class User {

  private long userId;
  private String username;
  private String phone;
  private String email;
  private String passwordHash;
  private AccountStatus status = AccountStatus.ACTIVE;
  private int failedLoginAttempts;
  private LocalDateTime lockUntil;
  private LocalDateTime createdAt;
  private LocalDateTime lastLoginAt;

  protected User() {
    // Gson 反序列化需要无参构造器。
  }

  public abstract Role getRole();

  public long getUserId() {
    return userId;
  }

  public void setUserId(long userId) {
    this.userId = userId;
  }

  public String getUsername() {
    return username;
  }

  public void setUsername(String username) {
    this.username = username;
  }

  public String getPhone() {
    return phone;
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public void setPasswordHash(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  public AccountStatus getStatus() {
    return status;
  }

  public void setStatus(AccountStatus status) {
    this.status = status;
  }

  public int getFailedLoginAttempts() {
    return failedLoginAttempts;
  }

  public void setFailedLoginAttempts(int failedLoginAttempts) {
    this.failedLoginAttempts = failedLoginAttempts;
  }

  public LocalDateTime getLockUntil() {
    return lockUntil;
  }

  public void setLockUntil(LocalDateTime lockUntil) {
    this.lockUntil = lockUntil;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getLastLoginAt() {
    return lastLoginAt;
  }

  public void setLastLoginAt(LocalDateTime lastLoginAt) {
    this.lastLoginAt = lastLoginAt;
  }

  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  public boolean isLocked(LocalDateTime now) {
    return lockUntil != null && lockUntil.isAfter(now);
  }

  public String displayName() {
    return username + "（" + getRole().label() + "）";
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof User user)) {
      return false;
    }
    return userId == user.userId;
  }

  @Override
  public int hashCode() {
    return Objects.hash(userId);
  }
}
