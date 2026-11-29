package com.campus.market.exception;

/** 角色不符或数据不属于当前用户。 */
public class PermissionException extends MarketException {

  public PermissionException(String message) {
    super("FORBIDDEN", message);
  }
}
