package com.campus.market.service;

import com.campus.market.domain.Product;
import com.campus.market.domain.ProductStatus;
import com.campus.market.domain.Reservation;
import com.campus.market.domain.ReservationStatus;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.domain.value.SellerStatistics;
import com.campus.market.exception.ValidationException;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.TimeProvider;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 卖家经营统计服务。预约、完成和取消使用与明细一致的时间口径。 */
public final class StatisticsService {

  private static final int MAX_RANGE_DAYS = 366;

  private final MarketData data;
  private final TimeProvider time;
  private final AccessGuard guard;

  public StatisticsService(MarketData data, TimeProvider time, AccessGuard guard) {
    this.data = data;
    this.time = time;
    this.guard = guard;
  }

  /** 默认统计最近 30 天。 */
  public SellerStatistics defaultSummary(long sellerId) {
    LocalDateTime to = time.now();
    return summary(sellerId, to.minusDays(30), to);
  }

  /** 统计指定时间范围内本人的商品、预约、完成和取消数量。 */
  public SellerStatistics summary(long sellerId, LocalDateTime from, LocalDateTime to) {
    synchronized (data) {
      final User seller = guard.requireRole(sellerId, Role.SELLER);
      if (from == null || to == null) {
        throw new ValidationException("请选择完整的开始和结束时间");
      }
      if (from.isAfter(to)) {
        throw new ValidationException("开始时间不能晚于结束时间");
      }
      if (to.isAfter(from.plusDays(MAX_RANGE_DAYS))) {
        throw new ValidationException("统计区间不能超过 366 天");
      }
      Map<ProductStatus, Integer> statusCounts = new EnumMap<>(ProductStatus.class);
      for (ProductStatus status : ProductStatus.values()) {
        statusCounts.put(status, 0);
      }
      for (Product product : data.getProducts()) {
        if (product.getSellerId() == seller.getUserId()) {
          statusCounts.merge(product.getStatus(), 1, Integer::sum);
        }
      }
      Set<Long> sellerProductIds =
          data.getProducts().stream()
              .filter(product -> product.getSellerId() == sellerId)
              .map(Product::getProductId)
              .collect(Collectors.toSet());
      int reservationCount = 0;
      int completedCount = 0;
      int cancelledCount = 0;
      for (Reservation reservation : data.getReservations()) {
        if (!sellerProductIds.contains(reservation.getProductId())) {
          continue;
        }
        if (inRange(reservation.getCreatedAt(), from, to)) {
          reservationCount++;
        }
        if (reservation.getStatus() == ReservationStatus.COMPLETED
            && inRange(reservation.getCompletedAt(), from, to)) {
          completedCount++;
        }
        if (reservation.getStatus() == ReservationStatus.CANCELLED
            && inRange(reservation.getCancelledAt(), from, to)) {
          cancelledCount++;
        }
      }
      return new SellerStatistics(
          from, to, statusCounts, reservationCount, completedCount, cancelledCount);
    }
  }

  private static boolean inRange(LocalDateTime value, LocalDateTime from, LocalDateTime to) {
    return value != null && !value.isBefore(from) && !value.isAfter(to);
  }
}
