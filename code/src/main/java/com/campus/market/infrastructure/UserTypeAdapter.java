package com.campus.market.infrastructure;

import com.campus.market.domain.Admin;
import com.campus.market.domain.Buyer;
import com.campus.market.domain.Seller;
import com.campus.market.domain.User;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import java.lang.reflect.Type;

/** User 继承体系的 Gson 适配器。写入时记录具体子类，读取时恢复为 Buyer、Seller 或 Admin， 避免多态字段在持久化后退化为普通用户。 */
public final class UserTypeAdapter implements JsonSerializer<User>, JsonDeserializer<User> {

  private static final String TYPE_FIELD = "userType";

  @Override
  public JsonElement serialize(User source, Type type, JsonSerializationContext context) {
    JsonElement element = context.serialize(source, source.getClass());
    JsonObject object = element.getAsJsonObject();
    object.addProperty(TYPE_FIELD, source.getClass().getSimpleName());
    return object;
  }

  @Override
  public User deserialize(JsonElement json, Type type, JsonDeserializationContext context)
      throws JsonParseException {
    JsonObject object = json.getAsJsonObject();
    String kind = object.has(TYPE_FIELD) ? object.get(TYPE_FIELD).getAsString() : "Buyer";
    Class<? extends User> concrete =
        switch (kind) {
          case "Seller" -> Seller.class;
          case "Admin" -> Admin.class;
          default -> Buyer.class;
        };
    return context.deserialize(object, concrete);
  }
}
