package com.campus.market.domain;

import java.time.LocalDateTime;
import java.util.List;

/** 已发布商品修改描述或图片时保存的版本记录。 */
public class ProductRevision {

  private long revisionId;
  private long productId;
  private long editorId;
  private String beforeDescription;
  private String afterDescription;
  private List<String> beforeImages;
  private List<String> afterImages;
  private LocalDateTime createdAt;

  public ProductRevision() {
    // Gson 反序列化需要无参构造器。
  }

  public long getRevisionId() {
    return revisionId;
  }

  public void setRevisionId(long revisionId) {
    this.revisionId = revisionId;
  }

  public long getProductId() {
    return productId;
  }

  public void setProductId(long productId) {
    this.productId = productId;
  }

  public long getEditorId() {
    return editorId;
  }

  public void setEditorId(long editorId) {
    this.editorId = editorId;
  }

  public String getBeforeDescription() {
    return beforeDescription;
  }

  public void setBeforeDescription(String beforeDescription) {
    this.beforeDescription = beforeDescription;
  }

  public String getAfterDescription() {
    return afterDescription;
  }

  public void setAfterDescription(String afterDescription) {
    this.afterDescription = afterDescription;
  }

  public List<String> getBeforeImages() {
    return beforeImages;
  }

  public void setBeforeImages(List<String> beforeImages) {
    this.beforeImages = beforeImages;
  }

  public List<String> getAfterImages() {
    return afterImages;
  }

  public void setAfterImages(List<String> afterImages) {
    this.afterImages = afterImages;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
