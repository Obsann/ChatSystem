package chatsystem.server;

import chatsystem.protocol.Message;
import chatsystem.protocol.MessageType;
import chatsystem.protocol.Protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.List;

/**
 * Handles a single client connection on its own thread.
 *
 * <p>Responsibilities:
 * <ol>
 *   <li>Authenticate the client (CONNECT handshake).</li>
 *   <li>Read incoming messages in a loop and dispatch by type.</li>
 *   <li>Forward private ({@code MSG}) and broadcast messages via the server.</li>
 *   <li>Handle disconnection and cleanup.</li>
 * </ol>
 *
 * <p>This handler <b>never inspects</b> the {@code BODY} field of any message.
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final ChatServer server;
    private BufferedReader in;
    private PrintWriter out;
    private String username;
    private volatile boolean running;

    public ClientHandler(Socket socket, ChatServer server) {
        this.socket = socket;
        this.server = server;
    }

    /* ── main loop ── */

    @Override
    public void run() {
        try {
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);

            // ── Step 1: authenticate ──
            if (!performHandshake()) {
                closeQuietly();
                return;
            }

            running = true;

            // ── Step 2: message loop ──
            while (running) {
                Message msg = Message.parse(in);
                if (msg == null) break;   // stream closed

                switch (msg.getType()) {
                    case MSG:
                        handleDirectMessage(msg);
                        break;
                    case BROADCAST:
                        handleBroadcast(msg);
                        break;
                    case LIST:
                        handleList();
                        break;
                    case DISCONNECT:
                        handleDisconnect();
                        return;
                    default:
                        // ignore unknown or misplaced types
                        break;
                }
            }
        } catch (IOException e) {
            // client disconnected abruptly
        } finally {
            server.removeClient(username);
            closeQuietly();
        }
    }

    /* ── handshake ── */

    /**
     * Reads the first message, which must be CONNECT.
     * Returns true if the client was successfully registered.
     */
    private boolean performHandshake() throws IOException {
        Message msg = Message.parse(in);
        if (msg == null || msg.getType() != MessageType.CONNECT) {
            send(new Message(MessageType.CONNECT_FAIL)
                    .setHeader(Protocol.HEADER_REASON, "Expected CONNECT message."));
            return false;
        }

        String requestedName = msg.getHeader(Protocol.HEADER_USER);

        if (!Protocol.isValidUsername(requestedName)) {
            send(new Message(MessageType.CONNECT_FAIL)
                    .setHeader(Protocol.HEADER_REASON,
                            "Invalid username. Use 3-20 alphanumeric characters."));
            return false;
        }

        if (!server.registerClient(requestedName, this)) {
            send(new Message(MessageType.CONNECT_FAIL)
                    .setHeader(Protocol.HEADER_REASON,
                            "Username '" + requestedName + "' is already taken."));
            return false;
        }

        this.username = requestedName;
        send(new Message(MessageType.CONNECT_OK));
        
        // Broadcast the join message AFTER sending CONNECT_OK so it doesn't
        // interfere with the client's handshake validation.
        server.broadcastSystemMessage(username + " has joined the chat.");
        return true;
    }

    /* ── message handlers ── */

    /**
     * Handles a private direct message (client → server → target client).
     * The server only reads the TO header for routing — body is opaque.
     */
    private void handleDirectMessage(Message msg) {
        // anti-spoof: force FROM to match this session
        msg.setHeader(Protocol.HEADER_FROM, username);
        server.routeMessage(msg, this);
    }

    /**
     * Handles a broadcast message (client → server → all other clients).
     */
    private void handleBroadcast(Message msg) {
        msg.setHeader(Protocol.HEADER_FROM, username);
        server.broadcastMessage(msg, this);
    }

    /** Responds with the list of online users. */
    private void handleList() {
        List<String> users = server.getOnlineUsers();
        send(new Message(MessageType.LIST_RESP)
                .setHeader(Protocol.HEADER_USERS, String.join(",", users)));
    }

    /** Handles a graceful DISCONNECT. */
    private void handleDisconnect() {
        running = false;
    }

    /* ── outbound ── */

    /**
     * Sends a message to this client's socket.
     * Thread-safe: synchronized on the output stream.
     */
    public synchronized void sendMessage(Message msg) {
        send(msg);
    }

    private synchronized void send(Message msg) {
        if (out != null && !socket.isClosed()) {
            out.println(msg.serialize());
            out.flush();
        }
    }

    /* ── accessors ── */

    public String getUsername() {
        return username;
    }

    /** Forcefully closes this client connection. */
    public void shutdown() {
        running = false;
        closeQuietly();
    }

    private void closeQuietly() {
        try { if (in  != null) in.close();  } catch (IOException ignored) { }
        try { if (out != null) out.close(); } catch (Exception ignored) { }
        try { if (!socket.isClosed()) socket.close(); } catch (IOException ignored) { }
    }
}
