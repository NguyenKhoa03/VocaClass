package vn.vocaclass.server.model;

public record UserPrincipal(long userId, String username, String displayName, String accountType) {
    public boolean isAdmin() { return "ADMIN".equals(accountType); }
}
