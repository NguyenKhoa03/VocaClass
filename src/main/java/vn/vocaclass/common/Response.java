package vn.vocaclass.common;

import com.google.gson.JsonElement;

public record Response(String type, String requestId, boolean success, String message,
                       JsonElement data, long timestamp) {
}
