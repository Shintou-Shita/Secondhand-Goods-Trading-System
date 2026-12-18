package com.campus.market.service;

import com.campus.market.Marketplace;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.domain.value.ProductDraft;
import com.campus.market.infrastructure.TimeProvider;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;

/** 服务层测试基类：固定时间、内存存储和一套常用账号。 */
public abstract class ServiceTestBase {

  protected MutableTimeProvider clock;
  protected Marketplace market;
  protected User admin;
  protected User seller;
  protected User seller2;
  protected User buyer;
  protected User buyer2;
  protected long categoryId;
  protected Product publishedProduct;

  @BeforeEach
  void setUpMarket() {
    clock = new MutableTimeProvider(LocalDateTime.of(2026, 1, 1, 10, 0));
    market = Marketplace.inMemory(clock, 1_000);
    admin = market.auth().createPresetAdmin("admin", "13800000000", "admin@test.local", "admin123");
    seller = register("seller1", "13900000001", "seller1@test.local");
    seller2 = register("seller2", "13900000002", "seller2@test.local");
    buyer = registerBuyer("buyer1", "13700000001", "buyer1@test.local");
    buyer2 = registerBuyer("buyer2", "13700000002", "buyer2@test.local");
    categoryId = market.catalog().createCategory(admin.getUserId(), "数码电子").getCategoryId();
    publishedProduct = createPublishedProduct("测试商品一", "99.00");
  }

  protected User register(String username, String phone, String email) {
    return market.auth().register(username, phone, email, "seller123", Role.SELLER);
  }

  protected User registerBuyer(String username, String phone, String email) {
    return market.auth().register(username, phone, email, "buyer123", Role.BUYER);
  }

  protected Product createDraft(String title, String price) {
    return market.catalog().createDraft(seller.getUserId(), draft(title, price));
  }

  protected Product createPublishedProduct(String title, String price) {
    Product product = createDraft(title, price);
    ReviewTask task = market.catalog().submitForReview(seller.getUserId(), product.getProductId());
    market
        .reviews()
        .review(
            admin.getUserId(), task.getTaskId(), ReviewStatus.APPROVED, null, product.getVersion());
    return product;
  }

  protected ProductDraft draft(String title, String price) {
    return new ProductDraft(
        categoryId,
        title,
        "这是一段长度足够的商品描述，用于测试商品发布流程和校验规则。",
        new BigDecimal(price),
        ProductCondition.LIKE_NEW,
        "东校区",
        List.of("https://example.com/image.jpg"));
  }

  /** 可变时间源，用于验证 24 小时超时和 30 分钟会话。 */
  public static final class MutableTimeProvider implements TimeProvider {

    private LocalDateTime now;

    public MutableTimeProvider(LocalDateTime now) {
      this.now = now;
    }

    @Override
    public LocalDateTime now() {
      return now;
    }

    public void advance(Duration duration) {
      now = now.plus(duration);
    }

    public void set(LocalDateTime value) {
      now = value;
    }
  }
}
