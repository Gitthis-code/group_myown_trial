package org.example.docsearch.cli;

import org.example.docsearch.App;
import org.example.docsearch.document.DocumentService;
import org.example.docsearch.document.ImportProgressListener;
import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Parameters;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@Command(name = "import", description = "Importera en fil eller sök rekursivt i en katalog efter .txt/.md.")
public class ImportCommand implements Callable<Integer> {
    @ParentCommand
    private App app;

    @Parameters(index = "0", paramLabel = "SÖKVÄG", description = "En fil eller mapp; mappar genomsöks rekursivt.")
    private Path input;

    @Override
    public Integer call() throws Exception {
        System.out.println("Startar import: " + input);
        System.out.flush();
        DocumentService.ImportReport report = app.documents().importPath(input, new ImportProgressListener() {
            @Override
            public void onFileStarted(int index, int total, Path path) {
                if (index == 1 && Files.isDirectory(input)) {
                    System.out.printf("Hittade %d .txt/.md-filer i mappen.%n", total);
                }
                System.out.printf("[%d/%d] Bearbetar: %s%n", index, total, path);
                System.out.flush();
            }

            @Override
            public void onFileCompleted(int index, int total, DocumentService.FileImportResult result) {
                switch (result.status()) {
                    case IMPORTED -> System.out.printf("[%d/%d] Importerad (%d chunks): %s%n",
                            index, total, result.chunks(), result.path());
                    case UNCHANGED -> System.out.printf("[%d/%d] Oförändrad, hoppade över: %s%n",
                            index, total, result.path());
                    case EMPTY -> System.out.printf("[%d/%d] Tom fil, hoppade över: %s%n",
                            index, total, result.path());
                    case FAILED -> System.err.printf("[%d/%d] Kunde inte importera %s: %s%n",
                            index, total, result.path(), result.error());
                }
                System.out.flush();
                System.err.flush();
            }
        });
        System.out.printf("Klart: %d importerade, %d oförändrade, %d tomma, %d fel.%n",
                report.imported(), report.unchanged(), report.empty(), report.failed());
        if (report.filesFound() == 0) {
            System.out.println("Inga .txt- eller .md-filer hittades i sökvägen.");
        }
        return report.failed() == 0 ? 0 : 1;
    }
}
