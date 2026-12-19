package vn.vocaclass.server;

import vn.vocaclass.common.Protocol;
import vn.vocaclass.server.model.ConnectionSnapshot;
import vn.vocaclass.server.model.UserPrincipal;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class ConnectionRegistry {
    public enum LoginReservation { RESERVED, ALREADY_AUTHENTICATED, ACCOUNT_ACTIVE, LOGIN_IN_PROGRESS, CONNECTION_UNAVAILABLE, CONNECTION_IN_USE }

    private final Map<String, ClientPeer> peers = new ConcurrentHashMap<>();
    private final Object authenticationLock = new Object();
    private final Map<Long, ClientPeer> authenticatedUsers = new HashMap<>();
    private final Map<Long, ClientPeer> pendingUsers = new HashMap<>();
    private final Map<String, Long> pendingLoginsByConnection = new HashMap<>();
    private final ConcurrentLinkedDeque<ConnectionSnapshot> recentlyDisconnected = new ConcurrentLinkedDeque<>();
    private volatile Consumer<List<ConnectionSnapshot>> listener = ignored -> { };
    private volatile Runnable supervisionListener = () -> { };

    public void setListener(Consumer<List<ConnectionSnapshot>> listener) {
        this.listener = listener == null ? ignored -> { } : listener;
        notifyListener();
    }

    public void setSupervisionListener(Runnable listener) {
        supervisionListener = listener == null ? () -> { } : listener;
    }

    public void notifySupervisionChanged() {
        try { supervisionListener.run(); }
        catch (RuntimeException exception) { System.err.println("Exam supervision UI listener failed."); }
    }

    public void add(ClientPeer peer) { peers.put(peer.connectionId(), peer); notifyListener(); }

    public ClientPeer find(String connectionId) { return connectionId == null ? null : peers.get(connectionId); }

    public LoginReservation reserveLogin(ClientPeer peer, long userId) {
        synchronized (authenticationLock) {
            if (peers.get(peer.connectionId()) != peer || !peer.isOpen()) return LoginReservation.CONNECTION_UNAVAILABLE;
            UserPrincipal current = peer.principal();
            if (current != null) return current.userId() == userId
                    ? LoginReservation.ALREADY_AUTHENTICATED : LoginReservation.CONNECTION_IN_USE;

            Long pendingForConnection = pendingLoginsByConnection.get(peer.connectionId());
            if (pendingForConnection != null) return pendingForConnection == userId
                    ? LoginReservation.LOGIN_IN_PROGRESS : LoginReservation.CONNECTION_IN_USE;

            ClientPeer active = authenticatedUsers.get(userId);
            if (active != null) {
                if (isLiveAuthenticatedPeer(active, userId)) return LoginReservation.ACCOUNT_ACTIVE;
                authenticatedUsers.remove(userId, active);
            }

            ClientPeer pending = pendingUsers.get(userId);
            if (pending != null) {
                if (pending == peer) return LoginReservation.LOGIN_IN_PROGRESS;
                if (isPendingPeer(pending, userId)) return LoginReservation.ACCOUNT_ACTIVE;
                clearPendingLogin(pending, userId);
            }

            pendingUsers.put(userId, peer);
            pendingLoginsByConnection.put(peer.connectionId(), userId);
            return LoginReservation.RESERVED;
        }
    }

    public boolean completeLogin(ClientPeer peer, UserPrincipal principal, String historyId) {
        synchronized (authenticationLock) {
            long userId = principal.userId();
            if (pendingUsers.get(userId) != peer
                    || !Long.valueOf(userId).equals(pendingLoginsByConnection.get(peer.connectionId()))) return false;
            clearPendingLogin(peer, userId);
            if (peers.get(peer.connectionId()) != peer || !peer.isOpen() || peer.principal() != null) return false;

            ClientPeer active = authenticatedUsers.get(userId);
            if (active != null && isLiveAuthenticatedPeer(active, userId)) return false;
            if (active != null) authenticatedUsers.remove(userId, active);
            authenticatedUsers.put(userId, peer);
            peer.markAuthenticated(principal, historyId);
        }
        notifyListener();
        broadcastAll("PRESENCE_CHANGED", Map.of("userId", principal.userId(), "online", true));
        return true;
    }

    public void cancelLogin(ClientPeer peer, long userId) {
        synchronized (authenticationLock) { clearPendingLogin(peer, userId); }
    }

    public void loggedOut(ClientPeer peer) {
        UserPrincipal principal;
        synchronized (authenticationLock) {
            principal = peer.principal();
            if (principal != null) authenticatedUsers.remove(principal.userId(), peer);
            Long pendingUser = pendingLoginsByConnection.get(peer.connectionId());
            if (pendingUser != null) clearPendingLogin(peer, pendingUser);
            peer.markLoggedOut();
        }
        notifyListener();
        if (principal != null && !isUserAuthenticated(principal.userId()))
            broadcastAll("PRESENCE_CHANGED", Map.of("userId", principal.userId(), "online", false));
    }

    public void remove(ClientPeer peer) {
        UserPrincipal principal;
        synchronized (authenticationLock) {
            peers.remove(peer.connectionId(), peer);
            principal = peer.principal();
            if (principal != null) authenticatedUsers.remove(principal.userId(), peer);
            Long pendingUser = pendingLoginsByConnection.get(peer.connectionId());
            if (pendingUser != null) clearPendingLogin(peer, pendingUser);
            peer.markDisconnected();
        }
        UserPrincipal previous = peer.lastPrincipal();
        recentlyDisconnected.addFirst(new ConnectionSnapshot(peer.connectionId(), peer.remoteIp(), peer.remotePort(),
                previous == null ? null : previous.username(), previous == null ? null : previous.displayName(),
                peer.connectedAt(), peer.lastLoginAt(), peer.state()));
        while (recentlyDisconnected.size() > 100) recentlyDisconnected.pollLast();
        notifyListener();
        if (principal != null && !isUserAuthenticated(principal.userId()))
            broadcastAll("PRESENCE_CHANGED", Map.of("userId", principal.userId(), "online", false));
    }

    public void broadcastAll(String action, Object data) {
        peers.values().forEach(peer -> safeSend(peer, action, data));
    }

    public void broadcastRoom(long roomId, String action, Object data) {
        peers.values().stream().filter(peer -> peer.joinedRooms().contains(roomId)).forEach(peer -> safeSend(peer, action, data));
    }

    public boolean sendToUser(long userId, String action, Object data) {
        ClientPeer peer;
        synchronized (authenticationLock) { peer = authenticatedUsers.get(userId); }
        if (peer == null || !peer.isOpen()) return false;
        safeSend(peer, action, data);
        return true;
    }

    public ClientPeer authenticatedPeer(long userId) {
        synchronized (authenticationLock) {
            ClientPeer peer = authenticatedUsers.get(userId);
            return peer != null && isLiveAuthenticatedPeer(peer, userId) ? peer : null;
        }
    }

    public boolean disconnectUser(long userId) {
        ClientPeer peer = authenticatedPeer(userId);
        if (peer == null) return false;
        try { peer.close(); return true; }
        catch (IOException ignored) { return false; }
    }

    public int disconnectIp(String ipAddress) {
        int closed = 0;
        for (ClientPeer peer : peers.values()) {
            if (!peer.remoteIp().equals(ipAddress)) continue;
            try { peer.close(); closed++; }
            catch (IOException ignored) { }
        }
        return closed;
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
    public long authenticatedCount() { synchronized (authenticationLock) { return authenticatedUsers.size(); } }
    public boolean isUserAuthenticated(long userId) {
        synchronized (authenticationLock) {
            ClientPeer peer = authenticatedUsers.get(userId);
            return peer != null && isLiveAuthenticatedPeer(peer, userId);
        }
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
        notifySupervisionChanged();
    }

    private boolean isLiveAuthenticatedPeer(ClientPeer peer, long userId) {
        UserPrincipal principal = peer.principal();
        return peers.get(peer.connectionId()) == peer && peer.isOpen()
                && principal != null && principal.userId() == userId;
    }

    private boolean isPendingPeer(ClientPeer peer, long userId) {
        return pendingUsers.get(userId) == peer && peers.get(peer.connectionId()) == peer
                && peer.isOpen() && peer.principal() == null;
    }

    private void clearPendingLogin(ClientPeer peer, long userId) {
        pendingUsers.remove(userId, peer);
        pendingLoginsByConnection.remove(peer.connectionId(), userId);
    }

    private static void safeSend(ClientPeer peer, String action, Object data) {
        try { peer.send(Protocol.event(action, data)); }
        catch (IOException ignored) { }
    }
}
