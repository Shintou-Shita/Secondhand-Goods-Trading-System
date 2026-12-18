package com.campus.market;

import com.campus.market.domain.Product;
import com.campus.market.domain.ProductCondition;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.domain.value.ProductDraft;
import com.campus.market.infrastructure.DataStore;
import com.campus.market.infrastructure.InMemoryDataStore;
import com.campus.market.infrastructure.JsonDataStore;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.PasswordHasher;
import com.campus.market.infrastructure.SystemTimeProvider;
import com.campus.market.infrastructure.TimeProvider;
import com.campus.market.service.AccessGuard;
import com.campus.market.service.AuditService;
import com.campus.market.service.AuthService;
import com.campus.market.service.CatalogService;
import com.campus.market.service.NotificationService;
import com.campus.market.service.ReportService;
import com.campus.market.service.ReservationService;
import com.campus.market.service.ReviewService;
import com.campus.market.service.SchedulerService;
import com.campus.market.service.SessionManager;
import com.campus.market.service.StatisticsService;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** 应用门面。集中组装仓储、领域服务和演示数据，供桌面界面调用。 */
public final class Marketplace implements AutoCloseable {

  private final MarketData data;
  private final SessionManager sessions;
  private final AuthService auth;
  private final AuditService audit;
  private final NotificationService notifications;
  private final CatalogService catalog;
  private final ReviewService reviews;
  private final ReservationService reservations;
  private final ReportService reports;
  private final StatisticsService statistics;
  private final SchedulerService scheduler;

  /**
   * 创建应用门面。
   *
   * @param store 数据存储
   * @param time 时间源
   * @param hashIterations 密码哈希迭代次数
   * @param schedulerEnabled 是否启动预约超时定时任务
   * @param seedDemo 空库时是否写入演示数据
   */
  public Marketplace(
      DataStore store,
      TimeProvider time,
      int hashIterations,
      boolean schedulerEnabled,
      boolean seedDemo) {
    MarketData loaded = store.load();
    this.data = loaded == null ? new MarketData() : loaded;
    this.data.attach(store);
    this.sessions = new SessionManager(time);
    AccessGuard guard = new AccessGuard(data);
    this.audit = new AuditService(data, time, guard);
    this.notifications = new NotificationService(data, time);
    PasswordHasher hasher = new PasswordHasher(hashIterations);
    this.auth = new AuthService(data, time, hasher, sessions, audit);
    this.catalog = new CatalogService(data, time, guard, audit);
    this.reviews = new ReviewService(data, time, guard, notifications, audit);
    this.reservations = new ReservationService(data, time, guard, notifications, audit);
    this.reports = new ReportService(data, time, guard, notifications, audit, reservations);
    this.statistics = new StatisticsService(data, time, guard);
    if (data.getUsers().isEmpty() && seedDemo) {
      seedDemoData(time);
    }
    if (schedulerEnabled) {
      this.scheduler = new SchedulerService(reservations);
      this.scheduler.start();
    } else {
      this.scheduler = null;
    }
  }

  /** 打开持久化文件；文件不存在时自动创建并写入演示数据。 */
  public static Marketplace open(Path dataFile) {
    return new Marketplace(
        new JsonDataStore(dataFile),
        new SystemTimeProvider(),
        PasswordHasher.DEFAULT_ITERATIONS,
        true,
        true);
  }

  /** 测试用内存实例，不写入文件。 */
  public static Marketplace inMemory(TimeProvider time) {
    return new Marketplace(
        new InMemoryDataStore(), time, PasswordHasher.DEFAULT_ITERATIONS, false, false);
  }

  /** 测试用内存实例，可降低 PBKDF2 迭代次数以加速批量账号创建。 */
  public static Marketplace inMemory(TimeProvider time, int hashIterations) {
    return new Marketplace(new InMemoryDataStore(), time, hashIterations, false, false);
  }

  /** 带演示数据的内存实例，用于截图和手工演示。 */
  public static Marketplace demo(TimeProvider time) {
    return new Marketplace(new InMemoryDataStore(), time, 1_000, false, true);
  }

  public User login(String account, String password) {
    return auth.login(account, password);
  }

  public User register(String username, String phone, String email, String rawPassword, Role role) {
    return auth.register(username, phone, email, rawPassword, role);
  }

  public void logout() {
    var session = sessions.peek();
    if (session == null) {
      sessions.logout();
    } else {
      auth.logout(session.getUserId());
    }
  }

  /** 当前登录用户；会话超时返回 null。 */
  public User currentUser() {
    var session = sessions.current();
    if (session == null) {
      return null;
    }
    return data.findUser(session.getUserId()).orElse(null);
  }

  public boolean isSessionExpired() {
    return sessions.isExpired();
  }

  public void touchSession() {
    sessions.current();
  }

  public SessionManager sessions() {
    return sessions;
  }

  public AuthService auth() {
    return auth;
  }

  public AuditService audit() {
    return audit;
  }

  public NotificationService notifications() {
    return notifications;
  }

  public CatalogService catalog() {
    return catalog;
  }

  public ReviewService reviews() {
    return reviews;
  }

  public ReservationService reservations() {
    return reservations;
  }

  public ReportService reports() {
    return reports;
  }

  public StatisticsService statistics() {
    return statistics;
  }

