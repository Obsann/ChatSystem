package chatsystem.protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents a single protocol message on the wire.
 *
 * Wire format example (private message):
 * <pre>
 *   MSG
 *   FROM:alice
 *   TO:bob
 *   LENGTH:11
 *   BODY:Hello, Bob!
 *   END
 * </pre>
 *
 * Use the builder-style setters to construct outgoing messages
 * and the static {@link #parse(BufferedReader)} to read incoming ones.
 */
public class Message {

    private final MessageType type;
    private final Map<String, String> headers = new LinkedHashMap<>();

    /* ── construction ── */

    public Message(MessageType type) {
        this.type = type;
    }

    /** Fluent header setter. */
    public Message setHeader(String key, String value) {
        headers.put(key, value);
        return this;
    }

    /* ── accessors ── */

    public MessageType getType() {
        return type;
    }

    public String getHeader(String key) {
        return headers.get(key);
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    /* ── serialisation (outgoing) ── */

    /**
     * Converts this message to the wire format string,
     * ready to be written to a socket's output stream.
     * Each call to {@code out.println(msg.serialize())} sends a complete message.
     */
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append(type.name()).append('\n');
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            sb.append(entry.getKey()).append(':').append(entry.getValue()).append('\n');
        }
        sb.append(Protocol.END_MARKER);
        return sb.toString();
    }

    /* ── parsing (incoming) ── */

    /**
     * Reads one complete message from the stream.
     *
     * @param in a BufferedReader wrapping the socket input stream
     * @return the parsed Message, or {@code null} if the stream has ended
     * @throws IOException on I/O failure
     */
    public static Message parse(BufferedReader in) throws IOException {
        // first line = message type
        String typeLine = in.readLine();
        if (typeLine == null) return null;            // stream closed
        typeLine = typeLine.trim();
        if (typeLine.isEmpty()) return null;

        MessageType type = MessageType.fromString(typeLine);
        if (type == null) {
            // skip unknown message – consume until END
            String skip;
            while ((skip = in.readLine()) != null) {
                if (skip.trim().equals(Protocol.END_MARKER)) break;
            }
            return null;
        }

        Message msg = new Message(type);

        // read header lines until END
        String line;
        while ((line = in.readLine()) != null) {
            line = line.trim();
            if (line.equals(Protocol.END_MARKER)) break;

            int colon = line.indexOf(':');
            if (colon > 0) {
                String key   = line.substring(0, colon).trim();
                String value = line.substring(colon + 1);  // keep leading space in BODY
                msg.setHeader(key, value);
            }
        }
        return msg;
    }

    /* ── convenience factories ── */

    /** Build a CONNECT request. */
    public static Message connect(String username) {
        return new Message(MessageType.CONNECT)
                .setHeader(Protocol.HEADER_USER, username);
    }

    /** Build a private direct MSG (client-to-client). */
    public static Message directMessage(String from, String to, String body) {
        return new Message(MessageType.MSG)
                .setHeader(Protocol.HEADER_FROM, from)
                .setHeader(Protocol.HEADER_TO, to)
                .setHeader(Protocol.HEADER_LENGTH, String.valueOf(body.length()))
                .setHeader(Protocol.HEADER_BODY, body);
    }

    /** Build a BROADCAST message. */
    public static Message broadcast(String from, String body) {
        return new Message(MessageType.BROADCAST)
                .setHeader(Protocol.HEADER_FROM, from)
                .setHeader(Protocol.HEADER_LENGTH, String.valueOf(body.length()))
                .setHeader(Protocol.HEADER_BODY, body);
    }

    /** Build a LIST request. */
    public static Message listRequest() {
        return new Message(MessageType.LIST);
    }

    /** Build a DISCONNECT notification. */
    public static Message disconnect() {
        return new Message(MessageType.DISCONNECT);
    }

    @Override
    public String toString() {
        return "Message{" + type + ", headers=" + headers + '}';
    }
}
