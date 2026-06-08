package chatsystem.gui;

import chatsystem.protocol.Message;
import chatsystem.protocol.MessageType;
import chatsystem.protocol.Protocol;
import chatsystem.server.ChatServer;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.Socket;

/**
 * Modern dark-themed Swing GUI for the TCP Chat System.
 *
 * <p>Features:
 * <ul>
 *   <li><b>Embedded server</b> — optionally starts the relay server in-process,
 *       so a single NetBeans "Run" gives you a working server + client.</li>
 *   <li><b>Private messaging</b> — click a user in the sidebar to chat privately.</li>
 *   <li><b>Broadcast</b> — select "Everyone" to send to all clients.</li>
 *   <li><b>Auto-refresh</b> — online user list updates every 3 seconds.</li>
 * </ul>
 */
public class ChatGUI extends JFrame {

    /* ══════════════════════════════════════════════════════════
       COLOUR PALETTE
       ══════════════════════════════════════════════════════════ */
    private static final Color BG_DARK      = new Color(24, 24, 37);
    private static final Color BG_PANEL     = new Color(36, 36, 54);
    private static final Color BG_SIDEBAR   = new Color(30, 30, 46);
    private static final Color BG_INPUT     = new Color(49, 49, 73);
    private static final Color BG_HOVER     = new Color(58, 58, 86);
    private static final Color TEXT_PRIMARY  = new Color(205, 214, 244);
    private static final Color TEXT_DIM      = new Color(147, 153, 178);
    private static final Color ACCENT        = new Color(137, 180, 250);   // blue
    private static final Color ACCENT_PURPLE = new Color(180, 130, 240);
    private static final Color CLR_PRIVATE   = new Color(116, 199, 236);   // cyan
    private static final Color CLR_BROADCAST = new Color(166, 227, 161);   // green
    private static final Color CLR_SYSTEM    = new Color(249, 226, 175);   // yellow
    private static final Color CLR_ERROR     = new Color(243, 139, 168);   // red
    private static final Color CLR_SENT      = new Color(147, 153, 178);   // dim
    private static final Color BORDER_COLOR  = new Color(69, 71, 90);
    private static final Color ONLINE_GREEN  = new Color(166, 227, 161);
    private static final Color BTN_PRIMARY   = new Color(137, 180, 250);
    private static final Color BTN_DANGER    = new Color(243, 139, 168);

    /* ══════════════════════════════════════════════════════════
       FONTS
       ══════════════════════════════════════════════════════════ */
    private static final Font FONT_TITLE   = new Font("Segoe UI", Font.BOLD, 28);
    private static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FONT_LABEL   = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FONT_INPUT   = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font FONT_BUTTON  = new Font("Segoe UI", Font.BOLD, 14);
    private static final Font FONT_CHAT    = new Font("Consolas", Font.PLAIN, 13);
    private static final Font FONT_CHAT_B  = new Font("Consolas", Font.BOLD, 13);
    private static final Font FONT_SIDEBAR = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font FONT_HEADER  = new Font("Segoe UI", Font.BOLD, 14);

    /* ══════════════════════════════════════════════════════════
       LOGIN PANEL COMPONENTS
       ══════════════════════════════════════════════════════════ */
    private JPanel loginPanel;
    private JTextField loginUsername;
    private JTextField loginHost;
    private JTextField loginPort;
    private JCheckBox  startServerCheck;
    private JButton    connectButton;
    private JLabel     loginStatus;

    /* ══════════════════════════════════════════════════════════
       CHAT PANEL COMPONENTS
       ══════════════════════════════════════════════════════════ */
    private JPanel chatPanel;
    private JTextPane chatArea;
    private StyledDocument chatDoc;
    private DefaultListModel<String> userListModel;
    private JList<String> userList;
    private JTextField messageField;
    private JButton sendButton;
    private JButton disconnectButton;
    private JLabel connectedAsLabel;
    private JLabel recipientLabel;
    private String selectedRecipient = "Everyone";

