package com.campus.market.service;

import com.campus.market.domain.Notification;
import com.campus.market.domain.NotificationType;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.PermissionException;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.TimeProvider;
import java.util.Comparator;
import java.util.List;

/** 站内通知服务。通知按 eventKey 去重，用户只能查看和标记本人的通知。 */
public final class NotificationService {

  private final MarketData data;
  private final TimeProvider time;

  public NotificationService(MarketData data, TimeProvider time) {
    this.data = data;
    this.time = time;
  }

  /** 生成一条通知；同一业务事件重复触发时返回已有通知，不重复插入。 */
  public Notification notify(
      long receiverId,
      NotificationType type,
      String title,
      String content,
      String relatedType,
      long relatedId,
      String eventKey) {
    synchronized (data) {
      if (eventKey != null) {
        for (Notification existing : data.getNotifications()) {
          if (eventKey.equals(existing.getEventKey())) {
            return existing;
          }
        }
      }
      if (data.findUser(receiverId).isEmpty()) {
        throw new NotFoundException("通知接收人不存在");
      }
      Notification notification = new Notification();
      notification.setNotificationId(data.nextId("notification"));
      notification.setReceiverId(receiverId);
      notification.setType(type);
      notification.setTitle(title);
      notification.setContent(content);
      notification.setRelatedType(relatedType);
      notification.setRelatedId(relatedId);
      notification.setEventKey(eventKey);
      notification.setCreatedAt(time.now());
      data.getNotifications().add(notification);
      data.save();
      return notification;
    }
  }

  /** 查询本人通知，未读优先，再按时间倒序。 */
  public List<Notification> listFor(long userId) {
    synchronized (data) {
      return data.getNotifications().stream()
          .filter(notification -> notification.getReceiverId() == userId)
          .sorted(
              Comparator.comparing(Notification::isRead)
                  .thenComparing(Notification::getCreatedAt)
                  .reversed())
          .toList();
    }
  }

  /** 未读通知数量。 */
  public int unreadCount(long userId) {
    synchronized (data) {
      return (int)
          data.getNotifications().stream()
              .filter(notification -> notification.getReceiverId() == userId)
              .filter(notification -> !notification.isRead())
              .count();
    }
  }

  /** 标记本人通知为已读；重复标记保持幂等。 */
  public Notification markRead(long notificationId, long userId) {
    synchronized (data) {
      Notification notification =
          data.getNotifications().stream()
              .filter(item -> item.getNotificationId() == notificationId)
              .findFirst()
              .orElseThrow(() -> new NotFoundException("通知不存在"));
      if (notification.getReceiverId() != userId) {
        throw new PermissionException("不能查看或标记他人通知");
      }
      if (notification.getReadAt() == null) {
        notification.setReadAt(time.now());
        data.save();
      }
      return notification;
    }
  }

  /** 将本人全部通知标记为已读。 */
  public int markAllRead(long userId) {
    synchronized (data) {
      int changed = 0;
      for (Notification notification : data.getNotifications()) {
        if (notification.getReceiverId() == userId && notification.getReadAt() == null) {
          notification.setReadAt(time.now());
          changed++;
        }
      }
      if (changed > 0) {
        data.save();
      }
      return changed;
    }
  }
}
