package com.campus.market.service;

import com.campus.market.domain.AccountStatus;
import com.campus.market.domain.Admin;
import com.campus.market.domain.Buyer;
import com.campus.market.domain.Role;
import com.campus.market.domain.Seller;
import com.campus.market.domain.User;
import com.campus.market.exception.AuthException;
import com.campus.market.exception.ConflictException;
import com.campus.market.exception.ValidationException;
import com.campus.market.infrastructure.MarketData;
import com.campus.market.infrastructure.PasswordHasher;
import com.campus.market.infrastructure.TimeProvider;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/** 认证与账号服务。负责注册、登录、连续失败锁定和会话创建。 */
public final class AuthService {

  private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
  private static final Pattern EMAIL =
      Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
  private static final Pattern USERNAME = Pattern.compile("^[\\p{L}\\p{N}_]+$");
  private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
  private static final Pattern DIGIT = Pattern.compile("\\d");
  private static final int MAX_FAILED_ATTEMPTS = 5;
  private static final Duration LOCK_DURATION = Duration.ofMinutes(30);
  private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

  private final MarketData data;
  private final TimeProvider time;
  private final PasswordHasher hasher;
  private final SessionManager sessions;
  private final AuditService audit;

  public AuthService(
      MarketData data,
      TimeProvider time,
      PasswordHasher hasher,
      SessionManager sessions,
      AuditService audit) {
    this.data = data;
    this.time = time;
    this.hasher = hasher;
    this.sessions = sessions;
    this.audit = audit;
  }

  /** 注册买家或卖家账号。管理员账号不能通过注册创建。 */
  public User register(String username, String phone, String email, String rawPassword, Role role) {
    if (role != Role.BUYER && role != Role.SELLER) {
      throw new ValidationException("只能注册买家或卖家账号，管理员账号由平台预置");
    }
    String cleanUsername = validateUsername(username);
    String cleanPhone = validatePhone(phone);
    String cleanEmail = validateEmail(email);
    validatePassword(rawPassword);
    synchronized (data) {
      if (data.findByUsername(cleanUsername).isPresent()) {
        throw new ConflictException("用户名已被使用，请更换后重试");
      }
      if (data.findByPhone(cleanPhone).isPresent()) {
        throw new ConflictException("手机号已被注册，请更换或直接登录");
      }
      if (data.findByEmail(cleanEmail).isPresent()) {
        throw new ConflictException("邮箱已被注册，请更换或直接登录");
      }
      User user = role == Role.SELLER ? new Seller() : new Buyer();
      user.setUserId(data.nextId("user"));
      user.setUsername(cleanUsername);
      user.setPhone(cleanPhone);
      user.setEmail(cleanEmail);
      user.setPasswordHash(hasher.hash(rawPassword));
      user.setStatus(AccountStatus.ACTIVE);
      user.setCreatedAt(time.now());
      data.getUsers().add(user);
      data.save();
      audit.record(
          user.getUserId(),
          user.getUsername(),
          user.getRole(),
          "USER",
          user.getUserId(),
          "REGISTER",
          "SUCCESS",
          "注册" + role.label() + "账号");
      return user;
    }
  }

  /** 仅用于首次启动初始化或测试夹具创建预置管理员。 */
  public User createPresetAdmin(String username, String phone, String email, String rawPassword) {
    String cleanUsername = validateUsername(username);
    String cleanPhone = validatePhone(phone);
    String cleanEmail = validateEmail(email);
    validatePassword(rawPassword);
    synchronized (data) {
      if (data.findByUsername(cleanUsername).isPresent()
          || data.findByPhone(cleanPhone).isPresent()
          || data.findByEmail(cleanEmail).isPresent()) {
        throw new ConflictException("管理员账号与已有账号冲突");
      }
      Admin admin = new Admin();
      admin.setUserId(data.nextId("user"));
      admin.setUsername(cleanUsername);
      admin.setPhone(cleanPhone);
      admin.setEmail(cleanEmail);
      admin.setPasswordHash(hasher.hash(rawPassword));
      admin.setStatus(AccountStatus.ACTIVE);
      admin.setCreatedAt(time.now());
      data.getUsers().add(admin);
      data.save();
      audit.record(
          admin.getUserId(),
          admin.getUsername(),
          Role.ADMIN,
          "USER",
          admin.getUserId(),
          "CREATE_ADMIN",
          "SUCCESS",
          "初始化平台管理员账号");
      return admin;
    }
  }

