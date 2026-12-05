package tcp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class LeaderboardManager {

    private final Path filePath;
    private final Map<String, PlayerRecord> records = new HashMap<>();

    public LeaderboardManager(String filename) {
        this.filePath = Paths.get(filename).toAbsolutePath().normalize();
        load();
    }

    public synchronized void recordGame(String playerName, int score, boolean won) {
        if (playerName == null || playerName.isBlank()) {
            return;
        }
        String cleanName = playerName.trim();
        String key = cleanName.toLowerCase(Locale.ROOT);
        PlayerRecord rec = records.computeIfAbsent(key, k -> new PlayerRecord(cleanName, 0, 0, 0));
        rec.displayName = cleanName;
        rec.gamesPlayed++;
        if (won) {
            rec.wins++;
        }
        if (score > rec.bestScore) {
            rec.bestScore = score;
        }
        rec.totalScore += Math.max(0, score);
        save();
    }

    public synchronized JSONArray toJsonArray() {
        List<PlayerRecord> sorted = new ArrayList<>(records.values());
        sorted.sort(Comparator
                .comparingInt((PlayerRecord r) -> r.bestScore).reversed()
                .thenComparing(Comparator.comparingInt((PlayerRecord r) -> r.wins).reversed())
                .thenComparing(r -> r.displayName.toLowerCase(Locale.ROOT)));

        JSONArray arr = new JSONArray();
        int limit = Math.min(10, sorted.size());
        for (int i = 0; i < limit; i++) {
            PlayerRecord r = sorted.get(i);
            JSONObject obj = new JSONObject();
            obj.put("rank", i + 1);
            obj.put("name", r.displayName);
            obj.put("bestScore", r.bestScore);
            obj.put("totalScore", r.totalScore);
            obj.put("wins", r.wins);
            obj.put("gamesPlayed", r.gamesPlayed);
            arr.put(obj);
        }
        return arr;
    }

    private void load() {
        if (!Files.exists(filePath)) {
            return;
        }
        try {
            String content = Files.readString(filePath, StandardCharsets.UTF_8);
            if (content.isBlank()) {
                return;
            }
            JSONArray arr = new JSONArray(content);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String name = obj.optString("name", "").trim();
                if (name.isEmpty()) {
                    continue;
                }
                int bestScore = obj.optInt("bestScore", obj.optInt("score", 0));
                int totalScore = obj.optInt("totalScore", bestScore);
                int wins = obj.optInt("wins", 0);
                int gamesPlayed = obj.optInt("gamesPlayed", wins);
                PlayerRecord rec = new PlayerRecord(name, bestScore, wins, gamesPlayed);
                rec.totalScore = totalScore;
                records.put(name.toLowerCase(Locale.ROOT), rec);
            }
        } catch (Exception e) {
            System.err.println("[Leaderboard] No se pudo leer " + filePath + ": " + e.getMessage());
        }
    }

    private void save() {
        JSONArray arr = new JSONArray();
        for (PlayerRecord r : records.values()) {
            JSONObject obj = new JSONObject();
            obj.put("name", r.displayName);
            obj.put("bestScore", r.bestScore);
            obj.put("totalScore", r.totalScore);
            obj.put("wins", r.wins);
            obj.put("gamesPlayed", r.gamesPlayed);
            arr.put(obj);
        }
        try {
            Files.writeString(filePath, arr.toString(2), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[Leaderboard] Error al guardar " + filePath + ": " + e.getMessage());
        }
    }

    private static class PlayerRecord {
        String displayName;
        int bestScore;
        int totalScore;
        int wins;
        int gamesPlayed;

        PlayerRecord(String displayName, int bestScore, int wins, int gamesPlayed) {
            this.displayName = displayName;
            this.bestScore = bestScore;
            this.totalScore = bestScore;
            this.wins = wins;
            this.gamesPlayed = gamesPlayed;
        }
    }
}
