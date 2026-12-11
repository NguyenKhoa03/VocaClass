package vn.vocaclass.server;

import vn.vocaclass.common.Protocol;
import vn.vocaclass.server.model.ConnectionSnapshot;
import vn.vocaclass.server.model.UserPrincipal;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class ConnectionRegistry {
    private final Map<String, ClientPeer> peers = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<ConnectionSnapshot> recentlyDisconnected = new ConcurrentLinkedDeque<>();
    private volatile Consumer<List<ConnectionSnapshot>> listener = ignored -> { };

    public void setListener(Consumer<List<ConnectionSnapshot>> listener) {
        this.listener = listener == null ? ignored -> { } : listener;
        notifyListener();
    }

    public void add(ClientPeer peer) { peers.put(peer.connectionId(), peer); notifyListener(); }

    public ClientPeer find(String connectionId) { return connectionId == null ? null : peers.get(connectionId); }

    public void authenticated(ClientPeer peer, UserPrincipal principal, String historyId) {
        peer.markAuthenticated(principal, historyId);
        notifyListener();
        broadcastAll("PRESENCE_CHANGED", Map.of("userId", principal.userId(), "online", true));
    }

    public void loggedOut(ClientPeer peer) {
        UserPrincipal principal = peer.principal();
        peer.markLoggedOut();
        notifyListener();
        if (principal != null && !isUserAuthenticated(principal.userId()))
            broadcastAll("PRESENCE_CHANGED", Map.of("userId", principal.userId(), "online", false));
    }

    public void remove(ClientPeer peer) {
        peers.remove(peer.connectionId());
        peer.markDisconnected();
        UserPrincipal previous = peer.lastPrincipal();
        recentlyDisconnected.addFirst(new ConnectionSnapshot(peer.connectionId(), peer.remoteIp(), peer.remotePort(),
                previous == null ? null : previous.username(), previous == null ? null : previous.displayName(),
                peer.connectedAt(), peer.lastLoginAt(), peer.state()));
        while (recentlyDisconnected.size() > 100) recentlyDisconnected.pollLast();
        notifyListener();
        UserPrincipal principal = peer.principal();
        if (principal != null && !isUserAuthenticated(principal.userId()))
            broadcastAll("PRESENCE_CHANGED", Map.of("userId", principal.userId(), "online", false));
    }

    public void broadcastAll(String action, Object data) {
        peers.values().forEach(peer -> safeSend(peer, action, data));
    }

    public void broadcastRoom(long roomId, String action, Object data) {
        peers.values().stream().filter(peer -> peer.joinedRooms().contains(roomId)).forEach(peer -> safeSend(peer, action, data));
    }

    public List<ConnectionSnapshot> snapshot() {
        List<ConnectionSnapshot> result = new ArrayList<>(peers.values().stream()
                .map(peer -> new ConnectionSnapshot(peer.connectionId(), peer.remoteIp(), peer.remotePort(),
                        peer.principal() != null ? peer.principal().username() : peer.lastPrincipal() == null ? null : peer.lastPrincipal().username(),
                        peer.principal() != null ? peer.principal().displayName() : peer.lastPrincipal() == null ? null : peer.lastPrincipal().displayName(),
                        peer.connectedAt(), peer.lastLoginAt(), peer.state())).toList());
        result.addAll(recentlyDisconnected);
        result.sort(Comparator.comparing(ConnectionSnapshot::connectedAt).reversed());
        return result;
    }

    public long connectedCount() { return peers.size(); }
    public long authenticatedCount() { return peers.values().stream().filter(peer -> peer.principal() != null).count(); }
    public boolean isUserAuthenticated(long userId) {
        return peers.values().stream().anyMatch(peer -> peer.principal() != null && peer.principal().userId() == userId);
    }
    public List<ClientPeer> peersInRoom(long roomId) { return peers.values().stream().filter(peer -> peer.joinedRooms().contains(roomId)).toList(); }

    public void closeAll() {
        peers.values().forEach(peer -> {
            try { peer.close(); } catch (IOException ignored) { }
        });
    }

    private void notifyListener() {
        try { listener.accept(snapshot()); }
        catch (RuntimeException exception) { System.err.println("Connection UI listener failed: " + exception.getClass().getSimpleName()); }
    }

    private static void safeSend(ClientPeer peer, String action, Object data) {
        try { peer.send(Protocol.event(action, data)); }
        catch (IOException ignored) { }
    }
}
