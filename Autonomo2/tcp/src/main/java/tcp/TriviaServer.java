package tcp;

import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public class TriviaServer {

    public static final int DEFAULT_PORT = 8080;
    public static final int GAME_DURATION_SECONDS = 60;
    public static final int TARGET_SOLVED = 3;

    private final int port;
    private final Path imgDir;
    private final LeaderboardManager leaderboard;
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    private final ScheduledExecutorService timerScheduler = Executors.newScheduledThreadPool(2);

    public TriviaServer(int port) {
        this.port = port;
        this.imgDir = CharacterCatalog.resolveAssetDir("img");
        this.leaderboard = new LeaderboardManager("leaderboard.json");
    }

    public void start() throws IOException {
        System.out.println("==================================================");
        System.out.println("  JUSTICIA QUIZ - SERVIDOR TRIVIA TCP (JSON)");
        System.out.println("==================================================");
        System.out.println("Puerto escuchando : " + port);
        System.out.println("Carpeta imágenes  : " + imgDir);
        System.out.println("Personajes activos: " + CharacterCatalog.getAll().size());
        verifyImages();

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("[OK] Esperando clientes TCP...\n");
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[CONEXIÓN] Nuevo cliente desde " + clientSocket.getRemoteSocketAddress());
                clientPool.submit(new ClientSession(clientSocket));
            }
        } finally {
            clientPool.shutdownNow();
            timerScheduler.shutdownNow();
        }
    }

    private void verifyImages() {
        List<String> expected = new ArrayList<>();
        expected.add(CharacterCatalog.WIN_IMAGE);
        expected.add(CharacterCatalog.LOSE_IMAGE);
        Random r = new Random();
        for (CharacterEntry entry : CharacterCatalog.getAll()) {
            expected.add(entry.pickRandomImage(r));
        }
        for (String name : expected) {
            Path p = imgDir.resolve(name);
            if (!Files.exists(p)) {
                System.err.println("[ADVERTENCIA] No se encontró la imagen: " + p);
            }
        }
    }

    private String encodeImageBase64(String fileName) throws IOException {
        Path path = imgDir.resolve(fileName);
        if (!Files.exists(path)) {
            throw new IOException("Imagen no encontrada: " + path);
        }
        byte[] bytes = Files.readAllBytes(path);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private String getExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "jpg";
    }

    private enum SessionState {
        AWAITING_HELLO,
        IN_LOBBY,
        IN_GAME,
        AWAITING_PLAY_AGAIN,
        CLOSED
    }

    private class ClientSession implements Runnable {

        private final Socket socket;
        private final Object sessionLock = new Object();
        private final Random random = new Random();

        private DataInputStream in;
        private DataOutputStream out;

        private SessionState state = SessionState.AWAITING_HELLO;
        private String playerName = "Invitado";

        private long gameEndMillis;
        private long pausedRemainingMillis;
        private boolean awaitingRevealContinue;
        private int score;
        private int solvedCount;
        private int round;
        private final Set<String> solvedIds = new HashSet<>();
        private CharacterEntry currentCharacter;
        private String currentImageFile;
        private List<String> currentClues;
        private int cluesShown;
        private int wrongAttempts;
        private ScheduledFuture<?> timeoutTask;

        ClientSession(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try {
                socket.setTcpNoDelay(true);
                this.in = new DataInputStream(socket.getInputStream());
                this.out = new DataOutputStream(socket.getOutputStream());

                while (true) {
                    JSONObject message;
                    try {
                        message = JsonFraming.receive(in);
                    } catch (IllegalArgumentException badJson) {
                        sendSafe(JsonFraming.buildError("INVALID_JSON", badJson.getMessage()));
                        continue;
                    }

                    if (message == null) {
                        break;
                    }

                    boolean keepOpen = handleMessage(message);
                    if (!keepOpen) {
                        break;
                    }
                }
            } catch (IOException e) {
                System.out.println("[DESCONEXIÓN] Cliente (" + playerName + ") desconectado: " + e.getMessage());
            } finally {
                cleanup();
            }
        }

        private boolean handleMessage(JSONObject message) {
            String type = message.optString("type", "").trim().toLowerCase(Locale.ROOT);
            JSONObject payload = message.optJSONObject("payload");
            if (payload == null) {
                payload = new JSONObject();
            }

            synchronized (sessionLock) {
                if (state == SessionState.CLOSED) {
                    return false;
                }

                switch (type) {
                    case "hello":
                        return handleHello(payload);
                    case "start_game":
                        return handleStartGame();
                    case "guess":
                        return handleGuess(payload);
                    case "more":
                        return handleMore();
                    case "next":
                        return handleNext();
                    case "play_again":
                        return handlePlayAgain(payload);
                    case "quit":
                        sendGoodbye();
                        return false;
                    default:
                        sendSafe(JsonFraming.buildError("UNKNOWN_TYPE", "Tipo de mensaje no reconocido: " + type));
                        return true;
                }
            }
        }

        private boolean handleHello(JSONObject payload) {
            if (state != SessionState.AWAITING_HELLO) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "Ya te encuentras registrado como " + playerName + "."));
                return true;
            }
            String name = payload.optString("name", "").trim();
            if (name.isEmpty()) {
                sendSafe(JsonFraming.buildError("EMPTY_INPUT", "Debes ingresar un nombre de jugador válido."));
                return true;
            }
            if (name.length() > 30) {
                name = name.substring(0, 30);
            }
            this.playerName = name;
            this.state = SessionState.IN_LOBBY;

            System.out.println("[SESIÓN] Jugador registrado: " + playerName);

            JSONObject resp = new JSONObject();
            resp.put("player", playerName);
            resp.put("message", "¡Bienvenido, " + playerName + "! Adivina " + TARGET_SOLVED
                    + " personajes distintos en " + GAME_DURATION_SECONDS + " segundos.");
            resp.put("target", TARGET_SOLVED);
            resp.put("durationSeconds", GAME_DURATION_SECONDS);
            resp.put("leaderboard", leaderboard.toJsonArray());
            sendSafe(JsonFraming.buildMessage("welcome", resp));
            return true;
        }

        private boolean handleStartGame() {
            if (state != SessionState.IN_LOBBY && state != SessionState.AWAITING_PLAY_AGAIN) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "No puedes iniciar una partida en el estado actual."));
                return true;
            }
            startNewGame();
            return true;
        }

        private void startNewGame() {
            cancelTimer();
            this.state = SessionState.IN_GAME;
            this.score = 0;
            this.solvedCount = 0;
            this.round = 0;
            this.solvedIds.clear();
            this.currentCharacter = null;
            this.currentImageFile = null;
            this.awaitingRevealContinue = false;
            this.pausedRemainingMillis = 0;
            scheduleGameTimer(GAME_DURATION_SECONDS * 1000L);

            System.out.println("[JUEGO] Nueva partida iniciada para " + playerName);

            advanceToNextCharacter(null);
        }

        private void scheduleGameTimer(long durationMillis) {
            cancelTimer();
            long safeMillis = Math.max(1000L, durationMillis);
            this.gameEndMillis = System.currentTimeMillis() + safeMillis;
            this.timeoutTask = timerScheduler.schedule(() -> {
                synchronized (sessionLock) {
                    if (state == SessionState.IN_GAME && !awaitingRevealContinue) {
                        System.out.println("[TIEMPO] Se agotó el tiempo para " + playerName);
                        finishGame(false, "TIME_UP", 0);
                    }
                }
            }, safeMillis, TimeUnit.MILLISECONDS);
        }

        private void pauseTimer() {
            this.pausedRemainingMillis = Math.max(1000L, gameEndMillis - System.currentTimeMillis());
            cancelTimer();
        }

        private void resumeTimer() {
            if (pausedRemainingMillis > 0) {
                long remainingMs = pausedRemainingMillis;
                pausedRemainingMillis = 0;
                scheduleGameTimer(remainingMs);
            }
        }

        private boolean handleMore() {
            if (state != SessionState.IN_GAME) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "No hay una partida activa."));
                return true;
            }
            if (awaitingRevealContinue) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "Pulsa Siguiente para pasar al próximo personaje."));
                return true;
            }
            if (checkTimeExpired()) {
                return true;
            }
            if (cluesShown >= currentClues.size()) {
                sendSafe(JsonFraming.buildError("NO_MORE_CLUES",
                        "Ya se mostraron las " + currentClues.size() + " pistas de este personaje."));
                return true;
            }

            cluesShown++;
            String nextClue = currentClues.get(cluesShown - 1);

            JSONObject resp = new JSONObject();
            resp.put("clueIndex", cluesShown);
            resp.put("maxClues", currentClues.size());
            resp.put("clue", nextClue);
            resp.put("remainingSeconds", getRemainingSeconds());
            sendSafe(JsonFraming.buildMessage("clue", resp));
            return true;
        }

        private boolean handleNext() {
            if (state != SessionState.IN_GAME) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "No hay una partida activa."));
                return true;
            }
            if (awaitingRevealContinue) {
                awaitingRevealContinue = false;
                resumeTimer();
                String previousId = currentCharacter != null ? currentCharacter.getId() : null;
                advanceToNextCharacter(previousId);
                return true;
            }
            if (checkTimeExpired()) {
                return true;
            }
            String previousId = currentCharacter != null ? currentCharacter.getId() : null;
            advanceToNextCharacter(previousId);
            return true;
        }

        private boolean handleGuess(JSONObject payload) {
            if (state != SessionState.IN_GAME) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "No hay una partida activa."));
                return true;
            }
            if (awaitingRevealContinue) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "Ya adivinaste este personaje. Pulsa Continuar."));
                return true;
            }
            if (checkTimeExpired()) {
                return true;
            }

            String answer = payload.optString("answer", "").trim();
            if (answer.isEmpty()) {
                sendSafe(JsonFraming.buildError("EMPTY_INPUT", "Escribe el nombre del personaje antes de adivinar."));
                return true;
            }

            int remaining = getRemainingSeconds();

            if (currentCharacter.matchesAnswer(answer)) {
                int pointsEarned = Math.max(25, 100 - (cluesShown - 1) * 15 - wrongAttempts * 10);
                score += pointsEarned;
                solvedCount++;
                solvedIds.add(currentCharacter.getId());

                String charAudio = currentCharacter.pickRandomAudio(random);
                boolean wonNow = solvedCount >= TARGET_SOLVED;

                System.out.println("[ACIERTO] " + playerName + " adivinó a " + currentCharacter.getDisplayName()
                        + " (+" + pointsEarned + " pts, " + solvedCount + "/" + TARGET_SOLVED + ")");

                JSONObject result = new JSONObject();
                result.put("correct", true);
                result.put("message", "¡Correcto! Era " + currentCharacter.getDisplayName()
                        + " (+" + pointsEarned + " pts)");
                result.put("pointsEarned", pointsEarned);
                result.put("score", score);
                result.put("solved", solvedCount);
                result.put("target", TARGET_SOLVED);
                result.put("characterName", currentCharacter.getDisplayName());
                result.put("characterDescription", currentCharacter.getDescription());
                result.put("audioFile", CharacterCatalog.CORRECT_AUDIO);
                result.put("characterAudioFile", charAudio);
                result.put("remainingSeconds", remaining);
                result.put("hasWon", wonNow);
                result.put("awaitingNext", !wonNow);
                if (currentImageFile != null) {
                    try {
                        result.put("imageBase64", encodeImageBase64(currentImageFile));
                        result.put("imageExt", getExtension(currentImageFile));
                    } catch (IOException e) {
                        System.err.println("[ERROR] No se pudo adjuntar imagen de revelación: " + e.getMessage());
                    }
                }
                sendSafe(JsonFraming.buildMessage("guess_result", result));

                if (wonNow) {
                    int timeBonus = remaining * 2;
                    score += timeBonus;
                    finishGame(true, "TARGET_REACHED", timeBonus);
                } else {
                    awaitingRevealContinue = true;
                    pauseTimer();
                }
            } else {
                wrongAttempts++;
                JSONObject result = new JSONObject();
                result.put("correct", false);
                result.put("message", "No es \"" + answer + "\". ¡Intenta otra vez o pide otra pista!");
                result.put("pointsEarned", 0);
                result.put("score", score);
                result.put("solved", solvedCount);
                result.put("target", TARGET_SOLVED);
                result.put("audioFile", CharacterCatalog.WRONG_AUDIO);
                result.put("remainingSeconds", remaining);
                result.put("hasWon", false);
                sendSafe(JsonFraming.buildMessage("guess_result", result));
            }
            return true;
        }

        private boolean handlePlayAgain(JSONObject payload) {
            if (state != SessionState.AWAITING_PLAY_AGAIN) {
                sendSafe(JsonFraming.buildError("INVALID_STATE", "La partida todavía no ha terminado."));
                return true;
            }
            String choice = payload.optString("choice", "").trim().toLowerCase(Locale.ROOT);
            if ("yes".equals(choice) || "si".equals(choice) || "sí".equals(choice)) {
                startNewGame();
                return true;
            }
            if ("no".equals(choice)) {
                sendGoodbye();
                return false;
            }
            sendSafe(JsonFraming.buildError("INVALID_INPUT", "Responde 'yes' o 'no' para continuar."));
            return true;
        }

        private void advanceToNextCharacter(String excludeId) {
            List<CharacterEntry> available = new ArrayList<>();
            for (CharacterEntry entry : CharacterCatalog.getAll()) {
                if (!solvedIds.contains(entry.getId()) && !entry.getId().equals(excludeId)) {
                    available.add(entry);
                }
            }
            if (available.isEmpty()) {
                for (CharacterEntry entry : CharacterCatalog.getAll()) {
                    if (!solvedIds.contains(entry.getId())) {
                        available.add(entry);
                    }
                }
            }
            if (available.isEmpty()) {
                sendSafe(JsonFraming.buildError("NO_MORE_CHARACTERS", "No hay más personajes disponibles."));
                return;
            }

            this.currentCharacter = available.get(random.nextInt(available.size()));
            this.currentClues = currentCharacter.getShuffledClues(random);
            this.cluesShown = 1;
            this.wrongAttempts = 0;
            this.round++;

            String chosenImage = currentCharacter.pickRandomImage(random);
            this.currentImageFile = chosenImage;
            try {
                String imgB64 = encodeImageBase64(chosenImage);
                JSONObject q = new JSONObject();
                q.put("round", round);
                q.put("solved", solvedCount);
                q.put("target", TARGET_SOLVED);
                q.put("score", score);
                q.put("remainingSeconds", getRemainingSeconds());
                q.put("clueIndex", cluesShown);
                q.put("maxClues", currentClues.size());
                q.put("clue", currentClues.get(0));
                q.put("imageBase64", imgB64);
                q.put("imageExt", getExtension(chosenImage));
                sendSafe(JsonFraming.buildMessage("question", q));
            } catch (IOException e) {
                sendSafe(JsonFraming.buildError("INTERNAL_ERROR", "No se pudo cargar la imagen: " + e.getMessage()));
            }
        }

        private boolean checkTimeExpired() {
            if (System.currentTimeMillis() >= gameEndMillis) {
                finishGame(false, "TIME_UP", 0);
                return true;
            }
            return false;
        }

        private void finishGame(boolean won, String reason, int timeBonus) {
            cancelTimer();
            this.state = SessionState.AWAITING_PLAY_AGAIN;

            leaderboard.recordGame(playerName, score, won);
            System.out.println("[FIN PARTIDA] " + playerName + " | " + (won ? "VICTORIA" : "DERROTA")
                    + " | Puntaje: " + score + " | Aciertos: " + solvedCount + "/" + TARGET_SOLVED);

            String endImage = won ? CharacterCatalog.WIN_IMAGE : CharacterCatalog.LOSE_IMAGE;
            String endAudio = won ? CharacterCatalog.WIN_AUDIO : CharacterCatalog.LOSE_AUDIO;
            String summaryMsg = won
                    ? "¡Felicidades, " + playerName + "! Adivinaste los " + TARGET_SOLVED
                    + " personajes." + (timeBonus > 0 ? " Bono de velocidad: +" + timeBonus + " pts." : "")
                    : "¡Se acabó el tiempo, " + playerName + "! Lograste " + solvedCount + " de "
                    + TARGET_SOLVED + " personajes.";

            JSONObject resp = new JSONObject();
            resp.put("won", won);
            resp.put("reason", reason);
            resp.put("score", score);
            resp.put("timeBonus", timeBonus);
            resp.put("solved", solvedCount);
            resp.put("target", TARGET_SOLVED);
            resp.put("message", summaryMsg);
            resp.put("audioFile", endAudio);
            resp.put("leaderboard", leaderboard.toJsonArray());
            try {
                resp.put("imageBase64", encodeImageBase64(endImage));
                resp.put("imageExt", getExtension(endImage));
            } catch (IOException e) {
                System.err.println("[ERROR] Imagen final no disponible: " + e.getMessage());
            }
            sendSafe(JsonFraming.buildMessage("game_over", resp));
        }

        private void sendGoodbye() {
            cancelTimer();
            this.state = SessionState.CLOSED;
            JSONObject resp = new JSONObject();
            resp.put("message", "¡Gracias por jugar, " + playerName + "! Hasta la próxima.");
            sendSafe(JsonFraming.buildMessage("goodbye", resp));
        }

        private int getRemainingSeconds() {
            long diff = awaitingRevealContinue
                    ? pausedRemainingMillis
                    : (gameEndMillis - System.currentTimeMillis());
            return (int) Math.max(0, (diff + 999) / 1000);
        }

        private void cancelTimer() {
            if (timeoutTask != null) {
                timeoutTask.cancel(false);
                timeoutTask = null;
            }
        }

        private void sendSafe(JSONObject msg) {
            try {
                JsonFraming.send(out, msg);
            } catch (IOException e) {
                System.err.println("[ENVÍO] Error enviando a " + playerName + ": " + e.getMessage());
            }
        }

        private void cleanup() {
            synchronized (sessionLock) {
                cancelTimer();
                state = SessionState.CLOSED;
            }
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            System.out.println("[LIBRE] Sesión cerrada para " + playerName + ". Servidor listo para más clientes.");
        }
    }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length >= 1) {
            try {
                port = Integer.parseInt(args[0]);
                if (port < 1 || port > 65535) {
                    throw new NumberFormatException("Fuera de rango");
                }
            } catch (NumberFormatException e) {
                System.err.println("Puerto inválido '" + args[0] + "', usando " + DEFAULT_PORT);
                port = DEFAULT_PORT;
            }
        }

        TriviaServer server = new TriviaServer(port);
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("[ERROR FATAL] No se pudo iniciar el servidor en el puerto " + port + ": " + e.getMessage());
            System.exit(1);
        }
    }
}
