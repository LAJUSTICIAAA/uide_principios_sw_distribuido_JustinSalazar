package udp;

import org.json.JSONObject;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class UdpClient extends JFrame {

    private static final Color BG_MAIN = new Color(15, 23, 42);
    private static final Color BG_CARD = new Color(30, 41, 59);
    private static final Color BG_DARK = new Color(22, 31, 48);
    private static final Color BORDER_COLOR = new Color(51, 65, 85);
    private static final Color ACCENT_CYAN = new Color(56, 189, 248);
    private static final Color ACCENT_GREEN = new Color(34, 197, 94);
    private static final Color ACCENT_RED = new Color(239, 68, 68);
    private static final Color TEXT_PRIMARY = new Color(248, 250, 252);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);

    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField nameField;
    private final JButton sendButton;
    private final JLabel greetingLabel;
    private final JLabel metaLabel;
    private final ImageDisplayPanel imagePanel;

    public UdpClient(String defaultHost, int defaultPort) {
        super("Cliente UDP — Solicitud de Imagen en JSON");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(720, 620));
        setPreferredSize(new Dimension(780, 660));

        JPanel root = new JPanel(new BorderLayout(16, 16));
        root.setBackground(BG_MAIN);
        root.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JPanel topCard = new JPanel(new BorderLayout(12, 12));
        topCard.setBackground(BG_CARD);
        topCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
        ));

        JLabel title = new JLabel("Cliente UDP — Protocolo JSON");
        title.setFont(new Font("Segoe UI", Font.BOLD, 20));
        title.setForeground(ACCENT_CYAN);
        topCard.add(title, BorderLayout.NORTH);

        JPanel inputsRow = new JPanel(new GridLayout(1, 3, 12, 0));
        inputsRow.setOpaque(false);

        hostField = createField(defaultHost);
        portField = createField(String.valueOf(defaultPort));
        nameField = createField("");

        inputsRow.add(wrapLabel("Host / IP", hostField));
        inputsRow.add(wrapLabel("Puerto UDP", portField));
        inputsRow.add(wrapLabel("Tu nombre", nameField));
        topCard.add(inputsRow, BorderLayout.CENTER);

        sendButton = new JButton("Enviar saludo UDP y recibir imagen");
        sendButton.setFont(new Font("Segoe UI", Font.BOLD, 14));
        sendButton.setBackground(new Color(99, 102, 241));
        sendButton.setForeground(TEXT_PRIMARY);
        sendButton.setFocusPainted(false);
        sendButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        sendButton.setBorder(BorderFactory.createEmptyBorder(10, 18, 10, 18));
        sendButton.addActionListener(e -> requestImageUdp());
        nameField.addActionListener(e -> requestImageUdp());
        topCard.add(sendButton, BorderLayout.SOUTH);

        root.add(topCard, BorderLayout.NORTH);

        JPanel centerCard = new JPanel(new BorderLayout(8, 10));
        centerCard.setBackground(BG_CARD);
        centerCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
        ));

        greetingLabel = new JLabel("Ingresa tu nombre y pulsa el botón para recibir una imagen por UDP.", SwingConstants.CENTER);
        greetingLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
        greetingLabel.setForeground(TEXT_PRIMARY);

        imagePanel = new ImageDisplayPanel();

        metaLabel = new JLabel("Esperando solicitud...", SwingConstants.CENTER);
        metaLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        metaLabel.setForeground(TEXT_MUTED);

        centerCard.add(greetingLabel, BorderLayout.NORTH);
        centerCard.add(imagePanel, BorderLayout.CENTER);
        centerCard.add(metaLabel, BorderLayout.SOUTH);

        root.add(centerCard, BorderLayout.CENTER);
        setContentPane(root);
        pack();
        setLocationRelativeTo(null);
    }

    private void requestImageUdp() {
        String host = hostField.getText().trim();
        String portStr = portField.getText().trim();
        String name = nameField.getText().trim();

        if (host.isEmpty()) {
            setStatus("Ingresa el host o IP del servidor UDP.", ACCENT_RED);
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            setStatus("Puerto UDP inválido.", ACCENT_RED);
            return;
        }
        if (name.isEmpty()) {
            setStatus("Ingresa tu nombre antes de enviar.", ACCENT_RED);
            nameField.requestFocusInWindow();
            return;
        }

        sendButton.setEnabled(false);
        setStatus("Enviando JSON por UDP a " + host + ":" + port + "...", ACCENT_CYAN);
        metaLabel.setText("Esperando fragmentos del servidor...");

        Thread worker = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.setSoTimeout(5000);
                socket.setReceiveBufferSize(512 * 1024);

                JSONObject payload = new JSONObject();
                payload.put("name", name);
                JSONObject hello = new JSONObject();
                hello.put("type", "hello");
                hello.put("payload", payload);

                byte[] outBytes = hello.toString().getBytes(StandardCharsets.UTF_8);
                InetAddress address = InetAddress.getByName(host);
                socket.send(new DatagramPacket(outBytes, outBytes.length, address, port));

                byte[] buf = new byte[16384];
                String transferId = null;
                int totalChunks = -1;
                String greeting = "";
                String imageName = "";
                int imageBytes = 0;
                Map<Integer, String> receivedChunks = new HashMap<>();

                while (totalChunks == -1 || receivedChunks.size() < totalChunks) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    socket.receive(packet);
                    String raw = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                    JSONObject msg = new JSONObject(raw);
                    String type = msg.optString("type", "");
                    JSONObject p = msg.optJSONObject("payload");
                    if (p == null) {
                        p = new JSONObject();
                    }

                    if ("error".equals(type)) {
                        String errMsg = "[" + p.optString("code", "ERROR") + "] " + p.optString("message", "Error UDP");
                        SwingUtilities.invokeLater(() -> {
                            setStatus(errMsg, ACCENT_RED);
                            metaLabel.setText("Solicitud rechazada por el servidor.");
                            sendButton.setEnabled(true);
                        });
                        return;
                    }

                    if (!"image_chunk".equals(type)) {
                        continue;
                    }

                    String tid = p.optString("transferId", "");
                    if (transferId == null) {
                        transferId = tid;
                        totalChunks = p.optInt("totalChunks", 1);
                        greeting = p.optString("greeting", "¡Respuesta recibida!");
                        imageName = p.optString("imageName", "imagen");
                        imageBytes = p.optInt("imageBytes", 0);
                    }
                    if (!transferId.equals(tid)) {
                        continue;
                    }
                    int idx = p.optInt("chunkIndex", 0);
                    receivedChunks.put(idx, p.optString("dataBase64", ""));
                }

                StringBuilder fullBase64 = new StringBuilder();
                for (int i = 0; i < totalChunks; i++) {
                    String part = receivedChunks.get(i);
                    if (part == null) {
                        throw new IOException("Faltó el fragmento UDP #" + i);
                    }
                    fullBase64.append(part);
                }

                byte[] decoded = Base64.getDecoder().decode(fullBase64.toString());
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(decoded));

                final String finalGreeting = greeting;
                final String finalMeta = String.format("Archivo: %s  |  Tamaño: %,d bytes  |  Fragmentos UDP: %d",
                        imageName, imageBytes, totalChunks);

                SwingUtilities.invokeLater(() -> {
                    setStatus(finalGreeting, ACCENT_GREEN);
                    metaLabel.setText(finalMeta);
                    imagePanel.setImage(img);
                    sendButton.setEnabled(true);
                });
            } catch (SocketTimeoutException timeout) {
                SwingUtilities.invokeLater(() -> {
                    setStatus("Tiempo de espera agotado. Verifica que el servidor UDP esté activo en " + host + ":" + port, ACCENT_RED);
                    metaLabel.setText("Timeout UDP (5s)");
                    sendButton.setEnabled(true);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    setStatus("Error UDP: " + ex.getMessage(), ACCENT_RED);
                    metaLabel.setText("No se pudo completar la transferencia.");
                    sendButton.setEnabled(true);
                });
            }
        }, "udp-client-worker");
        worker.setDaemon(true);
        worker.start();
    }

    private void setStatus(String text, Color color) {
        greetingLabel.setText(text);
        greetingLabel.setForeground(color);
    }

    private JTextField createField(String initial) {
        JTextField tf = new JTextField(initial);
        tf.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        tf.setBackground(BG_MAIN);
        tf.setForeground(TEXT_PRIMARY);
        tf.setCaretColor(ACCENT_CYAN);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR, 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        return tf;
    }

    private JPanel wrapLabel(String title, JTextField field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel lbl = new JLabel(title);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lbl.setForeground(TEXT_MUTED);
        p.add(lbl, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    private static class ImageDisplayPanel extends JPanel {
        private BufferedImage image;
        private float alpha = 1f;
        private final Timer fadeTimer;

        ImageDisplayPanel() {
            setBackground(BG_DARK);
            setPreferredSize(new Dimension(600, 380));
            fadeTimer = new Timer(18, e -> {
                alpha += 0.08f;
                if (alpha >= 1f) {
                    alpha = 1f;
                    ((Timer) e.getSource()).stop();
                }
                repaint();
            });
        }

        void setImage(BufferedImage img) {
            this.image = img;
            this.alpha = 0.08f;
            fadeTimer.restart();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

            int pad = 12;
            int w = getWidth() - pad * 2;
            int h = getHeight() - pad * 2;

            if (image == null) {
                g2.setColor(TEXT_MUTED);
                g2.setFont(new Font("Segoe UI", Font.PLAIN, 14));
                String msg = "Sin imagen recibida aún";
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(msg, pad + (w - fm.stringWidth(msg)) / 2, pad + (h - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
                return;
            }

            double scale = Math.min((double) w / image.getWidth(), (double) h / image.getHeight());
            int dw = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int dh = Math.max(1, (int) Math.round(image.getHeight() * scale));
            int dx = pad + (w - dw) / 2;
            int dy = pad + (h - dh) / 2;

            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
            RoundRectangle2D clip = new RoundRectangle2D.Float(dx, dy, dw, dh, 16, 16);
            g2.setClip(clip);
            g2.drawImage(image, dx, dy, dw, dh, null);
            g2.dispose();
        }
    }

    public static void main(String[] args) {
        String host = args.length >= 1 ? args[0] : "localhost";
        int port = UdpServer.DEFAULT_PORT;
        if (args.length >= 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException ignored) {
            }
        }

        final String finalHost = host;
        final int finalPort = port;
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new UdpClient(finalHost, finalPort).setVisible(true);
        });
    }
}
