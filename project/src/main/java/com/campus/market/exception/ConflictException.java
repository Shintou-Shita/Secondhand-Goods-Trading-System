package com.campus.market.exception;

/** 当前状态不允许该操作，或版本号过期导致并发冲突。 */
public class ConflictException extends MarketException {

  public ConflictException(String message) {
    super("CONFLICT", message);
  }
}
