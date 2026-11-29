package com.campus.market.domain;

/** 商品图片。每个商品 1 至 9 张图片。 */
public class ProductImage {

  private long imageId;
  private String url;
  private int sortOrder;

  public ProductImage() {
    // Gson 反序列化需要无参构造器。
  }

  public ProductImage(long imageId, String url, int sortOrder) {
    this.imageId = imageId;
    this.url = url;
    this.sortOrder = sortOrder;
  }

  public long getImageId() {
    return imageId;
  }

  public void setImageId(long imageId) {
    this.imageId = imageId;
  }

  public String getUrl() {
    return url;
  }

  public void setUrl(String url) {
    this.url = url;
  }

  public int getSortOrder() {
    return sortOrder;
  }

  public void setSortOrder(int sortOrder) {
    this.sortOrder = sortOrder;
  }
}
