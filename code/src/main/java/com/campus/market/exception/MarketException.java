package com.campus.market.exception;

/** 业务异常基类。code 供界面判断错误类型，消息直接面向最终用户。 */
public class MarketException extends RuntimeException {

  private final String code;

  public MarketException(String code, String message) {
    super(message);
    this.code = code;
  }

  public MarketException(String code, String message, Throwable cause) {
    super(message, cause);
    this.code = code;
  }

  public String code() {
    return code;
  }
}
