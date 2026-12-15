package vn.vocaclass.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;

public final class Protocol {
    public static final int MAX_FRAME_CHARS = 1_048_576;
    public static final int LAN_DISCOVERY_PORT = 8887;
    public static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private Protocol() { }

    /** Reads one newline-delimited frame while bounding memory use before JSON parsing. */
    public static String readFrame(BufferedReader reader) throws IOException {
        StringBuilder frame = new StringBuilder();
        int character;
        while ((character = reader.read()) != -1) {
            if (character == '\n') {
                int length = frame.length();
                if (length > 0 && frame.charAt(length - 1) == '\r') frame.setLength(length - 1);
                if (frame.length() > MAX_FRAME_CHARS) throw new IOException("Inbound frame exceeds the configured limit.");
                return frame.toString();
            }
            frame.append((char) character);
            if (frame.length() > MAX_FRAME_CHARS + 1) throw new IOException("Inbound frame exceeds the configured limit.");
        }
        if (frame.length() == 0) return null;
        if (frame.charAt(frame.length() - 1) == '\r') frame.setLength(frame.length() - 1);
        if (frame.length() > MAX_FRAME_CHARS) throw new IOException("Inbound frame exceeds the configured limit.");
        return frame.toString();
    }

    public static Request parseRequest(String line) {
        if (line == null || line.length() > MAX_FRAME_CHARS) throw new JsonParseException("Invalid frame length.");
        JsonObject object = JsonParser.parseString(line).getAsJsonObject();
        String type = string(object, "type");
        String id = string(object, "requestId");
        String action = string(object, "action");
        JsonObject data = object.has("data") && object.get("data").isJsonObject()
                ? object.getAsJsonObject("data") : new JsonObject();
        long timestamp = object.has("timestamp") && object.get("timestamp").isJsonPrimitive()
                ? object.get("timestamp").getAsLong() : 0L;
        if (!"REQUEST".equals(type) || id == null || id.isBlank() || action == null || action.isBlank()) {
            throw new JsonParseException("Request type, requestId and action are required.");
        }
        return new Request(type, id, action, data, timestamp);
    }

    public static Response success(String requestId, String message, Object data) {
        return new Response("RESPONSE", requestId, true, message, tree(data), System.currentTimeMillis());
    }

    public static Response failure(String requestId, String message) {
        return new Response("RESPONSE", requestId, false, message, null, System.currentTimeMillis());
    }

    public static Response event(String action, Object data) {
        JsonObject event = new JsonObject();
        event.addProperty("action", action);
        return new Response("EVENT", null, true, null, merge(event, tree(data)), System.currentTimeMillis());
    }

    private static JsonElement tree(Object data) { return data == null ? null : GSON.toJsonTree(data); }

    private static JsonElement merge(JsonObject envelope, JsonElement data) {
        if (data != null && data.isJsonObject()) data.getAsJsonObject().entrySet().forEach(entry -> envelope.add(entry.getKey(), entry.getValue()));
        else if (data != null) envelope.add("data", data);
        return envelope;
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : null;
    }
}
