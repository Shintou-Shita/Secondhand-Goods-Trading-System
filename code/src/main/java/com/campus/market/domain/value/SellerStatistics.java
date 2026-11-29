package com.campus.market.domain.value;

import com.campus.market.domain.ProductStatus;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** 卖家经营统计结果。统计口径在 StatisticsService 中集中实现。 */
public class SellerStatistics {

  private final LocalDateTime from;
  private final LocalDateTime to;
  private final Map<ProductStatus, Integer> productStatusCounts;
  private final int reservationCount;
  private final int completedCount;
  private final int cancelledCount;

  public SellerStatistics(
      LocalDateTime from,
      LocalDateTime to,
      Map<ProductStatus, Integer> productStatusCounts,
      int reservationCount,
      int completedCount,
      int cancelledCount) {
    this.from = from;
    this.to = to;
    EnumMap<ProductStatus, Integer> copy = new EnumMap<>(ProductStatus.class);
    copy.putAll(productStatusCounts);
    this.productStatusCounts = Collections.unmodifiableMap(copy);
    this.reservationCount = reservationCount;
    this.completedCount = completedCount;
    this.cancelledCount = cancelledCount;
  }

  public LocalDateTime getFrom() {
    return from;
  }

  public LocalDateTime getTo() {
    return to;
  }

  public Map<ProductStatus, Integer> getProductStatusCounts() {
    return productStatusCounts;
  }

  public int getReservationCount() {
    return reservationCount;
  }

  public int getCompletedCount() {
    return completedCount;
  }

  public int getCancelledCount() {
    return cancelledCount;
  }

  public int totalProducts() {
    return productStatusCounts.values().stream().mapToInt(Integer::intValue).sum();
  }
}
