package com.campus.market.domain;

import java.time.LocalDateTime;

/** 站内通知。同一业务事件通过 eventKey 去重，通知不可删除。 */
public class Notification {

  private long notificationId;
  private long receiverId;
  private NotificationType type;
  private String title;
  private String content;
  private String relatedType;
  private long relatedId;
  private String eventKey;
  private LocalDateTime createdAt;
  private LocalDateTime readAt;

  public Notification() {
    // Gson 反序列化需要无参构造器。
  }

  public long getNotificationId() {
    return notificationId;
  }

  public void setNotificationId(long notificationId) {
    this.notificationId = notificationId;
  }

  public long getReceiverId() {
    return receiverId;
  }

  public void setReceiverId(long receiverId) {
    this.receiverId = receiverId;
  }

  public NotificationType getType() {
    return type;
  }

  public void setType(NotificationType type) {
    this.type = type;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public String getRelatedType() {
    return relatedType;
  }

  public void setRelatedType(String relatedType) {
    this.relatedType = relatedType;
  }

  public long getRelatedId() {
    return relatedId;
  }

  public void setRelatedId(long relatedId) {
    this.relatedId = relatedId;
  }

  public String getEventKey() {
    return eventKey;
  }

  public void setEventKey(String eventKey) {
    this.eventKey = eventKey;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getReadAt() {
    return readAt;
  }

  public void setReadAt(LocalDateTime readAt) {
    this.readAt = readAt;
  }

  public boolean isRead() {
    return readAt != null;
  }
}
