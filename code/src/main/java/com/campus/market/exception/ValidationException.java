package com.campus.market.exception;

/** 参数校验失败。 */
public class ValidationException extends MarketException {

  public ValidationException(String message) {
    super("VALIDATION", message);
  }
}
