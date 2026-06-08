package chatsystem.client;

import chatsystem.protocol.Message;
import chatsystem.protocol.MessageType;
import chatsystem.protocol.Protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;

/**
 * Console-based TCP chat client.
 *
 * <p>Connects to the relay server, authenticates with a username, then
 * lets the user send <b>private messages</b> to specific clients or
 * broadcast to everyone.
 *
 * <h3>Commands</h3>
 * <ul>
 *   <li>{@code @username message} — send a private (direct) message</li>
 *   <li>{@code @all message}      — broadcast to every connected client</li>
 *   <li>{@code /list}             — show online users</li>
 *   <li>{@code /help}             — show command help</li>
 *   <li>{@code /quit}             — disconnect</li>
 * </ul>
 */
public class ChatClient {

    /* ── ANSI colour codes for a richer console UX ── */
    private static final String RESET   = "\u001B[0m";
    private static final String GREEN   = "\u001B[32m";
    private static final String CYAN    = "\u001B[36m";
    private static final String YELLOW  = "\u001B[33m";
    private static final String RED     = "\u001B[31m";
    private static final String MAGENTA = "\u001B[35m";
    private static final String BOLD    = "\u001B[1m";

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private final String host;
    private final int port;
    private String username;
    private volatile boolean running;

    public ChatClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /* ══════════════════════════════════════════════════════════════
       CONNECTION & HANDSHAKE
       ══════════════════════════════════════════════════════════════ */

