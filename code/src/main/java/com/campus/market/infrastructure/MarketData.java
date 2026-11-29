package com.campus.market.infrastructure;

import com.campus.market.domain.Category;
import com.campus.market.domain.Notification;
import com.campus.market.domain.OperationLog;
import com.campus.market.domain.Product;
import com.campus.market.domain.ProductRevision;
import com.campus.market.domain.Report;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.ReviewTask;
import com.campus.market.domain.User;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 应用内存数据模型，也是 JSON 持久化的根对象。 */
public class MarketData {

  private List<User> users = new ArrayList<>();
  private List<Category> categories = new ArrayList<>();
  private List<Product> products = new ArrayList<>();
  private List<ProductRevision> revisions = new ArrayList<>();
  private List<Reservation> reservations = new ArrayList<>();
  private List<Report> reports = new ArrayList<>();
  private List<ReviewTask> reviewTasks = new ArrayList<>();
  private List<Notification> notifications = new ArrayList<>();
  private List<OperationLog> logs = new ArrayList<>();
  private Map<String, Long> counters = new HashMap<>();

  private transient DataStore store;

  public MarketData() {
    // Gson 反序列化需要无参构造器。
  }

  public void attach(DataStore store) {
    this.store = store;
  }

  public void save() {
    if (store != null) {
      store.save(this);
    }
  }

  public long nextId(String key) {
    if (counters == null) {
      counters = new HashMap<>();
    }
    long next = counters.getOrDefault(key, 0L) + 1;
    counters.put(key, next);
    return next;
  }

  public Optional<User> findUser(long userId) {
    return users.stream().filter(user -> user.getUserId() == userId).findFirst();
  }

  public Optional<User> findByUsername(String username) {
    return users.stream().filter(user -> user.getUsername().equalsIgnoreCase(username)).findFirst();
  }

  public Optional<User> findByPhone(String phone) {
    return users.stream().filter(user -> user.getPhone().equals(phone)).findFirst();
  }

  public Optional<User> findByEmail(String email) {
    return users.stream().filter(user -> user.getEmail().equalsIgnoreCase(email)).findFirst();
  }

  public Optional<User> findByAccount(String account) {
    return users.stream()
        .filter(
            user -> user.getUsername().equalsIgnoreCase(account) || user.getPhone().equals(account))
        .findFirst();
  }

  public Optional<Product> findProduct(long productId) {
    return products.stream().filter(product -> product.getProductId() == productId).findFirst();
  }

  public Optional<Reservation> findReservation(long reservationId) {
    return reservations.stream()
        .filter(reservation -> reservation.getReservationId() == reservationId)
        .findFirst();
  }

  public Optional<Report> findReport(long reportId) {
    return reports.stream().filter(report -> report.getReportId() == reportId).findFirst();
  }

  public Optional<ReviewTask> findReviewTask(long taskId) {
    return reviewTasks.stream().filter(task -> task.getTaskId() == taskId).findFirst();
  }

  public Optional<Category> findCategory(long categoryId) {
    return categories.stream()
        .filter(category -> category.getCategoryId() == categoryId)
        .findFirst();
  }

  public Optional<Category> findCategoryByName(String name) {
    return categories.stream()
        .filter(category -> category.getName().equalsIgnoreCase(name))
        .findFirst();
  }

  public Optional<Reservation> activeReservationForProduct(long productId) {
    return reservations.stream()
        .filter(reservation -> reservation.getProductId() == productId)
        .filter(reservation -> reservation.getStatus().isActive())
        .findFirst();
  }

  public boolean hasActiveReservation(long productId) {
    return activeReservationForProduct(productId).isPresent();
  }

  public List<Reservation> reservationsForProduct(long productId) {
    return reservations.stream()
        .filter(reservation -> reservation.getProductId() == productId)
        .toList();
  }

  public List<Reservation> activeReservationsOfSeller(long sellerId) {
    return reservations.stream()
        .filter(
            reservation ->
                reservation.getStatus() == ReservationStatus.CANCELLED
                    || reservation.getStatus() == ReservationStatus.CONFIRMED
                    || reservation.getStatus() == ReservationStatus.PENDING)
        .filter(
            reservation -> {
              Optional<Product> product = findProduct(reservation.getProductId());
              return product.isPresent() && product.get().getSellerId() == sellerId;
            })
        .toList();
  }

  public List<User> getUsers() {
    return users;
  }

  public void setUsers(List<User> users) {
    this.users = users == null ? new ArrayList<>() : users;
  }

  public List<Category> getCategories() {
    return categories;
  }

  public void setCategories(List<Category> categories) {
    this.categories = categories == null ? new ArrayList<>() : categories;
  }

  public List<Product> getProducts() {
    return products;
  }

  public void setProducts(List<Product> products) {
    this.products = products == null ? new ArrayList<>() : products;
  }

  public List<ProductRevision> getRevisions() {
    return revisions;
  }

  public void setRevisions(List<ProductRevision> revisions) {
    this.revisions = revisions == null ? new ArrayList<>() : revisions;
  }

  public List<Reservation> getReservations() {
    return reservations;
  }

  public void setReservations(List<Reservation> reservations) {
    this.reservations = reservations == null ? new ArrayList<>() : reservations;
  }

  public List<Report> getReports() {
    return reports;
  }

  public void setReports(List<Report> reports) {
    this.reports = reports == null ? new ArrayList<>() : reports;
  }

  public List<ReviewTask> getReviewTasks() {
    return reviewTasks;
  }

  public void setReviewTasks(List<ReviewTask> reviewTasks) {
    this.reviewTasks = reviewTasks == null ? new ArrayList<>() : reviewTasks;
  }

  public List<Notification> getNotifications() {
    return notifications;
  }

  public void setNotifications(List<Notification> notifications) {
    this.notifications = notifications == null ? new ArrayList<>() : notifications;
  }

  public List<OperationLog> getLogs() {
    return logs;
  }

  public void setLogs(List<OperationLog> logs) {
    this.logs = logs == null ? new ArrayList<>() : logs;
  }

  public Map<String, Long> getCounters() {
    return counters;
  }

  public void setCounters(Map<String, Long> counters) {
    this.counters = counters == null ? new HashMap<>() : counters;
  }

  public DataStore getStore() {
    return store;
  }
}
