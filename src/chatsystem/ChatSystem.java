package chatsystem;

import chatsystem.client.ChatClient;
import chatsystem.gui.ChatGUI;
import chatsystem.protocol.Protocol;
import chatsystem.server.ChatServer;

import java.util.Scanner;

/**
 * Launcher for the Chat System.
 *
 * Presents a menu to start the server and client together,
 * a standalone server, or clients in CLI or GUI modes.
 */
public class ChatSystem {

    /* ── ANSI colours ── */
    private static final String RESET  = "\u001B[0m";
    private static final String CYAN   = "\u001B[36m";
    private static final String YELLOW = "\u001B[33m";
    private static final String GREEN  = "\u001B[32m";
    private static final String BOLD   = "\u001B[1m";

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println(CYAN + BOLD);
        System.out.println("╔═══════════════════════════════════════════════╗");
        System.out.println("║         TCP SOCKET CHAT SYSTEM                ║");
        System.out.println("║         ─────────────────────                 ║");
        System.out.println("║   A relay-based private messaging system      ║");
        System.out.println("╠═══════════════════════════════════════════════╣");
        System.out.println("║                                               ║");
        System.out.println("║   1) Start Server & GUI Client (NetBeans)     ║");
        System.out.println("║   2) Start Relay Server Only                  ║");
        System.out.println("║   3) Start GUI Chat Client Only               ║");
        System.out.println("║   4) Start Console Chat Client                ║");
        System.out.println("║   5) Exit                                     ║");
        System.out.println("║                                               ║");
        System.out.println("╚═══════════════════════════════════════════════╝");
        System.out.println(RESET);

        System.out.print(BOLD + "Choose an option [1/2/3/4/5]: " + RESET);
        String choice = scanner.nextLine().trim();

        switch (choice) {
            case "1":
                startServerAndGui(scanner, args);
                break;
            case "2":
                startServerOnly(scanner);
                break;
            case "3":
                ChatGUI.main(args);
                break;
            case "4":
                ChatClient.main(args);
                break;
            case "5":
                System.out.println(YELLOW + "Goodbye!" + RESET);
                break;
            default:
                System.out.println(YELLOW + "Invalid choice. Exiting." + RESET);
                break;
        }
    }

    private static void startServerAndGui(Scanner scanner, String[] args) {
        System.out.print(BOLD + "Port [" + Protocol.DEFAULT_PORT + "]: " + RESET);
        String portStr = scanner.nextLine().trim();
        int port = portStr.isEmpty() ? Protocol.DEFAULT_PORT : Integer.parseInt(portStr);

        System.out.println(GREEN + BOLD + "\n  Starting relay server in background on port " + port + " ..." + RESET);
        
        // Start the server in a separate background thread
        ChatServer server = new ChatServer(port);
        Thread serverThread = new Thread(server::start, "BackgroundServer");
        serverThread.setDaemon(true);
        serverThread.start();

        // Give server a short moment to start binding to the port
        try {
            Thread.sleep(500);
        } catch (InterruptedException ignored) {}

        System.out.println(GREEN + BOLD + "  Launching GUI Client... Connect to localhost:" + port + " to start chatting!" + RESET);
        ChatGUI.main(args);
    }

    private static void startServerOnly(Scanner scanner) {
        System.out.print(BOLD + "Port [" + Protocol.DEFAULT_PORT + "]: " + RESET);
        String portStr = scanner.nextLine().trim();
        int port = portStr.isEmpty() ? Protocol.DEFAULT_PORT : Integer.parseInt(portStr);

        System.out.println(GREEN + BOLD + "\n  Starting standalone relay server on port " + port + " ..." + RESET);
        System.out.println(YELLOW + "  (Press Ctrl+C to stop)\n" + RESET);

        ChatServer server = new ChatServer(port);
        server.start();
    }
}


