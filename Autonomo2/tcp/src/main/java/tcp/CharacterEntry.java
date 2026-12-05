package tcp;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class CharacterEntry {

    private final String id;
    private final String displayName;
    private final String description;
    private final List<String> acceptedAnswers;
    private final List<String> imageFiles;
    private final List<String> audioFiles;
    private final List<String> clues;

    public CharacterEntry(
            String id,
            String displayName,
            String description,
            List<String> acceptedAnswers,
            List<String> imageFiles,
            List<String> audioFiles,
            List<String> clues
    ) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
        this.acceptedAnswers = List.copyOf(acceptedAnswers);
        this.imageFiles = List.copyOf(imageFiles);
        this.audioFiles = List.copyOf(audioFiles);
        this.clues = List.copyOf(clues);
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public String pickRandomImage(Random random) {
        return imageFiles.get(random.nextInt(imageFiles.size()));
    }

    public String pickRandomAudio(Random random) {
        return audioFiles.get(random.nextInt(audioFiles.size()));
    }

    public List<String> getShuffledClues(Random random) {
        List<String> copy = new ArrayList<>(clues);
        Collections.shuffle(copy, random);
        return copy;
    }

    public boolean matchesAnswer(String rawInput) {
        String normalizedInput = normalize(rawInput);
        if (normalizedInput.isEmpty()) {
            return false;
        }
        for (String accepted : acceptedAnswers) {
            if (normalize(accepted).equals(normalizedInput)) {
                return true;
            }
        }
        return false;
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.trim(), Normalizer.Form.NFD);
        String withoutAccents = decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return withoutAccents
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
