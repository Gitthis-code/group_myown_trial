package org.example.docsearch.document;

import java.nio.file.Path;

public interface ImportProgressListener {
    void onFileStarted(int index, int total, Path path);

    void onFileCompleted(int index, int total, DocumentService.FileImportResult result);
}
