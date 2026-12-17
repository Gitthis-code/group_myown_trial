package org.example.docsearch.search;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Sorts;
import org.example.docsearch.config.Config;
import org.example.docsearch.infrastructure.DatabaseConnections;
import org.example.docsearch.infrastructure.Hashing;
import org.bson.Document;

import java.text.BreakIterator;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SearchService {
    private static final String PREFIX = "docsearch:";
    private static final String HISTORY_KEY = PREFIX + "recent:queries";
    private static final int HISTORY_LIMIT = 20;
    private static final String RESULT_FORMAT_VERSION = "sentence-excerpts-v1";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Config config;

    public SearchService(Config config) {
        this.config = config;
    }

    public SearchResponse search(String query, String mode, int limit) throws Exception {
        String normalizedMode = mode.toLowerCase(Locale.ROOT);
        try (DatabaseConnections connections = DatabaseConnections.open(config)) {
            String version = connections.redis().get(PREFIX + "index:version");
            String cacheKey = searchCacheKey(
                    version == null ? "0" : version,
                    normalizedMode,
                    query,
                    limit,
                    config.embeddingModel(),
                    config.vectorMinScore()
            );
            connections.redis().incr(PREFIX + "stats:searches");
            connections.redis().lpush(HISTORY_KEY, query);
            connections.redis().ltrim(HISTORY_KEY, 0, HISTORY_LIMIT - 1);
            connections.redis().expire(HISTORY_KEY, config.cacheTtlSeconds());

            String cached = connections.redis().get(cacheKey);
            if (cached != null) {
                connections.redis().incr(PREFIX + "stats:cache_hits");
                List<SearchHit> hits = MAPPER.readValue(cached, new TypeReference<>() {});
                return new SearchResponse(hits, "Redis-cache");
            }

            connections.redis().incr(PREFIX + "stats:cache_misses");
            List<SearchHit> hits = normalizedMode.equals("fulltext")
                    ? fullTextSearch(connections, query, limit)
                    : vectorSearch(connections, query, limit);
            connections.redis().setex(cacheKey, config.cacheTtlSeconds(), MAPPER.writeValueAsString(hits));
            return new SearchResponse(hits, "MongoDB");
        }
    }

    public List<String> history() {
        try (DatabaseConnections connections = DatabaseConnections.open(config)) {
            return connections.redis().lrange(HISTORY_KEY, 0, HISTORY_LIMIT - 1);
        }
    }

    public Map<String, String> statistics() {
        String[] metrics = {
                "searches", "cache_hits", "cache_misses", "embedding_cache_hits",
                "embedding_cache_misses", "imported_documents", "imported_chunks"
        };
        Map<String, String> values = new LinkedHashMap<>();
        try (DatabaseConnections connections = DatabaseConnections.open(config)) {
            for (String metric : metrics) {
                String value = connections.redis().get(PREFIX + "stats:" + metric);
                values.put(metric, value == null ? "0" : value);
            }
        }
        return values;
    }

    private List<SearchHit> fullTextSearch(DatabaseConnections connections, String query, int limit) {
        List<SearchHit> hits = new ArrayList<>();
        for (Document chunk : connections.chunks()
                .find(new Document("$text", new Document("$search", query)))
                .projection(Projections.metaTextScore("score"))
                .sort(Sorts.metaTextScore("score"))
                .limit(limit)) {
            Number score = chunk.get("score", Number.class);
            hits.add(new SearchHit(
                    chunk.getString("fileName"),
                    chunk.getString("path"),
                    chunk.getString("documentId"),
                    excerpt(chunk.getString("text"), query, 240),
                    score == null ? 0 : score.doubleValue(),
                    chunk.getInteger("chunkNumber", 0)
            ));
        }
        return hits;
    }

    private List<SearchHit> vectorSearch(DatabaseConnections connections, String query, int limit) throws Exception {
        String embeddingKey = PREFIX + "cache:embedding:" + Hashing.sha256(
                (connections.embeddings().model() + "\n" + query).getBytes(StandardCharsets.UTF_8));
        List<Double> queryVector;
        String cachedEmbedding = connections.redis().get(embeddingKey);
        if (cachedEmbedding != null) {
            connections.redis().incr(PREFIX + "stats:embedding_cache_hits");
            queryVector = MAPPER.readValue(cachedEmbedding, new TypeReference<>() {});
        } else {
            connections.redis().incr(PREFIX + "stats:embedding_cache_misses");
            queryVector = connections.embeddings().embed(List.of(query)).get(0);
            connections.redis().setex(embeddingKey, config.cacheTtlSeconds(), MAPPER.writeValueAsString(queryVector));
        }

        List<SearchHit> hits = new ArrayList<>();
        for (Document chunk : connections.chunks()
                .find(new Document("embeddingModel", connections.embeddings().model()))) {
            List<Double> vector = chunk.getList("embedding", Double.class);
            if (vector == null || vector.size() != queryVector.size()) {
                continue;
            }
            double similarity = cosineSimilarity(queryVector, vector);
            if (similarity < config.vectorMinScore()) {
                continue;
            }
            hits.add(new SearchHit(
                    chunk.getString("fileName"),
                    chunk.getString("path"),
                    chunk.getString("documentId"),
                    excerpt(chunk.getString("text"), query, 240),
                    similarity,
                    chunk.getInteger("chunkNumber", 0)
            ));
        }
        hits.sort(Comparator.comparingDouble(SearchHit::score).reversed());
        return hits.stream().limit(limit).toList();
    }

    private static String searchCacheKey(
            String version,
            String mode,
            String query,
            int limit,
            String embeddingModel,
            double vectorMinScore
    ) {
        String input = RESULT_FORMAT_VERSION + "\n" + version + "\n" + mode + "\n" + limit
                + "\n" + embeddingModel + "\n" + vectorMinScore + "\n" + query;
        return PREFIX + "cache:search:" + Hashing.sha256(input.getBytes(StandardCharsets.UTF_8));
    }

    static String excerpt(String text, String query, int maxLength) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        if (oneLine.length() <= maxLength) {
            return oneLine;
        }

        List<String> sentences = sentences(oneLine);
        String normalizedQuery = query.toLowerCase(Locale.ROOT);
        int selected = 0;
        for (int i = 0; i < sentences.size(); i++) {
            if (sentences.get(i).toLowerCase(Locale.ROOT).contains(normalizedQuery)) {
                selected = i;
                break;
            }
        }

        int end = selected + 1;
        int excerptLength = sentences.get(selected).length();
        while (end < sentences.size()
                && excerptLength + 1 + sentences.get(end).length() <= maxLength) {
            excerptLength += 1 + sentences.get(end).length();
            end++;
        }
        String excerpt = String.join(" ", sentences.subList(selected, end));
        return (selected > 0 ? "…" : "") + excerpt + (end < sentences.size() ? "…" : "");
    }

    private static List<String> sentences(String text) {
        BreakIterator iterator = BreakIterator.getSentenceInstance(Locale.forLanguageTag("sv"));
        iterator.setText(text);
        List<String> sentences = new ArrayList<>();
        int start = iterator.first();
        for (int end = iterator.next(); end != BreakIterator.DONE;
             start = end, end = iterator.next()) {
            String sentence = text.substring(start, end).trim();
            if (!sentence.isEmpty()) {
                sentences.add(sentence);
            }
        }
        return sentences.isEmpty() ? List.of(text) : sentences;
    }

    private static double cosineSimilarity(List<Double> left, List<Double> right) {
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (int i = 0; i < left.size(); i++) {
            double a = left.get(i);
            double b = right.get(i);
            dot += a * b;
            leftNorm += a * a;
            rightNorm += b * b;
        }
        if (leftNorm == 0 || rightNorm == 0) {
            return 0;
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }

    public record SearchResponse(List<SearchHit> hits, String source) {
    }
}