    /**
     * Connects the TCP socket and performs the CONNECT handshake.
     *
     * @return {@code true} if the server accepted the username
     */
    public boolean connect(String username) {
        try {
            socket = new Socket(host, port);
            in  = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);

            // send CONNECT
            send(Message.connect(username));

            // wait for response
            Message response = Message.parse(in);
            if (response == null) {
                printError("No response from server.");
                return false;
            }
            if (response.getType() == MessageType.CONNECT_OK) {
                this.username = username;
                this.running  = true;
                return true;
            } else {
                String reason = response.getHeader(Protocol.HEADER_REASON);
                printError("Connection refused: " + (reason != null ? reason : "unknown reason"));
                return false;
            }
        } catch (IOException e) {
            printError("Could not connect to " + host + ":" + port + " — " + e.getMessage());
            return false;
        }
    }

    /* ══════════════════════════════════════════════════════════════
       LISTENER THREAD  (incoming messages)
       ══════════════════════════════════════════════════════════════ */

    /**
     * Starts a daemon thread that reads incoming messages from the server
     * and prints them to the console.
     */
    public void startListening() {
        Thread listener = new Thread(() -> {
            try {
                while (running) {
                    Message msg = Message.parse(in);
                    if (msg == null) break;
                    handleIncoming(msg);
                }
            } catch (IOException e) {
                if (running) {
                    printError("Lost connection to server.");
                }
            } finally {
                running = false;
            }
        }, "ClientListener");
        listener.setDaemon(true);
        listener.start();
    }

    /** Dispatches an incoming message to the appropriate console output. */
    private void handleIncoming(Message msg) {
        switch (msg.getType()) {

            case MSG:
                // ── private message from another client ──
                String from = msg.getHeader(Protocol.HEADER_FROM);
                String body = msg.getHeader(Protocol.HEADER_BODY);
                System.out.println(CYAN + BOLD + "[PRIVATE ← " + from + "] " + RESET + CYAN + body + RESET);
                break;

            case BROADCAST:
                // ── broadcast from another client ──
                String bFrom = msg.getHeader(Protocol.HEADER_FROM);
                String bBody = msg.getHeader(Protocol.HEADER_BODY);
                System.out.println(GREEN + "[ALL ← " + bFrom + "] " + bBody + RESET);
                break;

            case MSG_FAIL:
                // ── delivery failure ──
                String reason = msg.getHeader(Protocol.HEADER_REASON);
                printError("Delivery failed: " + reason);
                break;

            case LIST_RESP:
                // ── online user list ──
                String users = msg.getHeader(Protocol.HEADER_USERS);
                System.out.println(MAGENTA + BOLD + "╔══════════════════════════════╗" + RESET);
                System.out.println(MAGENTA + BOLD + "║     Online Users             ║" + RESET);
                System.out.println(MAGENTA + BOLD + "╠══════════════════════════════╣" + RESET);
                if (users != null && !users.isEmpty()) {
                    for (String u : users.split(",")) {
                        String marker = u.trim().equalsIgnoreCase(username) ? " (you)" : "";
                        System.out.println(MAGENTA + "║  • " + u.trim() + marker
                                + "                          ".substring(0, Math.max(1, 24 - u.trim().length() - marker.length()))
                                + "║" + RESET);
                    }
                }
                System.out.println(MAGENTA + BOLD + "╚══════════════════════════════╝" + RESET);
                break;

            case SYS:
                // ── system notification (join / leave) ──
                String sysBody = msg.getHeader(Protocol.HEADER_BODY);
                System.out.println(YELLOW + "  ★ " + sysBody + RESET);
                break;

            default:
                break;
        }
    }

    /* ══════════════════════════════════════════════════════════════
       SENDING MESSAGES
       ══════════════════════════════════════════════════════════════ */

    /** Sends a private direct message to a specific user. */
    public void sendDirectMessage(String to, String body) {
        send(Message.directMessage(username, to, body));
        System.out.println(CYAN + "[PRIVATE → " + to + "] " + body + RESET);
    }

    /** Sends a broadcast message to all connected clients. */
    public void sendBroadcast(String body) {
        send(Message.broadcast(username, body));
        System.out.println(GREEN + "[ALL → broadcast] " + body + RESET);
    }

    /** Requests the online user list from the server. */
    public void requestUserList() {
        send(Message.listRequest());
    }

    /** Sends a DISCONNECT and shuts down. */
    public void disconnect() {
        running = false;
        send(Message.disconnect());
        closeQuietly();
        System.out.println(YELLOW + "Disconnected. Goodbye!" + RESET);
    }

    /* ── low-level send ── */

    private void send(Message msg) {
        if (out != null) {
            out.println(msg.serialize());
            out.flush();
        }
    }

    private void closeQuietly() {
        try { if (in     != null) in.close();      } catch (IOException ignored) { }
        try { if (out    != null) out.close();      } catch (Exception ignored) { }
        try { if (socket != null) socket.close();   } catch (IOException ignored) { }
    }

    /* ── console helpers ── */

    private static void printError(String text) {
        System.out.println(RED + "  ✗ " + text + RESET);
    }

    private static void printHelp() {
        System.out.println(BOLD + YELLOW);
        System.out.println("╔═══════════════════════════════════════════════╗");
        System.out.println("║              CHAT COMMANDS                    ║");
        System.out.println("╠═══════════════════════════════════════════════╣");
        System.out.println("║  @username message  — private chat            ║");
        System.out.println("║  @all message       — broadcast to everyone   ║");
        System.out.println("║  /list              — show online users       ║");
        System.out.println("║  /help              — show this help          ║");
        System.out.println("║  /quit              — disconnect              ║");
        System.out.println("╚═══════════════════════════════════════════════╝");
        System.out.println(RESET);
    }

    /* ══════════════════════════════════════════════════════════════
       MAIN — interactive console loop
       ══════════════════════════════════════════════════════════════ */

    /**
     * Standalone entry point for the client.
     * Can also be launched via {@link chatsystem.ChatSystem}.
     */
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        // ── gather connection info ──
        System.out.print(BOLD + "Server host [localhost]: " + RESET);
        String host = scanner.nextLine().trim();
        if (host.isEmpty()) host = Protocol.DEFAULT_HOST;

        System.out.print(BOLD + "Server port [" + Protocol.DEFAULT_PORT + "]: " + RESET);
        String portStr = scanner.nextLine().trim();
        int port = portStr.isEmpty() ? Protocol.DEFAULT_PORT : Integer.parseInt(portStr);

        System.out.print(BOLD + "Your username: " + RESET);
        String username = scanner.nextLine().trim();

        // ── connect ──
        ChatClient client = new ChatClient(host, port);
        if (!client.connect(username)) {
            System.out.println(RED + "Failed to connect. Exiting." + RESET);
            return;
        }

        System.out.println(GREEN + BOLD + "\n  ✓ Connected as '" + username + "'" + RESET);
        printHelp();

        // ── start listener thread ──
        client.startListening();

        // ── main input loop ──
        while (client.running) {
            String input = scanner.nextLine();
            if (input == null || !client.running) break;
            input = input.trim();
            if (input.isEmpty()) continue;

            if (input.equalsIgnoreCase("/quit")) {
                client.disconnect();
                break;
            } else if (input.equalsIgnoreCase("/list")) {
                client.requestUserList();
            } else if (input.equalsIgnoreCase("/help")) {
                printHelp();
            } else if (input.startsWith("@")) {
                // ── @recipient message  OR  @all message ──
                int space = input.indexOf(' ');
                if (space < 0) {
                    printError("Usage: @username message  or  @all message");
                    continue;
                }
                String target  = input.substring(1, space);
                String message = input.substring(space + 1).trim();
                if (message.isEmpty()) {
                    printError("Message cannot be empty.");
                    continue;
                }

                if (target.equalsIgnoreCase("all")) {
                    client.sendBroadcast(message);
                } else {
                    client.sendDirectMessage(target, message);
                }
            } else {
                printError("Unknown command. Type /help for usage.");
            }
        }

        scanner.close();
    }
}
