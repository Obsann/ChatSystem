package chatsystem.protocol;

/**
 * Shared protocol constants and validation helpers.
 * Both the server and every client depend on this class to agree on
 * header names, delimiters, and rules.
 */
public final class Protocol {

    private Protocol() { /* utility class */ }

    /* ── networking ── */
    public static final int    DEFAULT_PORT = 5000;
    public static final String DEFAULT_HOST = "localhost";

    /* ── wire-format markers ── */
    public static final String END_MARKER = "END";

    /* ── header keys ── */
    public static final String HEADER_USER   = "USER";
    public static final String HEADER_FROM   = "FROM";
    public static final String HEADER_TO     = "TO";
    public static final String HEADER_BODY   = "BODY";
    public static final String HEADER_LENGTH = "LENGTH";
    public static final String HEADER_REASON = "REASON";
    public static final String HEADER_USERS  = "USERS";

    /* ── username rules ── */
    private static final int MIN_USERNAME_LEN = 3;
    private static final int MAX_USERNAME_LEN = 20;

    /**
     * A valid username is 3-20 characters, alphanumeric + underscores only.
     */
    public static boolean isValidUsername(String name) {
        if (name == null) return false;
        name = name.trim();
        if (name.length() < MIN_USERNAME_LEN || name.length() > MAX_USERNAME_LEN) {
            return false;
        }
        return name.matches("[a-zA-Z0-9_]+");
    }
}
