package org.example.docsearch.infrastructure;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import org.example.docsearch.config.Config;
import org.bson.Document;
import redis.clients.jedis.Jedis;

public record DatabaseConnections(
        MongoClient mongoClient,
        Jedis redis,
        MongoCollection<Document> documents,
        MongoCollection<Document> chunks,
        EmbeddingClient embeddings
) implements AutoCloseable {
    public static DatabaseConnections open(Config config) {
        MongoClient mongoClient = MongoClients.create(config.mongoUri());
        Jedis redis = new Jedis(config.redisHost(), config.redisPort());
        try {
            redis.ping();
            MongoDatabase database = mongoClient.getDatabase(config.mongoDatabase());
            MongoCollection<Document> documents = database.getCollection("documents");
            MongoCollection<Document> chunks = database.getCollection("chunks");
            documents.createIndex(Indexes.ascending("path"), new IndexOptions().unique(true));
            ensureTextIndex(chunks);
            chunks.createIndex(Indexes.ascending("documentId", "contentHash"));
            return new DatabaseConnections(
                    mongoClient,
                    redis,
                    documents,
                    chunks,
                    new EmbeddingClient(config.ollamaUrl(), config.embeddingModel())
            );
        } catch (RuntimeException e) {
            redis.close();
            mongoClient.close();
            throw e;
        }
    }

    private static void ensureTextIndex(MongoCollection<Document> chunks) {
        for (Document index : chunks.listIndexes()) {
            Document key = index.get("key", Document.class);
            if (key == null || !key.containsKey("_fts")) {
                continue;
            }
            Document weights = index.get("weights", Document.class);
            if (weights != null && weights.containsKey("text")) {
                return;
            }
            throw new IllegalStateException(
                    "MongoDB har redan ett textindex på chunks, men det omfattar inte fältet 'text'."
            );
        }
        chunks.createIndex(
                Indexes.text("text"),
                new IndexOptions().name("chunks_text").defaultLanguage("swedish")
        );
    }

    @Override
    public void close() {
        redis.close();
        mongoClient.close();
    }
}
