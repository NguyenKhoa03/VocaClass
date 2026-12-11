package vn.vocaclass.server;

import org.mindrot.jbcrypt.BCrypt;

public final class PasswordHasher {
    private PasswordHasher() { }

    public static String hash(String password) {
        return BCrypt.hashpw(password, BCrypt.gensalt(12));
    }

    public static boolean verify(String password, String hash) {
        if (password == null || hash == null || hash.isBlank()) return false;
        try { return BCrypt.checkpw(password, hash); }
        catch (IllegalArgumentException exception) { return false; }
    }
}
