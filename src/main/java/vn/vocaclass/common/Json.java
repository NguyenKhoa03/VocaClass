package vn.vocaclass.common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public final class Json {
    private Json() { }

    public static String string(JsonObject object, String key) throws AppException {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) throw new AppException("Thiếu trường " + key + ".");
        String value = object.get(key).getAsString().trim();
        if (value.isEmpty()) throw new AppException("Trường " + key + " không được để trống.");
        return value;
    }

    public static String optionalString(JsonObject object, String key) {
        return object != null && object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString().trim() : null;
    }

    public static long positiveLong(JsonObject object, String key) throws AppException {
        try {
            long value = object.get(key).getAsLong();
            if (value < 1) throw new NumberFormatException();
            return value;
        } catch (RuntimeException exception) {
            throw new AppException("Trường " + key + " không hợp lệ.");
        }
    }

    public static int boundedInt(JsonObject object, String key, int minimum, int maximum, int fallback) throws AppException {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return fallback;
        try {
            int value = object.get(key).getAsInt();
            if (value < minimum || value > maximum) throw new NumberFormatException();
            return value;
        } catch (RuntimeException exception) {
            throw new AppException("Giá trị " + key + " phải từ " + minimum + " đến " + maximum + ".");
        }
    }

    public static JsonObject object(JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }
}
