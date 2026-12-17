package org.example.docsearch;

import org.example.docsearch.document.DocumentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImportDirectoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void findsTextAndMarkdownFilesRecursivelyAndIgnoresOtherFormats() throws Exception {
        Path nested = Files.createDirectories(temporaryDirectory.resolve("nested"));
        Path markdown = Files.createFile(temporaryDirectory.resolve("readme.MD"));
        Path text = Files.createFile(nested.resolve("notes.txt"));
        Files.createFile(nested.resolve("scan.pdf"));

        List<Path> found = DocumentService.supportedFiles(temporaryDirectory);

        assertEquals(List.of(markdown, text).stream().sorted().toList(), found);
    }
}
