package com.campus.market.exception;

/** 资源不存在，或当前用户无权感知该资源。 */
public class NotFoundException extends MarketException {

  public NotFoundException(String message) {
    super("NOT_FOUND", message);
  }
}
