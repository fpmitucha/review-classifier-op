package ru.innopolis.reviews.adapters;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import ru.innopolis.reviews.domain.WeightedModel;

public final class FileModelLoader {
    private FileModelLoader() {}
    public static WeightedModel load(Path path, double threshold, String version) throws IOException {
        var weights = new HashMap<String, Double>();
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] columns = line.split("\t", -1);
                if (columns.length != 2 || !columns[0].matches("\\p{Ll}+")) {
                    throw new IOException("Invalid model row");
                }
                double weight;
                try { weight = Double.parseDouble(columns[1]); }
                catch (NumberFormatException e) { throw new IOException("Invalid model weight", e); }
                if (!Double.isFinite(weight)
                        || weights.putIfAbsent(columns[0], weight) != null) {
                    throw new IOException("Non-finite or duplicate model weight");
                }
            }
        }
        if (weights.isEmpty()) throw new IOException("Model is empty");
        return new WeightedModel(weights, threshold, version);
    }
}
