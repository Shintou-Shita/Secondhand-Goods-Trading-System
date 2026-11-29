package com.campus.market.domain;

/** 系统角色。管理员由平台预置，买家与卖家可自助注册。 */
public enum Role {
  BUYER("买家"),
  SELLER("卖家"),
  ADMIN("管理员");

  private final String label;

  Role(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
