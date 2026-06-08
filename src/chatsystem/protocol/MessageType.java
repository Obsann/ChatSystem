package chatsystem.protocol;

/**
 * Defines every message type in the chat protocol.
 * Each type maps directly to the first line of a wire-format message.
 */
public enum MessageType {

    /* ── client → server ── */
    CONNECT,        // register username
    DISCONNECT,     // graceful leave

    /* ── server → client ── */
    CONNECT_OK,     // registration accepted
    CONNECT_FAIL,   // registration rejected
    MSG_FAIL,       // delivery failure
    LIST_RESP,      // online-user list response
    SYS,            // system notification (join / leave)

    /* ── client → server → client ── */
    MSG,            // private direct message (client ↔ client)
    BROADCAST,      // message to all connected clients

    /* ── client → server ── */
    LIST;           // request online-user list

    /**
     * Safely converts a string to a MessageType.
     * @param text the raw type line from the wire
     * @return the matching MessageType, or null if unrecognised
     */
    public static MessageType fromString(String text) {
        if (text == null) return null;
        try {
            return valueOf(text.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
