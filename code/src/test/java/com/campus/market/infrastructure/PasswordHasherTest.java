package com.campus.market.infrastructure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

  private final PasswordHasher hasher = new PasswordHasher(1_000);

  @Test
  void hashIsSaltedAndVerifiable() {
    String first = hasher.hash("buyer123");
    String second = hasher.hash("buyer123");
    assertNotEquals(first, second);
    assertTrue(first.startsWith("pbkdf2$"));
    assertFalse(first.contains("buyer123"));
    assertTrue(hasher.matches("buyer123", first));
    assertFalse(hasher.matches("buyer124", first));
  }

  @Test
  void malformedStoredValueIsRejected() {
    assertFalse(hasher.matches("buyer123", null));
    assertFalse(hasher.matches("buyer123", "plain-text"));
    assertFalse(hasher.matches(null, hasher.hash("buyer123")));
  }

  @Test
  void lowIterationsAreRejected() {
    org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> new PasswordHasher(10));
  }
}
