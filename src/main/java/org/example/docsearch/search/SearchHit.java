package org.example.docsearch.search;

public record SearchHit(
        String fileName,
        String path,
        String documentId,
        String excerpt,
        double score,
        int chunkNumber
) {
}
