package com.campus.market.service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 定时任务：每分钟扫描一次超时未处理的待确认预约。 */
public final class SchedulerService implements AutoCloseable {

  private final ReservationService reservations;
  private final ScheduledExecutorService executor =
      Executors.newSingleThreadScheduledExecutor(
          runnable -> {
            Thread thread = new Thread(runnable, "reservation-expiry-scheduler");
            thread.setDaemon(true);
            return thread;
          });

  public SchedulerService(ReservationService reservations) {
    this.reservations = reservations;
  }

  public void start() {
    executor.scheduleWithFixedDelay(
        () -> {
          try {
            reservations.expireOverdue();
          } catch (RuntimeException ex) {
            // 定时任务不能因为单次异常而终止，下一轮继续扫描。
            System.err.println("预约失效扫描失败：" + ex.getMessage());
          }
        },
        10,
        60,
        TimeUnit.SECONDS);
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }
}
