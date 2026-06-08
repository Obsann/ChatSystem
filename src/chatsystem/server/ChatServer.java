package chatsystem.server;

import chatsystem.protocol.Message;
import chatsystem.protocol.MessageType;
import chatsystem.protocol.Protocol;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * TCP relay chat server.
 *
 * This server is a <b>pure router</b>:
 * <ul>
 *   <li>It maintains a registry of connected clients (username → handler).</li>
 *   <li>It routes messages by reading <em>only the envelope headers</em>
 *       ({@code TO}, {@code FROM}, message type).</li>
 *   <li>It <b>never</b> reads, logs, or stores the {@code BODY} of any message.</li>
 * </ul>
 *
 * Each accepted client socket is handed off to a {@link ClientHandler} that
 * runs in its own thread from a cached thread pool.
 */
public class ChatServer {

    private final int port;
    private ServerSocket serverSocket;
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final ExecutorService threadPool = Executors.newCachedThreadPool();
    private volatile boolean running;

    public ChatServer(int port) {
        this.port = port;
    }

    /* ── lifecycle ── */

    /**
     * Opens the server socket and enters the accept loop.
     * This method blocks until the server is shut down.
     */
    public void start() {
        try {
            serverSocket = new ServerSocket(port);
            running = true;
            printServer("Chat relay server started on port " + port);
            printServer("Waiting for clients...");

            while (running) {
                Socket clientSocket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(clientSocket, this);
                threadPool.execute(handler);
            }
        } catch (IOException e) {
            printServer("Server error: " + e.getMessage());
        } finally {
            shutdown();
        }
    }

    /** Shuts down the server and disconnects all clients. */
    public void shutdown() {
        running = false;
        for (ClientHandler handler : clients.values()) {
            handler.shutdown();
        }
        clients.clear();
        threadPool.shutdownNow();
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) { }
        printServer("Server shut down.");
    }

    /* ── client registry ── */

    /**
     * Registers a client. Returns {@code true} on success, {@code false} if
     * the username is already taken or invalid.
     */
    public boolean registerClient(String username, ClientHandler handler) {
        if (!Protocol.isValidUsername(username)) return false;
        String key = username.toLowerCase();
        if (clients.putIfAbsent(key, handler) != null) {
            return false;   // username already taken
        }
        printServer("[+] " + username + " connected  (" + clients.size() + " online)");
        return true;
    }

    /** Removes a client from the registry. */
    public void removeClient(String username) {
        if (username == null) return;
        String key = username.toLowerCase();
        if (clients.remove(key) != null) {
            printServer("[-] " + username + " disconnected  (" + clients.size() + " online)");
            broadcastSystemMessage(username + " has left the chat.");
        }
    }

    /* ── message routing ── */

    /**
     * Routes a private message to the target client.
     * The server reads <b>only</b> the {@code TO} header — the body is
     * forwarded as an opaque blob.
     */
    public void routeMessage(Message msg, ClientHandler sender) {
        String to = msg.getHeader(Protocol.HEADER_TO);
        if (to == null) {
            sender.sendMessage(new Message(MessageType.MSG_FAIL)
                    .setHeader(Protocol.HEADER_REASON, "Missing TO header."));
            return;
        }

        ClientHandler target = clients.get(to.toLowerCase());
        if (target == null) {
            sender.sendMessage(new Message(MessageType.MSG_FAIL)
                    .setHeader(Protocol.HEADER_REASON, "User '" + to + "' is not online."));
            return;
        }

        // Overwrite FROM with the authenticated username (anti-spoof)
        msg.setHeader(Protocol.HEADER_FROM, sender.getUsername());
        target.sendMessage(msg);
    }

    /**
     * Broadcasts a message to <b>all</b> connected clients except the sender.
     * Again, only the envelope is touched — body is opaque.
     */
    public void broadcastMessage(Message msg, ClientHandler sender) {
        msg.setHeader(Protocol.HEADER_FROM, sender.getUsername());
        for (ClientHandler handler : clients.values()) {
            if (handler != sender) {
                handler.sendMessage(msg);
            }
        }
    }

    /** Returns a list of currently online usernames. */
    public List<String> getOnlineUsers() {
        return new ArrayList<>(clients.keySet());
    }

    /** Sends a SYS notification (join/leave) to every connected client. */
    public void broadcastSystemMessage(String text) {
        Message sys = new Message(MessageType.SYS)
                .setHeader(Protocol.HEADER_BODY, text);
        for (ClientHandler handler : clients.values()) {
            handler.sendMessage(sys);
        }
    }

    /* ── internal logging (server-side only, never message content) ── */

    private void printServer(String text) {
        System.out.println("[SERVER] " + text);
    }
}
