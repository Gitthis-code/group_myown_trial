package org.example.docsearch.document;

import com.mongodb.client.model.ReplaceOptions;
import org.example.docsearch.config.Config;
import org.example.docsearch.infrastructure.DatabaseConnections;
import org.example.docsearch.infrastructure.Hashing;
import org.bson.Document;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class DocumentService {
    private static final String PREFIX = "docsearch:";

    private final Config config;

    public DocumentService(Config config) {
        this.config = config;
    }

    public ImportReport importPath(Path input) throws Exception {
        return importPath(input, new ImportProgressListener() {
            @Override
            public void onFileStarted(int index, int total, Path path) {
            }

            @Override
            public void onFileCompleted(int index, int total, FileImportResult result) {
            }
        });
    }

    public ImportReport importPath(Path input, ImportProgressListener listener) throws Exception {
        if (!Files.exists(input)) {
            throw new IllegalArgumentException("Sökvägen finns inte: " + input);
        }

        List<Path> paths;
        if (Files.isDirectory(input)) {
            paths = supportedFiles(input);
        } else if (Files.isRegularFile(input)) {
            if (!isSupported(input)) {
                throw new IllegalArgumentException("Formatet stöds inte. Använd .txt eller .md: " + input);
            }
            paths = List.of(input);
        } else {
            throw new IllegalArgumentException("Sökvägen är varken en vanlig fil eller katalog: " + input);
        }

        List<FileImportResult> results = new ArrayList<>(paths.size());
        if (!paths.isEmpty()) {
            try (DatabaseConnections connections = DatabaseConnections.open(config)) {
                for (int i = 0; i < paths.size(); i++) {
                    Path path = paths.get(i);
                    int index = i + 1;
                    listener.onFileStarted(index, paths.size(), path);
                    FileImportResult result;
                    try {
                        result = importFile(connections, path);
                    } catch (Exception e) {
                        result = new FileImportResult(path, ImportStatus.FAILED, 0, e.getMessage());
                    }
                    results.add(result);
                    listener.onFileCompleted(index, paths.size(), result);
                }
            }
        }
        return new ImportReport(paths.size(), List.copyOf(results));
    }

    public DeleteReport deleteAll() {
        try (DatabaseConnections connections = DatabaseConnections.open(config)) {
            long chunksDeleted = connections.chunks().deleteMany(new Document()).getDeletedCount();
            long documentsDeleted = connections.documents().deleteMany(new Document()).getDeletedCount();
            connections.redis().incr(PREFIX + "index:version");
            return new DeleteReport(documentsDeleted, chunksDeleted);
        }
    }

    public static List<Path> supportedFiles(Path directory) throws IOException {
        try (var files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile)
                    .filter(DocumentService::isSupported)
                    .sorted()
                    .toList();
        }
    }

    private FileImportResult importFile(DatabaseConnections connections, Path input) throws Exception {
        Path path = input.toRealPath();
        byte[] bytes = Files.readAllBytes(path);
        String content = new String(bytes, StandardCharsets.UTF_8);
        String hash = Hashing.sha256(bytes);
        String pathString = path.toString();
        Document current = connections.documents().find(new Document("path", pathString)).first();
        if (content.isBlank()) {
            if (current != null) {
                connections.chunks().deleteMany(new Document("documentId", current.getString("_id")));
                connections.documents().deleteOne(new Document("_id", current.getString("_id")));
                connections.redis().incr(PREFIX + "index:version");
            }
            return new FileImportResult(path, ImportStatus.EMPTY, 0, null);
        }

        String embeddingModel = connections.embeddings().model();
        if (current != null && hash.equals(current.getString("contentHash"))
                && embeddingModel.equals(current.getString("embeddingModel"))
                && current.getInteger("chunkingVersion", -1) == Chunker.VERSION) {
            return new FileImportResult(path, ImportStatus.UNCHANGED, 0, null);
        }

        List<String> textChunks = Chunker.split(content, config.chunkMaxWords(), config.chunkOverlapWords());
        List<List<Double>> vectors = connections.embeddings().embed(textChunks);
        String documentId = current == null
                ? Hashing.sha256(pathString.getBytes(StandardCharsets.UTF_8))
                : current.getString("_id");

        connections.chunks().deleteMany(new Document("documentId", documentId));
        List<Document> chunkDocuments = new ArrayList<>(textChunks.size());
        for (int i = 0; i < textChunks.size(); i++) {
            chunkDocuments.add(new Document("_id", documentId + ":" + hash + ":" + i)
                    .append("documentId", documentId)
                    .append("fileName", path.getFileName().toString())
                    .append("path", pathString)
                    .append("contentHash", hash)
                    .append("embeddingModel", embeddingModel)
                    .append("chunkingVersion", Chunker.VERSION)
                    .append("chunkNumber", i)
                    .append("text", textChunks.get(i))
                    .append("embedding", vectors.get(i)));
        }
        if (!chunkDocuments.isEmpty()) {
            connections.chunks().insertMany(chunkDocuments);
        }

        Document document = new Document("_id", documentId)
                .append("path", pathString)
                .append("fileName", path.getFileName().toString())
                .append("contentHash", hash)
                .append("embeddingModel", embeddingModel)
                .append("chunkingVersion", Chunker.VERSION)
                .append("modifiedAt", Date.from(Files.getLastModifiedTime(path).toInstant()))
                .append("indexedAt", Date.from(Instant.now()))
                .append("content", content)
                .append("chunkCount", textChunks.size());
        connections.documents().replaceOne(
                new Document("_id", documentId),
                document,
                new ReplaceOptions().upsert(true)
        );
        connections.redis().incr(PREFIX + "index:version");
        connections.redis().incrBy(PREFIX + "stats:imported_documents", 1);
        connections.redis().incrBy(PREFIX + "stats:imported_chunks", textChunks.size());
        return new FileImportResult(path, ImportStatus.IMPORTED, textChunks.size(), null);
    }

    private static boolean isSupported(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".txt") || name.endsWith(".md");
    }

    public enum ImportStatus {
        IMPORTED,
        UNCHANGED,
        EMPTY,
        FAILED
    }

    public record FileImportResult(Path path, ImportStatus status, int chunks, String error) {
    }

    public record ImportReport(int filesFound, List<FileImportResult> results) {
        public int imported() {
            return count(ImportStatus.IMPORTED);
        }

        public int unchanged() {
            return count(ImportStatus.UNCHANGED);
        }

        public int empty() {
            return count(ImportStatus.EMPTY);
        }

        public int failed() {
            return count(ImportStatus.FAILED);
        }

        private int count(ImportStatus status) {
            return (int) results.stream().filter(result -> result.status() == status).count();
        }
    }

    public record DeleteReport(long documents, long chunks) {
    }
}
