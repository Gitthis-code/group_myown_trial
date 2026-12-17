package org.example.docsearch.config;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public record Config(
        String mongoUri,
        String mongoDatabase,
        String redisHost,
        int redisPort,
        String ollamaUrl,
        String embeddingModel,
        int cacheTtlSeconds,
        int chunkMaxWords,
        int chunkOverlapWords,
        double vectorMinScore
) {
    public static Config load() throws IOException {
        Map<String, String> values = new HashMap<>();
        Path envFile = findEnvFile();
        if (Files.exists(envFile)) {
            for (String line : Files.readAllLines(envFile)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int separator = trimmed.indexOf('=');
                if (separator <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, separator).trim();
                String value = trimmed.substring(separator + 1).trim();
                if (value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                values.put(key, value);
            }
        }

        String mongoPortValue = value("MONGO_PORT", "27017", values);
        String redisPortValue = value("REDIS_PORT", "6379", values);
        String ttlValue = value("CACHE_TTL_SECONDS", "300", values);
        String chunkMaxWordsValue = value("CHUNK_MAX_WORDS", "400", values);
        String chunkOverlapWordsValue = value("CHUNK_OVERLAP_WORDS", "50", values);
        int mongoPort = parsePort("MONGO_PORT", mongoPortValue);
        int redisPort = parsePositiveInt("REDIS_PORT", redisPortValue);
        int ttl = parsePositiveInt("CACHE_TTL_SECONDS", ttlValue);
        int chunkMaxWords = parsePositiveInt("CHUNK_MAX_WORDS", chunkMaxWordsValue);
        int chunkOverlapWords = parseNonNegativeInt("CHUNK_OVERLAP_WORDS", chunkOverlapWordsValue);
        if (chunkOverlapWords >= chunkMaxWords) {
            throw new IllegalArgumentException("CHUNK_OVERLAP_WORDS måste vara mindre än CHUNK_MAX_WORDS.");
        }
        double vectorMinScore = parseScore(value("VECTOR_MIN_SCORE", "0.0", values));
        return new Config(
                mongoUri(values, mongoPort),
                value("MONGO_DATABASE", "local_document_search", values),
                value("REDIS_HOST", "localhost", values),
                redisPort,
                value("OLLAMA_URL", "http://localhost:11434", values),
                value("EMBEDDING_MODEL", "bge-m3", values),
                ttl,
                chunkMaxWords,
                chunkOverlapWords,
                vectorMinScore
        );
    }

    private static Path findEnvFile() {
        String configuredPath = System.getenv("DOTENV_PATH");
        if (configuredPath != null && !configuredPath.isBlank()) {
            Path explicitPath = Path.of(configuredPath).toAbsolutePath().normalize();
            if (!Files.isRegularFile(explicitPath)) {
                throw new IllegalArgumentException("DOTENV_PATH pekar inte på en .env-fil: " + explicitPath);
            }
            return explicitPath;
        }

        Path currentDirectory = Path.of("").toAbsolutePath();
        Path fileFromWorkingDirectory = findInParents(currentDirectory);
        if (fileFromWorkingDirectory != null) {
            return fileFromWorkingDirectory;
        }

        try {
            Path classLocation = Path.of(Config.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()).toAbsolutePath();
            Path fileFromClassLocation = findInParents(
                    Files.isDirectory(classLocation) ? classLocation : classLocation.getParent());
            if (fileFromClassLocation != null) {
                return fileFromClassLocation;
            }
        } catch (Exception e) {
            throw new IllegalStateException("Kunde inte hitta programmets plats för att läsa .env.", e);
        }
        return currentDirectory.resolve(".env");
    }

    private static Path findInParents(Path start) {
        Path directory = start;
        while (directory != null) {
            Path candidate = directory.resolve(".env");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            directory = directory.getParent();
        }
        return null;
    }

    private static String mongoUri(Map<String, String> values, int port) {
        String configuredUri = value("MONGO_URI", "", values);
        if (!configuredUri.isBlank()) {
            return configuredUri;
        }
        String host = value("MONGO_HOST", "localhost", values);
        String username = value("MONGO_USER", "", values);
        String password = value("MONGO_PASSWORD", "", values);
        if (username.isBlank() != password.isBlank()) {
            throw new IllegalArgumentException("MONGO_USER och MONGO_PASSWORD måste anges tillsammans.");
        }
        String credentials = username.isBlank() ? ""
                : encodeUserInfo(username) + ":" + encodeUserInfo(password) + "@";
        String authSource = username.isBlank()
                ? ""
                : "/?authSource=" + encodeUserInfo(value("MONGO_AUTH_SOURCE", "admin", values));
        return "mongodb://" + credentials + host + ":" + port + authSource;
    }

    private static String encodeUserInfo(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String value(String key, String fallback, Map<String, String> fileValues) {
        String environmentValue = System.getenv(key);
        if (environmentValue != null && !environmentValue.isBlank()) {
            return environmentValue.trim();
        }
        return fileValues.getOrDefault(key, fallback);
    }

    private static int parsePositiveInt(String key, String value) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
            // Report the configuration error below with the setting name.
        }
        throw new IllegalArgumentException(key + " måste vara ett positivt heltal.");
    }

    private static int parseNonNegativeInt(String key, String value) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed >= 0) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
            // Report the configuration error below with the setting name.
        }
        throw new IllegalArgumentException(key + " måste vara ett icke-negativt heltal.");
    }

    private static int parsePort(String key, String value) {
        int port = parsePositiveInt(key, value);
        if (port > 65535) {
            throw new IllegalArgumentException(key + " måste vara mellan 1 och 65535.");
        }
        return port;
    }

    private static double parseScore(String value) {
        try {
            double score = Double.parseDouble(value);
            if (Double.isFinite(score) && score >= -1.0 && score <= 1.0) {
                return score;
            }
        } catch (NumberFormatException ignored) {
            // Report the configuration error below with the setting name.
        }
        throw new IllegalArgumentException("VECTOR_MIN_SCORE måste vara ett tal mellan -1 och 1.");
    }
}
