package com.campus.market.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 商品聚合根。状态迁移由 CatalogService、ReviewService 和 ReportService 统一控制。 */
public class Product {

  private long productId;
  private long sellerId;
  private long categoryId;
  private String title;
  private String description;
  private BigDecimal price = BigDecimal.ZERO;
  private ProductCondition condition;
  private String campus;
  private ProductStatus status = ProductStatus.DRAFT;
  private List<ProductImage> images = new ArrayList<>();
  private boolean violationFlag;
  private int version = 1;
  private String rejectReason;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private LocalDateTime publishedAt;
  private LocalDateTime soldAt;

  public Product() {
    // Gson 反序列化需要无参构造器。
  }

  public long getProductId() {
    return productId;
  }

  public void setProductId(long productId) {
    this.productId = productId;
  }

  public long getSellerId() {
    return sellerId;
  }

  public void setSellerId(long sellerId) {
    this.sellerId = sellerId;
  }

  public long getCategoryId() {
    return categoryId;
  }

  public void setCategoryId(long categoryId) {
    this.categoryId = categoryId;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public BigDecimal getPrice() {
    return price;
  }

  public void setPrice(BigDecimal price) {
    this.price = price;
  }

  public ProductCondition getCondition() {
    return condition;
  }

  public void setCondition(ProductCondition condition) {
    this.condition = condition;
  }

  public String getCampus() {
    return campus;
  }

  public void setCampus(String campus) {
    this.campus = campus;
  }

  public ProductStatus getStatus() {
    return status;
  }

  public void setStatus(ProductStatus status) {
    this.status = status;
  }

  public List<ProductImage> getImages() {
    return images;
  }

  public void setImages(List<ProductImage> images) {
    this.images = images == null ? new ArrayList<>() : images;
  }

  public boolean isViolationFlag() {
    return violationFlag;
  }

  public void setViolationFlag(boolean violationFlag) {
    this.violationFlag = violationFlag;
  }

  public int getVersion() {
    return version;
  }

  public void setVersion(int version) {
    this.version = version;
  }

  public String getRejectReason() {
    return rejectReason;
  }

  public void setRejectReason(String rejectReason) {
    this.rejectReason = rejectReason;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  public LocalDateTime getPublishedAt() {
    return publishedAt;
  }

  public void setPublishedAt(LocalDateTime publishedAt) {
    this.publishedAt = publishedAt;
  }

  public LocalDateTime getSoldAt() {
    return soldAt;
  }

  public void setSoldAt(LocalDateTime soldAt) {
    this.soldAt = soldAt;
  }

  public boolean isPubliclyListed() {
    return status.isPubliclyListed() && !violationFlag;
  }

  public boolean isDirectlyViewable() {
    return status.isDirectlyViewable() && !violationFlag;
  }

  public String coverImage() {
    return images.isEmpty() ? "" : images.get(0).getUrl();
  }
}
