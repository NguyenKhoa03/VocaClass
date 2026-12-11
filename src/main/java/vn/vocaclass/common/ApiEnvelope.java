package vn.vocaclass.common;

import com.google.gson.JsonElement;

/** JSON envelope used by the HTTPS API. */
public record ApiEnvelope(boolean success, String message, JsonElement data) { }
