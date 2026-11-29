package com.campus.market.service;

import com.campus.market.domain.AccountStatus;
import com.campus.market.domain.Product;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.exception.AuthException;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.PermissionException;
import com.campus.market.infrastructure.MarketData;
import java.util.Arrays;

/** 统一执行账号状态、角色和数据归属校验。 */
public final class AccessGuard {

  private final MarketData data;

  public AccessGuard(MarketData data) {
    this.data = data;
  }

  User requireActive(long userId) {
    User user = data.findUser(userId).orElseThrow(() -> new AuthException("账号不存在或会话已失效，请重新登录"));
    if (user.getStatus() != AccountStatus.ACTIVE) {
      throw new PermissionException("账号已被停用，不能执行该操作");
    }
    return user;
  }

  User requireRole(long userId, Role... allowed) {
    User user = requireActive(userId);
    boolean matched = Arrays.stream(allowed).anyMatch(role -> role == user.getRole());
    if (!matched) {
      throw new PermissionException("当前角色无权执行该操作");
    }
    return user;
  }

  Product requireProduct(long productId) {
    return data.findProduct(productId).orElseThrow(() -> new NotFoundException("商品不存在或已被删除"));
  }

  Product requireOwnedProduct(long sellerId, long productId) {
    Product product = requireProduct(productId);
    if (product.getSellerId() != sellerId) {
      throw new PermissionException("只能操作本人发布的商品");
    }
    return product;
  }
}
