package tcp;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

// Framing TCP: [4 bytes longitud big-endian][N bytes JSON UTF-8]
public final class JsonFraming {

    private static final int MAX_MESSAGE_BYTES = 10 * 1024 * 1024;

    private JsonFraming() {
    }

    public static void send(DataOutputStream out, JSONObject message) throws IOException {
        byte[] data = message.toString().getBytes(StandardCharsets.UTF_8);
        if (data.length > MAX_MESSAGE_BYTES) {
            throw new IOException("Mensaje demasiado grande: " + data.length + " bytes");
        }
        synchronized (out) {
            out.writeInt(data.length);
            out.write(data);
            out.flush();
        }
    }

    public static JSONObject receive(DataInputStream in) throws IOException {
        int length;
        try {
            length = in.readInt();
        } catch (EOFException e) {
            return null;
        }

        if (length <= 0 || length > MAX_MESSAGE_BYTES) {
            throw new IOException("Longitud de mensaje inválida: " + length);
        }

        byte[] buffer = new byte[length];
        in.readFully(buffer);
        String raw = new String(buffer, StandardCharsets.UTF_8);
        try {
            return new JSONObject(raw);
        } catch (JSONException e) {
            throw new IllegalArgumentException("JSON malformado: " + e.getMessage(), e);
        }
    }

    public static JSONObject buildMessage(String type, JSONObject payload) {
        JSONObject envelope = new JSONObject();
        envelope.put("type", type);
        envelope.put("payload", payload != null ? payload : new JSONObject());
        return envelope;
    }

    public static JSONObject buildError(String code, String message) {
        JSONObject payload = new JSONObject();
        payload.put("code", code);
        payload.put("message", message);
        return buildMessage("error", payload);
    }
}
