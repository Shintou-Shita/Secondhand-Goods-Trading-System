package com.campus.market.domain;

/** 商品分类。分类名称全局唯一。 */
public class Category {

  private long categoryId;
  private String name;
  private boolean active = true;

  public Category() {
    // Gson 反序列化需要无参构造器。
  }

  public Category(long categoryId, String name) {
    this.categoryId = categoryId;
    this.name = name;
    this.active = true;
  }

  public long getCategoryId() {
    return categoryId;
  }

  public void setCategoryId(long categoryId) {
    this.categoryId = categoryId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
