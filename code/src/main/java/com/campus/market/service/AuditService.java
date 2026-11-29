package com.campus.market.service;

import com.campus.market.domain.OperationLog;
import com.campus.market.domain.Role;
import com.campus.market.domain.User;
import com.campus.market.domain.value.LogQuery;
import com.campus.market.domain.value.PageResult;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.TimeProvider;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** 操作日志服务。日志只追加；本类不提供修改和删除 API，管理员只能按条件查询。 */
public final class AuditService {

  private final MarketData data;
  private final TimeProvider time;
  private final AccessGuard guard;

  public AuditService(MarketData data, TimeProvider time, AccessGuard guard) {
    this.data = data;
    this.time = time;
    this.guard = guard;
  }

  /** 追加一条操作日志。detail 中不得写入密码等敏感信息。 */
  public void record(
      long operatorId,
      String operatorName,
      Role role,
      String objectType,
      long objectId,
      String action,
      String result,
      String detail) {
    synchronized (data) {
      OperationLog log = new OperationLog();
      log.setLogId(data.nextId("log"));
      log.setOperatorId(operatorId);
      log.setOperatorName(operatorName == null || operatorName.isBlank() ? "未知用户" : operatorName);
      log.setRole(role);
      log.setObjectType(objectType);
      log.setObjectId(objectId);
      log.setAction(action);
      log.setResult(result);
      log.setDetail(detail == null ? "" : detail);
      log.setCreatedAt(time.now());
      data.getLogs().add(log);
      data.save();
    }
  }

  /** 由系统定时任务写入日志。 */
  public void recordSystem(String objectType, long objectId, String action, String detail) {
    record(0L, "系统任务", null, objectType, objectId, action, "SUCCESS", detail);
  }

  /** 管理员按时间、操作人、对象和动作组合查询日志，结果按时间倒序分页。 */
  public PageResult<OperationLog> query(long adminId, LogQuery query) {
    synchronized (data) {
      User admin = guard.requireRole(adminId, Role.ADMIN);
      LocalDateTime from = query.from();
      LocalDateTime to = query.to();
      if (from != null && to != null && from.isAfter(to)) {
        throw new com.campus.market.exception.ValidationException("开始时间不能晚于结束时间");
      }
      String operator = normalize(query.operatorKeyword());
      String objectType = normalize(query.objectType());
      String action = normalize(query.actionKeyword());
      List<OperationLog> filtered =
          data.getLogs().stream()
              .filter(log -> from == null || !log.getCreatedAt().isBefore(from))
              .filter(log -> to == null || !log.getCreatedAt().isAfter(to))
              .filter(
                  log ->
                      operator.isEmpty()
                          || String.valueOf(log.getOperatorId()).contains(operator)
                          || normalize(log.getOperatorName()).contains(operator))
              .filter(
                  log ->
                      objectType.isEmpty()
                          || "all".equals(objectType)
                          || normalize(log.getObjectType()).equals(objectType))
              .filter(log -> action.isEmpty() || normalize(log.getAction()).contains(action))
              .sorted(
                  Comparator.comparing(OperationLog::getCreatedAt)
                      .thenComparingLong(OperationLog::getLogId)
                      .reversed())
              .toList();
      int total = filtered.size();
      int page = Math.max(1, query.page());
      int pageSize = query.pageSize();
      int fromIndex = Math.min((page - 1) * pageSize, total);
      int toIndex = Math.min(fromIndex + pageSize, total);
      return new PageResult<>(filtered.subList(fromIndex, toIndex), total, page, pageSize);
    }
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
  }
}
