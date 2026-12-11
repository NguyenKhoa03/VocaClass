package vn.vocaclass.server.model;

import java.time.Instant;

public record ConnectionSnapshot(String connectionId, String remoteIp, int remotePort,
                                 String username, String displayName, Instant connectedAt,
                                 Instant loginAt, String state) {
}
