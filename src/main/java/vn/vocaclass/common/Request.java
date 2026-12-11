package vn.vocaclass.common;

import com.google.gson.JsonObject;

public record Request(String type, String requestId, String action, JsonObject data, long timestamp) {
    public Request {
        type = type == null ? "REQUEST" : type;
        data = data == null ? new JsonObject() : data;
    }
}
