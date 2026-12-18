package com.campus.market.domain;

/** 管理员角色，账号由平台预置。 */
public class Admin extends User {

  public Admin() {
    super();
  }

  @Override
  public Role getRole() {
    return Role.ADMIN;
  }
}