    /* ══════════════════════════════════════════════════════════
       NETWORKING STATE
       ══════════════════════════════════════════════════════════ */
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private String username;
    private volatile boolean connected;
    private Thread listenerThread;
    private Timer userListTimer;

    /* embedded server */
    private ChatServer embeddedServer;
    private Thread serverThread;

    /* ══════════════════════════════════════════════════════════
       CONSTRUCTOR & INIT
       ══════════════════════════════════════════════════════════ */

    public ChatGUI() {
        super("TCP Chat System");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(900, 620);
        setMinimumSize(new Dimension(700, 500));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DARK);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                handleExit();
            }
        });

        buildLoginPanel();
        buildChatPanel();
        showLogin();

        setVisible(true);
    }

    /* ══════════════════════════════════════════════════════════
       LOGIN PANEL
       ══════════════════════════════════════════════════════════ */

    private void buildLoginPanel() {
        loginPanel = new JPanel(new GridBagLayout());
        loginPanel.setBackground(BG_DARK);

        // card container
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(BG_PANEL);
        card.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(40, 45, 40, 45)
        ));
        card.setMaximumSize(new Dimension(420, 520));

        // title
        JLabel title = new JLabel("\u2b24  TCP Chat System");
        title.setFont(FONT_TITLE);
        title.setForeground(ACCENT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(title);

        card.add(Box.createVerticalStrut(4));

        JLabel subtitle = new JLabel("Connect to the relay server and start chatting");
        subtitle.setFont(FONT_SUBTITLE);
        subtitle.setForeground(TEXT_DIM);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(subtitle);

        card.add(Box.createVerticalStrut(30));

        // username
        card.add(makeLabel("USERNAME"));
        loginUsername = makeTextField("Enter your username");
        card.add(loginUsername);
        card.add(Box.createVerticalStrut(16));

        // host
        card.add(makeLabel("SERVER HOST"));
        loginHost = makeTextField("localhost");
        loginHost.setText("localhost");
        card.add(loginHost);
        card.add(Box.createVerticalStrut(16));

        // port
        card.add(makeLabel("SERVER PORT"));
        loginPort = makeTextField("5000");
        loginPort.setText("5000");
        card.add(loginPort);
        card.add(Box.createVerticalStrut(20));

        // start server checkbox
        startServerCheck = new JCheckBox("  Start local server (run everything in one window)");
        startServerCheck.setFont(FONT_SUBTITLE);
        startServerCheck.setForeground(CLR_SYSTEM);
        startServerCheck.setBackground(BG_PANEL);
        startServerCheck.setFocusPainted(false);
        startServerCheck.setSelected(true);
        startServerCheck.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(startServerCheck);
        card.add(Box.createVerticalStrut(24));

        // connect button
        connectButton = makeButton("Connect", BTN_PRIMARY, BG_DARK);
        connectButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        connectButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        connectButton.addActionListener(e -> performConnect());
        card.add(connectButton);
        card.add(Box.createVerticalStrut(12));

        // status label
        loginStatus = new JLabel(" ");
        loginStatus.setFont(FONT_SUBTITLE);
        loginStatus.setForeground(CLR_ERROR);
        loginStatus.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(loginStatus);

        // allow Enter to connect
        loginUsername.addActionListener(e -> performConnect());
        loginPort.addActionListener(e -> performConnect());

        loginPanel.add(card);
    }

    /* ══════════════════════════════════════════════════════════
       CHAT PANEL
       ══════════════════════════════════════════════════════════ */

    private void buildChatPanel() {
        chatPanel = new JPanel(new BorderLayout());
        chatPanel.setBackground(BG_DARK);

        // ── TOP BAR ──
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(BG_PANEL);
        topBar.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 1, 0, BORDER_COLOR),
                new EmptyBorder(10, 16, 10, 16)
        ));

        connectedAsLabel = new JLabel("Connected as: ");
        connectedAsLabel.setFont(FONT_HEADER);
        connectedAsLabel.setForeground(TEXT_PRIMARY);
        topBar.add(connectedAsLabel, BorderLayout.WEST);

        disconnectButton = makeButton("Disconnect", BTN_DANGER, Color.WHITE);
        disconnectButton.setPreferredSize(new Dimension(120, 34));
        disconnectButton.addActionListener(e -> performDisconnect());
        topBar.add(disconnectButton, BorderLayout.EAST);

        chatPanel.add(topBar, BorderLayout.NORTH);

        // ── SIDEBAR (online users) ──
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(BG_SIDEBAR);
        sidebar.setPreferredSize(new Dimension(180, 0));
        sidebar.setBorder(new MatteBorder(0, 0, 0, 1, BORDER_COLOR));

        JLabel onlineTitle = new JLabel("  \u25cf  Online Users");
        onlineTitle.setFont(FONT_HEADER);
        onlineTitle.setForeground(ONLINE_GREEN);
        onlineTitle.setBorder(new EmptyBorder(12, 8, 12, 8));
        sidebar.add(onlineTitle, BorderLayout.NORTH);

        userListModel = new DefaultListModel<>();
        userListModel.addElement("Everyone");
        userList = new JList<>(userListModel);
        userList.setBackground(BG_SIDEBAR);
        userList.setForeground(TEXT_PRIMARY);
        userList.setFont(FONT_SIDEBAR);
        userList.setSelectionBackground(BG_HOVER);
        userList.setSelectionForeground(ACCENT);
        userList.setSelectedIndex(0);
        userList.setFixedCellHeight(36);
        userList.setBorder(new EmptyBorder(0, 8, 0, 8));
        userList.setCellRenderer(new UserListRenderer());
        userList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                String sel = userList.getSelectedValue();
                if (sel != null) {
                    selectedRecipient = sel;
                    updateRecipientLabel();
                }
            }
        });

        JScrollPane userScroll = new JScrollPane(userList);
        userScroll.setBorder(null);
        userScroll.getViewport().setBackground(BG_SIDEBAR);
        sidebar.add(userScroll, BorderLayout.CENTER);

        chatPanel.add(sidebar, BorderLayout.WEST);

        // ── CHAT AREA ──
        chatArea = new JTextPane();
        chatArea.setEditable(false);
        chatArea.setBackground(BG_DARK);
        chatArea.setForeground(TEXT_PRIMARY);
        chatArea.setFont(FONT_CHAT);
        chatArea.setCaretColor(TEXT_PRIMARY);
        chatArea.setBorder(new EmptyBorder(12, 12, 12, 12));
        chatDoc = chatArea.getStyledDocument();

        JScrollPane chatScroll = new JScrollPane(chatArea);
        chatScroll.setBorder(null);
        chatScroll.getViewport().setBackground(BG_DARK);
        chatScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        chatPanel.add(chatScroll, BorderLayout.CENTER);

        // ── BOTTOM BAR (input) ──
        JPanel bottomBar = new JPanel(new BorderLayout(8, 0));
        bottomBar.setBackground(BG_PANEL);
        bottomBar.setBorder(new CompoundBorder(
                new MatteBorder(1, 0, 0, 0, BORDER_COLOR),
                new EmptyBorder(10, 12, 10, 12)
        ));

        recipientLabel = new JLabel("To: Everyone");
        recipientLabel.setFont(FONT_LABEL);
        recipientLabel.setForeground(ACCENT);
        recipientLabel.setPreferredSize(new Dimension(140, 30));
        bottomBar.add(recipientLabel, BorderLayout.WEST);

        messageField = new JTextField();
        messageField.setFont(FONT_INPUT);
        messageField.setBackground(BG_INPUT);
        messageField.setForeground(TEXT_PRIMARY);
        messageField.setCaretColor(TEXT_PRIMARY);
        messageField.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));
        messageField.addActionListener(e -> performSend());
        bottomBar.add(messageField, BorderLayout.CENTER);

        sendButton = makeButton("Send", BTN_PRIMARY, BG_DARK);
        sendButton.setPreferredSize(new Dimension(80, 36));
        sendButton.addActionListener(e -> performSend());
        bottomBar.add(sendButton, BorderLayout.EAST);

        chatPanel.add(bottomBar, BorderLayout.SOUTH);
    }

    /* ══════════════════════════════════════════════════════════
       VIEW SWITCHING
       ══════════════════════════════════════════════════════════ */

    private void showLogin() {
        getContentPane().removeAll();
        getContentPane().add(loginPanel, BorderLayout.CENTER);
        revalidate();
        repaint();
        loginUsername.requestFocusInWindow();
    }

    private void showChat() {
        getContentPane().removeAll();
        getContentPane().add(chatPanel, BorderLayout.CENTER);
        revalidate();
        repaint();
        messageField.requestFocusInWindow();
    }

    /* ══════════════════════════════════════════════════════════
       CONNECT / DISCONNECT
       ══════════════════════════════════════════════════════════ */

    private void performConnect() {
        String name = loginUsername.getText().trim();
        String host = loginHost.getText().trim();
        String portText = loginPort.getText().trim();

        if (name.isEmpty()) {
            showLoginError("Please enter a username.");
            return;
        }
        if (!Protocol.isValidUsername(name)) {
            showLoginError("Username must be 3\u201320 alphanumeric characters.");
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portText);
            if (port < 1 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            showLoginError("Port must be a number between 1 and 65535.");
            return;
        }

        connectButton.setEnabled(false);
        loginStatus.setForeground(CLR_SYSTEM);
        loginStatus.setText("Connecting...");

        // run connection on a background thread to not block the UI
        new Thread(() -> {
            try {
                // ── optionally start embedded server ──
                if (startServerCheck.isSelected()) {
                    startEmbeddedServer(port);
                    Thread.sleep(500);  // give the server a moment to bind
                }

                // ── connect socket ──
                socket = new Socket(host, port);
                in  = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);

                // ── send CONNECT handshake ──
                sendMsg(Message.connect(name));
                Message response = Message.parse(in);

                if (response == null || response.getType() != MessageType.CONNECT_OK) {
                    String reason = (response != null) ? response.getHeader(Protocol.HEADER_REASON) : "No response";
                    SwingUtilities.invokeLater(() -> {
                        showLoginError(reason != null ? reason : "Connection refused by server.");
                        connectButton.setEnabled(true);
                    });
                    closeSocket();
                    return;
                }

                // ── success ──
                username = name;
                connected = true;

                SwingUtilities.invokeLater(() -> {
                    connectedAsLabel.setText("Connected as:  " + username);
                    // clear chat
                    chatArea.setText("");
                    appendChat("  \u2713 Connected to " + host + ":" + port + " as \"" + username + "\"\n",
                            ONLINE_GREEN, true);
                    appendChat("  Tip: Select a user from the sidebar to send a private message.\n\n",
                            TEXT_DIM, false);
                    showChat();
                });

                // ── start listener ──
                startListening();

                // ── start user list refresh timer ──
                userListTimer = new Timer(3000, e -> {
                    if (connected) sendMsg(Message.listRequest());
                });
                userListTimer.setInitialDelay(300);
                userListTimer.start();

            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> {
                    String errorMsg = e.getMessage();
                    if (errorMsg != null && errorMsg.contains("Connection refused")) {
                        showLoginError("Connection refused. Is the server running on that port?");
                    } else {
                        showLoginError("Error: " + errorMsg);
                    }
                    connectButton.setEnabled(true);
                });
                closeSocket();
            }
        }, "ConnectThread").start();
    }

    private void performDisconnect() {
        connected = false;
        if (userListTimer != null) userListTimer.stop();
        try {
            sendMsg(Message.disconnect());
        } catch (Exception ignored) {}
        closeSocket();
        stopEmbeddedServer();

        SwingUtilities.invokeLater(() -> {
            userListModel.clear();
            userListModel.addElement("Everyone");
            selectedRecipient = "Everyone";
            connectButton.setEnabled(true);
            loginStatus.setText(" ");
            showLogin();
        });
    }

    private void handleExit() {
        if (connected) {
            try { sendMsg(Message.disconnect()); } catch (Exception ignored) {}
        }
        connected = false;
        closeSocket();
        stopEmbeddedServer();
        dispose();
        System.exit(0);
    }

    /* ══════════════════════════════════════════════════════════
       EMBEDDED SERVER
       ══════════════════════════════════════════════════════════ */

    private void startEmbeddedServer(int port) {
        if (embeddedServer != null) return;
        embeddedServer = new ChatServer(port);
        serverThread = new Thread(() -> embeddedServer.start(), "EmbeddedServer");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    private void stopEmbeddedServer() {
        if (embeddedServer != null) {
            embeddedServer.shutdown();
            embeddedServer = null;
        }
        if (serverThread != null) {
            serverThread.interrupt();
            serverThread = null;
        }
    }

    /* ══════════════════════════════════════════════════════════
       LISTENER THREAD (incoming messages)
       ══════════════════════════════════════════════════════════ */

    private void startListening() {
        listenerThread = new Thread(() -> {
            try {
                while (connected) {
                    Message msg = Message.parse(in);
                    if (msg == null) break;
                    handleIncoming(msg);
                }
            } catch (IOException e) {
                if (connected) {
                    SwingUtilities.invokeLater(() ->
                        appendChat("  \u2717 Lost connection to server.\n", CLR_ERROR, true));
                }
            } finally {
                if (connected) {
                    connected = false;
                    SwingUtilities.invokeLater(() -> {
                        if (userListTimer != null) userListTimer.stop();
                        // show reconnect hint
                        appendChat("  Disconnected. Close this window or restart.\n", CLR_ERROR, true);
                    });
                }
            }
        }, "ListenerThread");
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    private void handleIncoming(Message msg) {
        switch (msg.getType()) {

            case MSG: {
                String from = msg.getHeader(Protocol.HEADER_FROM);
                String body = msg.getHeader(Protocol.HEADER_BODY);
                SwingUtilities.invokeLater(() ->
                    appendChat("[PRIVATE \u2190 " + from + "]  " + body + "\n", CLR_PRIVATE, false));
                break;
            }

            case BROADCAST: {
                String from = msg.getHeader(Protocol.HEADER_FROM);
                String body = msg.getHeader(Protocol.HEADER_BODY);
                SwingUtilities.invokeLater(() ->
                    appendChat("[ALL \u2190 " + from + "]  " + body + "\n", CLR_BROADCAST, false));
                break;
            }

            case MSG_FAIL: {
                String reason = msg.getHeader(Protocol.HEADER_REASON);
                SwingUtilities.invokeLater(() ->
                    appendChat("  \u2717 " + reason + "\n", CLR_ERROR, true));
                break;
            }

            case LIST_RESP: {
                String users = msg.getHeader(Protocol.HEADER_USERS);
                SwingUtilities.invokeLater(() -> updateUserList(users));
                break;
            }

            case SYS: {
                String body = msg.getHeader(Protocol.HEADER_BODY);
                SwingUtilities.invokeLater(() ->
                    appendChat("  \u2605 " + body + "\n", CLR_SYSTEM, false));
                break;
            }

            default:
                break;
        }
    }

    /* ══════════════════════════════════════════════════════════
       SEND MESSAGE
       ══════════════════════════════════════════════════════════ */

    private void performSend() {
        String text = messageField.getText().trim();
        if (text.isEmpty() || !connected) return;

        messageField.setText("");

        if (selectedRecipient.equals("Everyone")) {
            sendMsg(Message.broadcast(username, text));
            appendChat("[ALL \u2192 broadcast]  " + text + "\n", CLR_SENT, false);
        } else {
            sendMsg(Message.directMessage(username, selectedRecipient, text));
            appendChat("[PRIVATE \u2192 " + selectedRecipient + "]  " + text + "\n", CLR_SENT, false);
        }
    }

    private void sendMsg(Message msg) {
        if (out != null) {
            out.println(msg.serialize());
            out.flush();
        }
    }

    /* ══════════════════════════════════════════════════════════
       UI HELPERS
       ══════════════════════════════════════════════════════════ */

    private void updateUserList(String usersStr) {
        String currentSelection = userList.getSelectedValue();
        userListModel.clear();
        userListModel.addElement("Everyone");

        if (usersStr != null && !usersStr.isEmpty()) {
            for (String u : usersStr.split(",")) {
                String name = u.trim();
                if (!name.isEmpty() && !name.equalsIgnoreCase(username)) {
                    userListModel.addElement(name);
                }
            }
        }

        // restore selection
        if (currentSelection != null) {
            int idx = -1;
            for (int i = 0; i < userListModel.size(); i++) {
                if (userListModel.get(i).equalsIgnoreCase(currentSelection)) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                userList.setSelectedIndex(idx);
            } else {
                userList.setSelectedIndex(0);
                selectedRecipient = "Everyone";
                updateRecipientLabel();
            }
        }
    }

    private void updateRecipientLabel() {
        if (selectedRecipient.equals("Everyone")) {
            recipientLabel.setText("To: Everyone");
            recipientLabel.setForeground(CLR_BROADCAST);
        } else {
            recipientLabel.setText("To: " + selectedRecipient);
            recipientLabel.setForeground(CLR_PRIVATE);
        }
    }

    private void appendChat(String text, Color color, boolean bold) {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, color);
        StyleConstants.setFontFamily(attrs, "Consolas");
        StyleConstants.setFontSize(attrs, 13);
        if (bold) StyleConstants.setBold(attrs, true);
        try {
            chatDoc.insertString(chatDoc.getLength(), text, attrs);
        } catch (BadLocationException ignored) {}
        // auto-scroll
        chatArea.setCaretPosition(chatDoc.getLength());
    }

    private void showLoginError(String text) {
        loginStatus.setForeground(CLR_ERROR);
        loginStatus.setText(text);
    }

    private void closeSocket() {
        try { if (in     != null) in.close();    } catch (Exception ignored) {}
        try { if (out    != null) out.close();   } catch (Exception ignored) {}
        try { if (socket != null) socket.close(); } catch (Exception ignored) {}
    }

    /* ══════════════════════════════════════════════════════════
       FACTORY METHODS FOR STYLED COMPONENTS
       ══════════════════════════════════════════════════════════ */

    private JLabel makeLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FONT_LABEL);
        label.setForeground(TEXT_DIM);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setBorder(new EmptyBorder(0, 2, 4, 0));
        return label;
    }

    private JTextField makeTextField(String placeholder) {
        JTextField field = new JTextField(20);
        field.setFont(FONT_INPUT);
        field.setBackground(BG_INPUT);
        field.setForeground(TEXT_PRIMARY);
        field.setCaretColor(TEXT_PRIMARY);
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        field.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));
        // placeholder text
        field.putClientProperty("placeholder", placeholder);
        field.setToolTipText(placeholder);
        return field;
    }

    private JButton makeButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isPressed()) {
                    g2.setColor(bg.darker());
                } else if (getModel().isRollover()) {
                    g2.setColor(bg.brighter());
                } else {
                    g2.setColor(bg);
                }
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setFont(FONT_BUTTON);
        btn.setForeground(fg);
        btn.setBackground(bg);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    /* ══════════════════════════════════════════════════════════
       CUSTOM CELL RENDERER FOR USER LIST
       ══════════════════════════════════════════════════════════ */

    private class UserListRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                int index, boolean isSelected, boolean cellHasFocus) {

            JLabel label = (JLabel) super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus);

            String name = (String) value;
            if (name.equals("Everyone")) {
                label.setText("\ud83c\udf10  Everyone");
                label.setForeground(isSelected ? ACCENT : CLR_BROADCAST);
            } else {
                label.setText("\u25cf  " + name);
                label.setForeground(isSelected ? ACCENT : TEXT_PRIMARY);
            }

            label.setFont(FONT_SIDEBAR);
            label.setBackground(isSelected ? BG_HOVER : BG_SIDEBAR);
            label.setBorder(new EmptyBorder(6, 12, 6, 8));
            label.setOpaque(true);
            return label;
        }
    }

    /* ══════════════════════════════════════════════════════════
       MAIN
       ══════════════════════════════════════════════════════════ */

    public static void main(String[] args) {
        // set up look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(ChatGUI::new);
    }
}
