package com.campus.market.exception;

/** 登录、会话或账号状态导致的认证失败。 */
public class AuthException extends MarketException {

  public AuthException(String message) {
    super("UNAUTHORIZED", message);
  }
}
