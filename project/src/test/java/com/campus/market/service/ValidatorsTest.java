package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.exception.ValidationException;
import org.junit.jupiter.api.Test;

/** Validators 单元测试：覆盖空值、边界长度、补充平面字符与异常消息。 */
class ValidatorsTest {

  @Test
  void requireTextAcceptsTrimmedValueWithinRange() {
    assertEquals("abcde", Validators.requireText("  abcde  ", "标题", 5, 10));
  }

  @Test
  void requireTextAcceptsExactMinAndMaxBoundaries() {
    assertEquals("12345", Validators.requireText("12345", "标题", 5, 5));
    assertEquals("1234567890", Validators.requireText("1234567890", "标题", 5, 10));
  }

  @Test
  void requireTextRejectsValueShorterThanMin() {
    ValidationException ex =
        assertThrows(
            ValidationException.class, () -> Validators.requireText("1234", "标题", 5, 10));
    assertTrue(ex.getMessage().contains("当前为 4 个字符"));
  }

  @Test
  void requireTextRejectsValueLongerThanMax() {
    assertThrows(
        ValidationException.class, () -> Validators.requireText("12345678901", "标题", 5, 10));
  }

  @Test
  void requireTextCountsUnicodeCodePointsInsteadOfUtf16Units() {
    String emoji = "😀".repeat(5);
    assertEquals(10, emoji.length());
    assertEquals(emoji, Validators.requireText(emoji, "表情", 5, 5));
  }

  @Test
  void requireTextTreatsNullAsEmptyText() {
    ValidationException ex =
        assertThrows(
            ValidationException.class, () -> Validators.requireText(null, "标题", 1, 10));
    assertTrue(ex.getMessage().contains("当前为 0 个字符"));
  }

  @Test
  void optionalTextReturnsEmptyStringForNull() {
    assertEquals("", Validators.optionalText(null, "备注", 10));
  }

  @Test
  void optionalTextTrimsAndAcceptsMaxBoundary() {
    assertEquals("abc", Validators.optionalText("  abc  ", "备注", 3));
  }

  @Test
  void optionalTextRejectsTextOverMax() {
    assertThrows(
        ValidationException.class, () -> Validators.optionalText("abcd", "备注", 3));
  }

  @Test
  void requireNonBlankReturnsTrimmedText() {
    assertEquals("内容", Validators.requireNonBlank("  内容  ", "字段"));
  }

  @Test
  void requireNonBlankRejectsNull() {
    assertThrows(ValidationException.class, () -> Validators.requireNonBlank(null, "字段"));
  }

  @Test
  void requireNonBlankRejectsWhitespaceOnly() {
    assertThrows(ValidationException.class, () -> Validators.requireNonBlank("   \t  ", "字段"));
  }

  @Test
  void codePointLengthReturnsZeroForNull() {
    assertEquals(0, Validators.codePointLength(null));
  }

  @Test
  void codePointLengthCountsSupplementaryCharactersAsOne() {
    assertEquals(3, Validators.codePointLength("A😀中"));
    assertEquals(0, Validators.codePointLength(""));
  }
}
