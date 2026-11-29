package com.campus.market.domain;

/** 卖家角色。 */
public class Seller extends User {

  public Seller() {
    super();
  }

  @Override
  public Role getRole() {
    return Role.SELLER;
  }
}
