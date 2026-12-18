package com.campus.market.service;

import com.campus.market.domain.AccountStatus;
import com.campus.market.domain.Category;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductImage;
import com.campus.market.domain.ProductRevision;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.ReviewStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.Role;
import com.campus.market.domain.SortOrder;
import com.campus.market.domain.User;
import com.campus.market.domain.value.PageResult;
import com.campus.market.domain.value.ProductDraft;
import com.campus.market.domain.value.ProductQuery;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.NotFoundException;
import com.campus.market.exception.PermissionException;
import com.campus.market.exception.ValidationException;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.TimeProvider;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** 商品目录服务：草稿、编辑、上下架、提交审核、组合查询和可见性控制。 */
public final class CatalogService {

  public static final List<String> CAMPUSES = List.of("东校区", "西校区", "南校区", "北校区");
  private static final Set<String> CAMPUS_SET = Set.copyOf(CAMPUSES);
  private static final int MAX_PAGE_SIZE = 100;

  private final MarketData data;
  private final TimeProvider time;
  private final AccessGuard guard;
  private final AuditService audit;

  public CatalogService(MarketData data, TimeProvider time, AccessGuard guard, AuditService audit) {
    this.data = data;
    this.time = time;
    this.guard = guard;
    this.audit = audit;
  }

