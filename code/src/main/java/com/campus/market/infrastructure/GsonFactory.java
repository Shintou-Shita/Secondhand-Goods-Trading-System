package com.campus.market.infrastructure;

import com.campus.market.domain.User;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.time.LocalDateTime;

/** 集中配置持久化使用的 Gson。 */
public final class GsonFactory {

  private GsonFactory() {}

  public static Gson create() {
    return new GsonBuilder()
        .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
        .registerTypeAdapter(User.class, new UserTypeAdapter())
        .setPrettyPrinting()
        .create();
  }
}
