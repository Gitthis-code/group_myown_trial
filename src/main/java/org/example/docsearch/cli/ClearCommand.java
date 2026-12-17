package org.example.docsearch.cli;

import org.example.docsearch.App;
import org.example.docsearch.document.DocumentService;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;

import java.util.concurrent.Callable;

@Command(name = "clear", aliases = "delete-all", description = "Ta bort alla dokument och chunks ur MongoDB.")
public class ClearCommand implements Callable<Integer> {
    @ParentCommand
    private App app;

    @Option(names = "--yes", description = "Bekräfta borttagning av alla dokument och chunks.")
    private boolean confirmed;

    @Override
    public Integer call() {
        if (!confirmed) {
            System.out.println("Inget togs bort. Kör 'clear --yes' för att bekräfta.");
            return 0;
        }
        DocumentService.DeleteReport report = app.documents().deleteAll();
        System.out.printf("Borttagning klar: %d dokument och %d chunks.%n",
                report.documents(), report.chunks());
        return 0;
    }
}
