package udp;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;

public class UdpServer {

    public static final int DEFAULT_PORT = 8080;
    private static final int MAX_RECEIVE_BYTES = 8192;
    private static final int BASE64_CHUNK_SIZE = 4000;

    private final int port;
    private final Path imgDir;
    private final Random random = new Random();

    public UdpServer(int port) {
        this.port = port;
        this.imgDir = resolveImgDir();
    }

    public void start() throws IOException {
        List<Path> images = loadAvailableImages();

        System.out.println("==================================================");
        System.out.println("  SERVIDOR UDP - PROTOCOLO JSON + IMAGEN");
        System.out.println("==================================================");
        System.out.println("Puerto escuchando : " + port);
        System.out.println("Carpeta imágenes  : " + imgDir);
        System.out.println("Imágenes listas   : " + images.size());

        try (DatagramSocket socket = new DatagramSocket(port)) {
            System.out.println("[OK] Esperando datagramas UDP...\n");
            byte[] buffer = new byte[MAX_RECEIVE_BYTES];

            while (true) {
                DatagramPacket request = new DatagramPacket(buffer, buffer.length);
                socket.receive(request);

                InetAddress clientAddr = request.getAddress();
                int clientPort = request.getPort();
                String raw = new String(request.getData(), 0, request.getLength(), StandardCharsets.UTF_8).trim();

                System.out.println("[UDP RECIBIDO] Desde " + clientAddr.getHostAddress() + ":" + clientPort + " -> " + raw);
                handleDatagram(socket, clientAddr, clientPort, raw);
            }
        }
    }

    private void handleDatagram(DatagramSocket socket, InetAddress clientAddr, int clientPort, String raw) {
        JSONObject message;
        try {
            message = new JSONObject(raw);
        } catch (JSONException e) {
            sendError(socket, clientAddr, clientPort, "INVALID_JSON", "El datagrama no contiene un JSON válido.");
            return;
        }

        String type = message.optString("type", "").trim().toLowerCase(Locale.ROOT);
        JSONObject payload = message.optJSONObject("payload");
        if (payload == null) {
            payload = new JSONObject();
        }

        if (!"hello".equals(type)) {
            sendError(socket, clientAddr, clientPort, "UNKNOWN_TYPE", "Tipo UDP esperado: 'hello'. Recibido: " + type);
            return;
        }

        String name = payload.optString("name", "").trim();
        if (name.isEmpty()) {
            sendError(socket, clientAddr, clientPort, "EMPTY_INPUT", "Debes enviar tu nombre dentro de payload.name.");
            return;
        }

        List<Path> images = loadAvailableImages();
        if (images.isEmpty()) {
            sendError(socket, clientAddr, clientPort, "NO_IMAGES", "No se encontraron imágenes en " + imgDir);
            return;
        }

        Path chosen = images.get(random.nextInt(images.size()));
        String imageName = chosen.getFileName().toString();
        try {
            byte[] imgBytes = Files.readAllBytes(chosen);
            String base64 = Base64.getEncoder().encodeToString(imgBytes);
            String transferId = UUID.randomUUID().toString().substring(0, 8);
            int totalChunks = Math.max(1, (int) Math.ceil((double) base64.length() / BASE64_CHUNK_SIZE));
            String greeting = "¡Hola, " + name + "! Aquí tienes una imagen enviada por UDP desde el servidor.";

            System.out.println("[UDP ENVÍO] Imagen: " + imageName + " (" + imgBytes.length + " bytes, "
                    + totalChunks + " fragmentos) -> " + clientAddr.getHostAddress() + ":" + clientPort);

            for (int i = 0; i < totalChunks; i++) {
                int start = i * BASE64_CHUNK_SIZE;
                int end = Math.min(base64.length(), start + BASE64_CHUNK_SIZE);
                String part = base64.substring(start, end);

                JSONObject chunkPayload = new JSONObject();
                chunkPayload.put("transferId", transferId);
                chunkPayload.put("greeting", greeting);
                chunkPayload.put("imageName", imageName);
                chunkPayload.put("imageBytes", imgBytes.length);
                chunkPayload.put("chunkIndex", i);
                chunkPayload.put("totalChunks", totalChunks);
                chunkPayload.put("dataBase64", part);

                JSONObject envelope = new JSONObject();
                envelope.put("type", "image_chunk");
                envelope.put("payload", chunkPayload);

                sendPacket(socket, clientAddr, clientPort, envelope);
                if (totalChunks > 1) {
                    try {
                        Thread.sleep(3);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        } catch (IOException e) {
            sendError(socket, clientAddr, clientPort, "READ_ERROR", "Error leyendo la imagen: " + e.getMessage());
        }
    }

    private void sendError(DatagramSocket socket, InetAddress addr, int port, String code, String message) {
        JSONObject payload = new JSONObject();
        payload.put("code", code);
        payload.put("message", message);

        JSONObject envelope = new JSONObject();
        envelope.put("type", "error");
        envelope.put("payload", payload);
        sendPacket(socket, addr, port, envelope);
    }

    private void sendPacket(DatagramSocket socket, InetAddress addr, int port, JSONObject json) {
        byte[] data = json.toString().getBytes(StandardCharsets.UTF_8);
        DatagramPacket packet = new DatagramPacket(data, data.length, addr, port);
        try {
            socket.send(packet);
        } catch (IOException e) {
            System.err.println("[UDP ERROR] No se pudo enviar datagrama: " + e.getMessage());
        }
    }

    private List<Path> loadAvailableImages() {
        List<Path> characterImages = new ArrayList<>();
        List<Path> allImages = new ArrayList<>();
        if (!Files.isDirectory(imgDir)) {
            return allImages;
        }
        try (Stream<Path> stream = Files.list(imgDir)) {
            stream.filter(Files::isRegularFile).forEach(p -> {
                String lower = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")) {
                    allImages.add(p);
                    if (!lower.contains("cuando")) {
                        characterImages.add(p);
                    }
                }
            });
        } catch (IOException e) {
            System.err.println("[UDP] Error listando imágenes: " + e.getMessage());
        }
        return characterImages.isEmpty() ? allImages : characterImages;
    }

    private static Path resolveImgDir() {
        Path[] candidates = new Path[]{
                Paths.get("..", "img"),
                Paths.get("img"),
                Paths.get("Autonomo2", "img"),
                Paths.get("..", "..", "img")
        };
        for (Path p : candidates) {
            Path norm = p.toAbsolutePath().normalize();
            if (Files.isDirectory(norm)) {
                return norm;
            }
        }
        return Paths.get("..", "img").toAbsolutePath().normalize();
    }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length >= 1) {
            try {
                port = Integer.parseInt(args[0]);
                if (port < 1 || port > 65535) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException e) {
                System.err.println("Puerto inválido '" + args[0] + "', usando " + DEFAULT_PORT);
                port = DEFAULT_PORT;
            }
        }

        UdpServer server = new UdpServer(port);
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("[ERROR FATAL] No se pudo iniciar el servidor UDP: " + e.getMessage());
            System.exit(1);
        }
    }
}
