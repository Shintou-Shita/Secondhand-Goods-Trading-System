package com.campus.market.service;

import com.campus.market.exception.ValidationException;

/** 字符串与数字校验工具，错误消息说明原因和修复方式。 */
public final class Validators {

  private Validators() {}

  public static String requireText(String value, String fieldName, int min, int max) {
    String text = value == null ? "" : value.trim();
    int length = text.codePointCount(0, text.length());
    if (length < min || length > max) {
      throw new ValidationException(
          String.format("%s长度应为 %d 至 %d 个字符，当前为 %d 个字符", fieldName, min, max, length));
    }
    return text;
  }

  public static String optionalText(String value, String fieldName, int max) {
    String text = value == null ? "" : value.trim();
    if (text.codePointCount(0, text.length()) > max) {
      throw new ValidationException(String.format("%s不能超过 %d 个字符", fieldName, max));
    }
    return text;
  }

  public static String requireNonBlank(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new ValidationException(fieldName + "不能为空");
    }
    return value.trim();
  }

  public static int codePointLength(String value) {
    if (value == null) {
      return 0;
    }
    return value.codePointCount(0, value.length());
  }
}
