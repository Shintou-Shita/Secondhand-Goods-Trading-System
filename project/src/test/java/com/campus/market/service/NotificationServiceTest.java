package com.campus.market.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.market.domain.Notification;
import com.campus.market.domain.NotificationType;
import com.campus.market.exception.PermissionException;
import org.junit.jupiter.api.Test;

class NotificationServiceTest extends ServiceTestBase {

  @Test
  void sameEventKeyCreatesOnlyOneNotification() {
    Notification first =
        market
            .notifications()
            .notify(
                buyer.getUserId(),
                NotificationType.SYSTEM,
                "测试通知",
                "同一事件只生成一条",
                "USER",
                buyer.getUserId(),
                "EVENT-1");
    Notification second =
        market
            .notifications()
            .notify(
                buyer.getUserId(),
                NotificationType.SYSTEM,
                "测试通知",
                "同一事件只生成一条",
                "USER",
                buyer.getUserId(),
                "EVENT-1");
    assertEquals(first.getNotificationId(), second.getNotificationId());
    assertEquals(1, market.notifications().listFor(buyer.getUserId()).size());
  }

  @Test
  void unreadCountAndMarkReadAreIdempotent() {
    Notification notification =
        market
            .notifications()
            .notify(
                buyer.getUserId(),
                NotificationType.SYSTEM,
                "未读测试",
                "内容",
                "USER",
                buyer.getUserId(),
                "EVENT-2");
    assertEquals(1, market.notifications().unreadCount(buyer.getUserId()));
    Notification read =
        market.notifications().markRead(notification.getNotificationId(), buyer.getUserId());
    assertNotNull(read.getReadAt());
    assertEquals(0, market.notifications().unreadCount(buyer.getUserId()));
    market.notifications().markRead(notification.getNotificationId(), buyer.getUserId());
    assertEquals(0, market.notifications().unreadCount(buyer.getUserId()));
  }

  @Test
  void userCannotReadAnotherUsersNotification() {
    Notification notification =
        market
            .notifications()
            .notify(
                buyer.getUserId(),
                NotificationType.SYSTEM,
                "隐私测试",
                "内容",
                "USER",
                buyer.getUserId(),
                "EVENT-3");
    assertThrows(
        PermissionException.class,
        () ->
            market.notifications().markRead(notification.getNotificationId(), buyer2.getUserId()));
    assertTrue(market.notifications().listFor(buyer2.getUserId()).isEmpty());
  }

  @Test
  void markAllReadOnlyAffectsOwnNotifications() {
    market
        .notifications()
        .notify(
            buyer.getUserId(), NotificationType.SYSTEM, "一", "内容", "USER", buyer.getUserId(), "A");
    market
        .notifications()
        .notify(
            buyer.getUserId(), NotificationType.SYSTEM, "二", "内容", "USER", buyer.getUserId(), "B");
    market
        .notifications()
        .notify(
            buyer2.getUserId(),
            NotificationType.SYSTEM,
            "三",
            "内容",
            "USER",
            buyer2.getUserId(),
            "C");
    assertEquals(2, market.notifications().markAllRead(buyer.getUserId()));
    assertEquals(0, market.notifications().unreadCount(buyer.getUserId()));
    assertEquals(1, market.notifications().unreadCount(buyer2.getUserId()));
  }
}