  /** 创建商品草稿。草稿不会进入公开搜索。 */
  public Product createDraft(long sellerId, ProductDraft draft) {
    synchronized (data) {
      User seller = guard.requireRole(sellerId, Role.SELLER);
      ProductDraft clean = validateDraft(draft);
      Product product = new Product();
      product.setProductId(data.nextId("product"));
      product.setSellerId(seller.getUserId());
      applyDraft(product, clean);
      product.setStatus(ProductStatus.DRAFT);
      product.setVersion(1);
      product.setCreatedAt(time.now());
      product.setUpdatedAt(time.now());
      data.getProducts().add(product);
      data.save();
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "PRODUCT",
          product.getProductId(),
          "CREATE_DRAFT",
          "SUCCESS",
          "创建商品草稿：" + product.getTitle());
      return product;
    }
  }

  /** 编辑草稿、审核未通过或已下架商品的关键字段。 */
  public Product updateDraft(long sellerId, long productId, ProductDraft draft) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Product product = guard.requireOwnedProduct(sellerId, productId);
      if (!product.getStatus().isKeyFieldEditable()) {
        throw new ConflictException("当前状态不能修改标题、价格等关键字段，请先下架或等待审核结束");
      }
      ProductDraft clean = validateDraft(draft);
      applyDraft(product, clean);
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(time.now());
      data.save();
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "PRODUCT",
          productId,
          "UPDATE_DRAFT",
          "SUCCESS",
          "更新商品字段");
      return product;
    }
  }

  /** 已发布商品可直接修改描述和图片，并保留修改前后的版本记录。 */
  public Product updatePublishedContent(
      long sellerId, long productId, String description, List<String> imageUrls) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Product product = guard.requireOwnedProduct(sellerId, productId);
      if (product.getStatus() != ProductStatus.PUBLISHED) {
        throw new ConflictException("只有已发布商品可以直接修改描述和图片");
      }
      String cleanDescription = Validators.requireText(description, "商品描述", 10, 2000);
      List<String> cleanImages = validateImages(imageUrls);
      List<String> beforeImages = product.getImages().stream().map(ProductImage::getUrl).toList();
      ProductRevision revision = new ProductRevision();
      revision.setRevisionId(data.nextId("revision"));
      revision.setProductId(productId);
      revision.setEditorId(sellerId);
      revision.setBeforeDescription(product.getDescription());
      revision.setAfterDescription(cleanDescription);
      revision.setBeforeImages(beforeImages);
      revision.setAfterImages(cleanImages);
      revision.setCreatedAt(time.now());
      data.getRevisions().add(revision);
      product.setDescription(cleanDescription);
      product.setImages(buildImages(cleanImages));
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(time.now());
      data.save();
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "PRODUCT",
          productId,
          "UPDATE_PUBLISHED_CONTENT",
          "SUCCESS",
          "修改已发布商品描述或图片，版本记录 " + revision.getRevisionId());
      return product;
    }
  }

  /** 卖家下架已发布商品。已预约商品不能直接下架。 */
  public Product offShelf(long sellerId, long productId) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Product product = guard.requireOwnedProduct(sellerId, productId);
      if (product.getStatus() == ProductStatus.OFF_SHELF) {
        return product;
      }
      if (product.getStatus() != ProductStatus.PUBLISHED) {
        throw new ConflictException("只有已发布商品可以下架；有有效预约时请先处理预约");
      }
      if (data.hasActiveReservation(productId)) {
        throw new ConflictException("商品存在有效预约，请先取消或完成预约");
      }
      product.setStatus(ProductStatus.OFF_SHELF);
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(time.now());
      data.save();
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "PRODUCT",
          productId,
          "OFF_SHELF",
          "SUCCESS",
          "卖家下架商品");
      return product;
    }
  }

  /** 提交审核。重复提交返回已有待审核任务，不重复生成。 */
  public ReviewTask submitForReview(long sellerId, long productId) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      Product product = guard.requireOwnedProduct(sellerId, productId);
      if (product.getStatus() == ProductStatus.PENDING_REVIEW) {
        return data.getReviewTasks().stream()
            .filter(task -> task.getProductId() == productId)
            .filter(task -> task.getStatus() == ReviewStatus.PENDING)
            .findFirst()
            .orElseThrow(() -> new ConflictException("商品处于待审核状态，但审核任务不存在"));
      }
      if (!product.getStatus().isKeyFieldEditable()) {
        throw new ConflictException("当前状态不能提交审核");
      }
      validateDraft(toDraft(product));
      ReviewTask task = new ReviewTask();
      task.setTaskId(data.nextId("reviewTask"));
      task.setProductId(productId);
      task.setStatus(ReviewStatus.PENDING);
      task.setCreatedAt(time.now());
      data.getReviewTasks().add(task);
      product.setStatus(ProductStatus.PENDING_REVIEW);
      product.setRejectReason(null);
      product.setVersion(product.getVersion() + 1);
      product.setUpdatedAt(time.now());
      data.save();
      audit.record(
          sellerId,
          seller.getUsername(),
          Role.SELLER,
          "PRODUCT",
          productId,
          "SUBMIT_REVIEW",
          "SUCCESS",
          "提交审核任务 " + task.getTaskId());
      return task;
    }
  }

  public List<Product> listSellerProducts(long sellerId) {
    synchronized (data) {
      guard.requireRole(sellerId, Role.SELLER);
      return data.getProducts().stream()
          .filter(product -> product.getSellerId() == sellerId)
          .sorted(
              Comparator.comparing(Product::getUpdatedAt)
                  .thenComparingLong(Product::getProductId)
                  .reversed())
          .toList();
    }
  }

  public List<Product> listAllProducts(long adminId) {
    synchronized (data) {
      guard.requireRole(adminId, Role.ADMIN);
      return data.getProducts().stream()
          .sorted(
              Comparator.comparing(Product::getUpdatedAt)
                  .thenComparingLong(Product::getProductId)
                  .reversed())
          .toList();
    }
  }

  /** 组合查询。游客和买家只能看到已发布商品；卖家额外看到本人商品；管理员看到全部。 */
  public PageResult<Product> search(ProductQuery query, Long viewerId) {
    synchronized (data) {
      validateQuery(query);
      User viewer = viewerId == null ? null : requireActiveViewer(viewerId);
      int page = Math.max(query.page(), 1);
      int pageSize = query.pageSize() <= 0 ? 20 : Math.min(query.pageSize(), MAX_PAGE_SIZE);
      String keyword =
          query.keyword() == null ? "" : query.keyword().trim().toLowerCase(Locale.ROOT);
      List<Product> filtered =
          data.getProducts().stream()
              .filter(product -> isVisibleInSearch(product, viewer))
              .filter(
                  product ->
                      keyword.isEmpty()
                          || product.getTitle().toLowerCase(Locale.ROOT).contains(keyword)
                          || product.getDescription().toLowerCase(Locale.ROOT).contains(keyword))
              .filter(
                  product ->
                      query.categoryId() <= 0 || product.getCategoryId() == query.categoryId())
              .filter(
                  product ->
                      query.minPrice() == null
                          || product.getPrice().compareTo(query.minPrice()) >= 0)
              .filter(
                  product ->
                      query.maxPrice() == null
                          || product.getPrice().compareTo(query.maxPrice()) <= 0)
              .filter(
                  product ->
                      query.condition() == null || product.getCondition() == query.condition())
              .filter(
                  product ->
                      query.campus() == null
                          || query.campus().isBlank()
                          || product.getCampus().equals(query.campus()))
              .sorted(comparator(query.sort()))
              .toList();
      int total = filtered.size();
      int fromIndex = Math.min((page - 1) * pageSize, total);
      int toIndex = Math.min(fromIndex + pageSize, total);
      return new PageResult<>(filtered.subList(fromIndex, toIndex), total, page, pageSize);
    }
  }

  /** 查看商品详情。已预约商品允许通过直接链接查看，但不能再发起预约。 */
  public Product getForViewer(long productId, Long viewerId) {
    synchronized (data) {
      Product product = guard.requireProduct(productId);
      if (viewerId == null) {
        if (!product.isDirectlyViewable()) {
          throw new NotFoundException("商品不存在或当前不可见");
        }
        return product;
      }
      User viewer = requireActiveViewer(viewerId);
      if (viewer.getRole() == Role.ADMIN) {
        return product;
      }
      if (viewer.getRole() == Role.SELLER && product.getSellerId() == viewerId) {
        return product;
      }
      if (product.isDirectlyViewable()) {
        return product;
      }
      throw new NotFoundException("商品不存在或当前不可见");
    }
  }

  /** 内部服务读取，不执行可见性校验。 */
  public Product getProduct(long productId) {
    synchronized (data) {
      return guard.requireProduct(productId);
    }
  }

  public List<Category> categories() {
    synchronized (data) {
      return data.getCategories().stream()
          .filter(Category::isActive)
          .sorted(Comparator.comparingLong(Category::getCategoryId))
          .toList();
    }
  }

  public String categoryName(long categoryId) {
    return data.findCategory(categoryId).map(Category::getName).orElse("未分类");
  }

  /** 管理员维护分类名称。 */
  public Category createCategory(long adminId, String name) {
    synchronized (data) {
      final User admin = guard.requireRole(adminId, Role.ADMIN);
      String cleanName = Validators.requireText(name, "分类名称", 2, 20);
      if (data.findCategoryByName(cleanName).isPresent()) {
        throw new ConflictException("分类名称已存在");
      }
      Category category = new Category(data.nextId("category"), cleanName);
      data.getCategories().add(category);
      data.save();
      audit.record(
          adminId,
          admin.getUsername(),
          Role.ADMIN,
          "CATEGORY",
          category.getCategoryId(),
          "CREATE_CATEGORY",
          "SUCCESS",
          "新增分类：" + cleanName);
      return category;
    }
  }

  public ProductDraft toDraft(Product product) {
    return new ProductDraft(
        product.getCategoryId(),
        product.getTitle(),
        product.getDescription(),
        product.getPrice(),
        product.getCondition(),
        product.getCampus(),
        product.getImages().stream().map(ProductImage::getUrl).toList());
  }

  /** 校验商品表单，非法时抛异常并指出具体字段。 */
  public ProductDraft validateDraft(ProductDraft draft) {
    if (draft == null) {
      throw new ValidationException("商品信息不能为空");
    }
    Category category =
        data.findCategory(draft.categoryId())
            .orElseThrow(() -> new ValidationException("请选择有效的商品分类"));
    if (!category.isActive()) {
      throw new ValidationException("该分类已停用，请选择其他分类");
    }
    final String title = Validators.requireText(draft.title(), "商品标题", 5, 60);
    final String description = Validators.requireText(draft.description(), "商品描述", 10, 2000);
    if (draft.price() == null) {
      throw new ValidationException("请填写商品价格");
    }
    if (draft.price().scale() > 2) {
      throw new ValidationException("价格最多保留两位小数");
    }
    BigDecimal min = new BigDecimal("0.01");
    BigDecimal max = new BigDecimal("99999.99");
    if (draft.price().compareTo(min) < 0 || draft.price().compareTo(max) > 0) {
      throw new ValidationException("价格必须在 0.01 至 99999.99 元之间");
    }
    if (draft.condition() == null) {
      throw new ValidationException("请选择商品成色");
    }
    String campus = draft.campus() == null ? "" : draft.campus().trim();
    if (!CAMPUS_SET.contains(campus)) {
      throw new ValidationException("请选择有效的校区");
    }
    List<String> images = validateImages(draft.imageUrls());
    return new ProductDraft(
        category.getCategoryId(),
        title,
        description,
        draft.price(),
        draft.condition(),
        campus,
        images);
  }

  private List<String> validateImages(List<String> imageUrls) {
    List<String> clean = new ArrayList<>();
    if (imageUrls != null) {
      for (String url : imageUrls) {
        if (url != null && !url.isBlank()) {
          clean.add(url.trim());
        }
      }
    }
    if (clean.size() < 1 || clean.size() > 9) {
      throw new ValidationException("商品图片数量应为 1 至 9 张");
    }
    for (String url : clean) {
      if (url.length() > 300) {
        throw new ValidationException("单张图片地址不能超过 300 个字符");
      }
    }
    return List.copyOf(clean);
  }

  private void applyDraft(Product product, ProductDraft draft) {
    product.setCategoryId(draft.categoryId());
    product.setTitle(draft.title());
    product.setDescription(draft.description());
    product.setPrice(draft.price());
    product.setCondition(draft.condition());
    product.setCampus(draft.campus());
    product.setImages(buildImages(draft.imageUrls()));
  }

  private List<ProductImage> buildImages(List<String> urls) {
    List<ProductImage> images = new ArrayList<>();
    int index = 0;
    for (String url : urls) {
      images.add(new ProductImage(data.nextId("image"), url, index++));
    }
    return images;
  }

  private User requireActiveViewer(long viewerId) {
    User viewer =
        data.findUser(viewerId).orElseThrow(() -> new PermissionException("当前账号不存在，请重新登录"));
    if (viewer.getStatus() != AccountStatus.ACTIVE) {
      throw new PermissionException("账号已被停用，不能继续浏览");
    }
    return viewer;
  }

  private boolean isVisibleInSearch(Product product, User viewer) {
    if (product.isViolationFlag()) {
      return false;
    }
    if (viewer == null) {
      return product.getStatus().isPubliclyListed();
    }
    if (viewer.getRole() == Role.ADMIN) {
      return true;
    }
    if (viewer.getRole() == Role.SELLER && product.getSellerId() == viewer.getUserId()) {
      return true;
    }
    return product.getStatus().isPubliclyListed();
  }

  private static Comparator<Product> comparator(SortOrder sort) {
    Comparator<Product> byIdDesc = Comparator.comparingLong(Product::getProductId).reversed();
    if (sort == SortOrder.PRICE_ASC) {
      return Comparator.comparing(Product::getPrice).thenComparing(byIdDesc);
    }
    if (sort == SortOrder.PRICE_DESC) {
      return Comparator.comparing(Product::getPrice).reversed().thenComparing(byIdDesc);
    }
    return (left, right) -> {
      LocalDateTime l = left.getPublishedAt();
      LocalDateTime r = right.getPublishedAt();
      int compared;
      if (l == null && r == null) {
        compared = 0;
      } else if (l == null) {
        compared = 1;
      } else if (r == null) {
        compared = -1;
      } else {
        compared = r.compareTo(l);
      }
      return compared != 0 ? compared : byIdDesc.compare(left, right);
    };
  }

  private static void validateQuery(ProductQuery query) {
    if (query == null) {
      throw new ValidationException("查询条件不能为空");
    }
    if (query.page() < 1) {
      throw new ValidationException("页码必须大于等于 1");
    }
    if (query.pageSize() < 1 || query.pageSize() > MAX_PAGE_SIZE) {
      throw new ValidationException("每页数量必须在 1 至 100 之间");
    }
    if (query.keyword() != null && query.keyword().trim().length() > 50) {
      throw new ValidationException("搜索关键词不能超过 50 个字符");
    }
    if (query.minPrice() != null && query.minPrice().signum() < 0) {
      throw new ValidationException("最低价不能为负数");
    }
    if (query.maxPrice() != null && query.maxPrice().signum() < 0) {
      throw new ValidationException("最高价不能为负数");
    }
    if (query.minPrice() != null
        && query.maxPrice() != null
        && query.minPrice().compareTo(query.maxPrice()) > 0) {
      throw new ValidationException("最低价不能高于最高价");
    }
  }

  /** 仅用于测试与初始化时按 ID 查找分类。 */
  public Optional<Category> findCategory(long categoryId) {
    return data.findCategory(categoryId);
  }
}