  public Optional<User> findUser(long userId) {
    synchronized (data) {
      return data.findUser(userId);
    }
  }

  public String usernameOf(long userId) {
    return findUser(userId).map(User::getUsername).orElse("未知用户");
  }

  @Override
  public void close() {
    if (scheduler != null) {
      scheduler.close();
    }
  }

  private void seedDemoData(TimeProvider time) {
    User admin = auth.createPresetAdmin("admin", "13800000000", "admin@campus.local", "admin123");
    User seller1 =
        auth.register("linxiao", "13900000001", "linxiao@campus.local", "seller123", Role.SELLER);
    User seller2 =
        auth.register("chenyu", "13900000002", "chenyu@campus.local", "seller123", Role.SELLER);
    final User buyer1 =
        auth.register("xiaobei", "13700000001", "xiaobei@campus.local", "buyer123", Role.BUYER);
    final User buyer2 =
        auth.register("zhouzhou", "13700000002", "zhouzhou@campus.local", "buyer123", Role.BUYER);

    long digital = catalog.createCategory(admin.getUserId(), "数码电子").getCategoryId();
    long books = catalog.createCategory(admin.getUserId(), "教材图书").getCategoryId();
    long life = catalog.createCategory(admin.getUserId(), "生活用品").getCategoryId();
    long sports = catalog.createCategory(admin.getUserId(), "运动户外").getCategoryId();

    publish(
        admin,
        seller1,
        new ProductDraft(
            digital,
            "九成新 iPad Air 5 64G 蓝色",
            "自用 iPad Air 5，64G 蓝色，功能正常，屏幕无划痕，附原装充电器和保护壳。",
            new BigDecimal("2599.00"),
            ProductCondition.GOOD,
            "东校区",
            List.of("https://picsum.photos/seed/ipad-air/640/480")));
    Product book =
        publish(
            admin,
            seller1,
            new ProductDraft(
                books,
                "《软件工程导论》第六版 张海藩",
                "课程教材，笔记很少，重点章节有少量荧光笔标记，不影响阅读。",
                new BigDecimal("25.00"),
                ProductCondition.LIKE_NEW,
                "西校区",
                List.of("https://picsum.photos/seed/se-book/640/480")));
    publish(
        admin,
        seller2,
        new ProductDraft(
            sports,
            "捷安特山地自行车 ATX 720",
            "毕业出，骑行两年，变速正常，刹车刚换过，赠送车锁和打气筒。",
            new BigDecimal("680.00"),
            ProductCondition.GOOD,
            "南校区",
            List.of("https://picsum.photos/seed/giant-bike/640/480")));
    final Product fridge =
        publish(
            admin,
            seller2,
            new ProductDraft(
                life,
                "宿舍小冰箱 48L 静音款",
                "宿舍用小冰箱，制冷正常，声音很小，因换宿舍出售，可当面通电验货。",
                new BigDecimal("220.00"),
                ProductCondition.FAIR,
                "北校区",
                List.of("https://picsum.photos/seed/mini-fridge/640/480")));
    Product chair =
        publish(
            admin,
            seller2,
            new ProductDraft(
                life,
                "人体工学椅 办公学习两用",
                "网面透气，腰托可调，使用一年，功能完好，适合宿舍或自习室使用。",
                new BigDecimal("450.00"),
                ProductCondition.GOOD,
                "东校区",
                List.of("https://picsum.photos/seed/ergo-chair/640/480")));

    Product pending =
        catalog.createDraft(
            seller1.getUserId(),
            new ProductDraft(
                digital,
                "罗技 MX Master 3S 无线鼠标",
                "自用半年，滚轮和按键正常，附 Type-C 充电线，因换设备出售。",
                new BigDecimal("399.00"),
                ProductCondition.LIKE_NEW,
                "东校区",
                List.of("https://picsum.photos/seed/mx-master/640/480")));
    catalog.submitForReview(seller1.getUserId(), pending.getProductId());

    reservations.reserve(
        buyer1.getUserId(), book.getProductId(), time.now().plusDays(2), "周三下午三点后方便交易");
    reservations.reserve(
        buyer2.getUserId(), chair.getProductId(), time.now().plusDays(1), "可以到东校区自取");
    reservations.confirm(seller2.getUserId(), latestReservationOf(buyer2.getUserId()));
    reservations.complete(buyer2.getUserId(), latestReservationOf(buyer2.getUserId()));
    reports.submit(
        buyer2.getUserId(), fridge.getProductId(), "描述与实物不符", "商品描述写的是九成新，但图片里能看到明显划痕，请管理员核实处理。");
  }

  private Product publish(User admin, User seller, ProductDraft draft) {
    Product product = catalog.createDraft(seller.getUserId(), draft);
    ReviewTask task = catalog.submitForReview(seller.getUserId(), product.getProductId());
    reviews.review(
        admin.getUserId(),
        task.getTaskId(),
        com.campus.market.domain.ReviewStatus.APPROVED,
        null,
        product.getVersion());
    return product;
  }

  private long latestReservationOf(long buyerId) {
    return reservations.listForBuyer(buyerId).stream()
        .max(
            java.util.Comparator.comparingLong(
                com.campus.market.domain.Reservation::getReservationId))
        .orElseThrow()
        .getReservationId();
  }
}
