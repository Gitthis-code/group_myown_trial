package org.example.docsearch.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class EmbeddingClient {
    private static final int BATCH_SIZE = 32;

    private final String endpoint;
    private final String model;
    private final HttpClient httpClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public EmbeddingClient(String baseUrl, String model) {
        this.endpoint = baseUrl.replaceAll("/+$", "") + "/api/embed";
        this.model = model;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public String model() {
        return model;
    }

    public List<List<Double>> embed(List<String> texts) throws IOException, InterruptedException {
        List<List<Double>> embeddings = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
            List<String> batch = texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()));
            embeddings.addAll(embedBatch(batch));
        }
        return embeddings;
    }

    private List<List<Double>> embedBatch(List<String> texts) throws IOException, InterruptedException {
        String body = mapper.createObjectNode()
                .put("model", model)
                .set("input", mapper.valueToTree(texts))
                .toString();
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String detail;
            try {
                JsonNode error = mapper.readTree(response.body()).get("error");
                detail = error == null ? "" : ": " + error.asText();
            } catch (Exception ignored) {
                detail = "";
            }
            throw new IOException("Ollama svarade med HTTP " + response.statusCode() + detail);
        }

        JsonNode root = mapper.readTree(response.body());
        JsonNode values = root.get("embeddings");
        if (values == null || !values.isArray() || values.size() != texts.size()) {
            throw new IOException("Ollama returnerade inte en embedding per text.");
        }
        List<List<Double>> result = new ArrayList<>(values.size());
        for (JsonNode vector : values) {
            if (!vector.isArray() || vector.isEmpty()) {
                throw new IOException("Ollama returnerade en tom eller ogiltig embedding.");
            }
            List<Double> components = new ArrayList<>(vector.size());
            for (JsonNode component : vector) {
                if (!component.isNumber()) {
                    throw new IOException("Ollama returnerade en embedding med ogiltiga värden.");
                }
                components.add(component.doubleValue());
            }
            result.add(components);
        }
        return result;
    }
}