  /** 使用用户名或手机号登录。连续 5 次密码错误后锁定 30 分钟。 */
  public User login(String account, String rawPassword) {
    String cleanAccount = account == null ? "" : account.trim();
    if (cleanAccount.isEmpty() || rawPassword == null || rawPassword.isEmpty()) {
      throw new ValidationException("请输入用户名/手机号和密码");
    }
    synchronized (data) {
      User user = data.findByAccount(cleanAccount).orElse(null);
      if (user == null) {
        audit.record(0L, cleanAccount, null, "USER", 0L, "LOGIN", "FAILED", "账号不存在");
        throw new AuthException("账号或密码错误");
      }
      if (user.getStatus() != AccountStatus.ACTIVE) {
        audit.record(
            user.getUserId(),
            user.getUsername(),
            user.getRole(),
            "USER",
            user.getUserId(),
            "LOGIN",
            "FAILED",
            "账号已停用");
        throw new AuthException("账号已被停用，请联系管理员");
      }
      LocalDateTime now = time.now();
      if (user.getLockUntil() != null && user.getLockUntil().isAfter(now)) {
        audit.record(
            user.getUserId(),
            user.getUsername(),
            user.getRole(),
            "USER",
            user.getUserId(),
            "LOGIN",
            "FAILED",
            "账号处于锁定期");
        throw new AuthException("账号已锁定，请在 " + TIME_FORMAT.format(user.getLockUntil()) + " 后重试");
      }
      if (user.getLockUntil() != null) {
        user.setLockUntil(null);
        user.setFailedLoginAttempts(0);
      }
      if (!hasher.matches(rawPassword, user.getPasswordHash())) {
        user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
        String detail = "密码错误，第 " + user.getFailedLoginAttempts() + " 次失败";
        if (user.getFailedLoginAttempts() >= MAX_FAILED_ATTEMPTS) {
          user.setLockUntil(now.plus(LOCK_DURATION));
          detail = "连续 5 次密码错误，账号锁定 30 分钟";
        }
        data.save();
        audit.record(
            user.getUserId(),
            user.getUsername(),
            user.getRole(),
            "USER",
            user.getUserId(),
            "LOGIN",
            "FAILED",
            detail);
        if (user.getLockUntil() != null) {
          throw new AuthException("连续 5 次密码错误，账号已锁定 30 分钟");
        }
        throw new AuthException(
            "账号或密码错误，还可尝试 " + (MAX_FAILED_ATTEMPTS - user.getFailedLoginAttempts()) + " 次");
      }
      user.setFailedLoginAttempts(0);
      user.setLockUntil(null);
      user.setLastLoginAt(now);
      sessions.start(user);
      data.save();
      audit.record(
          user.getUserId(),
          user.getUsername(),
          user.getRole(),
          "USER",
          user.getUserId(),
          "LOGIN",
          "SUCCESS",
          "登录成功");
      return user;
    }
  }

  public void logout(long userId) {
    User user = data.findUser(userId).orElse(null);
    sessions.logout();
    if (user != null) {
      audit.record(
          user.getUserId(),
          user.getUsername(),
          user.getRole(),
          "USER",
          user.getUserId(),
          "LOGOUT",
          "SUCCESS",
          "退出登录");
    }
  }

  public SessionManager sessions() {
    return sessions;
  }

  private static String validateUsername(String username) {
    String value = username == null ? "" : username.trim();
    int length = value.codePointCount(0, value.length());
    if (length < 3 || length > 20) {
      throw new ValidationException("用户名长度应为 3 至 20 个字符");
    }
    if (!USERNAME.matcher(value).matches()) {
      throw new ValidationException("用户名只能包含中文、字母、数字和下划线");
    }
    return value;
  }

  private static String validatePhone(String phone) {
    String value = phone == null ? "" : phone.trim();
    if (!PHONE.matcher(value).matches()) {
      throw new ValidationException("手机号应为 11 位数字并以 1 开头，请检查后重试");
    }
    return value;
  }

  private static String validateEmail(String email) {
    String value = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    if (value.length() > 80 || !EMAIL.matcher(value).matches()) {
      throw new ValidationException("邮箱格式不正确，请填写有效的邮箱地址");
    }
    return value;
  }

  private static void validatePassword(String rawPassword) {
    if (rawPassword == null || rawPassword.length() < 8 || rawPassword.length() > 64) {
      throw new ValidationException("密码长度应为 8 至 64 位");
    }
    if (!LETTER.matcher(rawPassword).find() || !DIGIT.matcher(rawPassword).find()) {
      throw new ValidationException("密码必须同时包含字母和数字");
    }
  }
}
