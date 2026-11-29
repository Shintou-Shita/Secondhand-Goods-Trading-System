package com.campus.market.domain;

/** 买家角色。 */
public class Buyer extends User {

  public Buyer() {
    super();
  }

  @Override
  public Role getRole() {
    return Role.BUYER;
  }
}
