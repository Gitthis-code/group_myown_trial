package org.example.docsearch;

import org.example.docsearch.cli.ClearCommand;
import org.example.docsearch.cli.HelpCommand;
import org.example.docsearch.cli.HistoryCommand;
import org.example.docsearch.cli.ImportCommand;
import org.example.docsearch.cli.InteractiveShell;
import org.example.docsearch.cli.SearchCommand;
import org.example.docsearch.cli.StartupChecks;
import org.example.docsearch.cli.StatsCommand;
import org.example.docsearch.config.Config;
import org.example.docsearch.document.DocumentService;
import org.example.docsearch.search.SearchService;
import picocli.CommandLine;
import picocli.CommandLine.Command;

import java.io.IOException;
import java.util.concurrent.Callable;

@Command(
        name = "docsearch",
        description = "Lokal dokumentimport och fulltext-/vektorsökning.",
        mixinStandardHelpOptions = true,
        version = "docsearch 1.0.0",
        subcommands = {
                ImportCommand.class,
                SearchCommand.class,
                HistoryCommand.class,
                StatsCommand.class,
                ClearCommand.class,
                HelpCommand.class
        }
)
public class App implements Callable<Integer> {
    private final DocumentService documents;
    private final SearchService searches;

    public App() throws IOException {
        Config config = Config.load();
        this.documents = new DocumentService(config);
        this.searches = new SearchService(config);
    }

    public static void main(String[] args) {
        CommandLine cli;
        try {
            StartupChecks.checkSlf4j();
            cli = new CommandLine(new App());
        } catch (Exception e) {
            System.err.println("Uppstartscheck misslyckades: " + e.getMessage());
            System.exit(2);
            return;
        }
        cli.setExecutionExceptionHandler((exception, commandLine, parseResult) -> {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            commandLine.getErr().println("Fel: " + cause.getMessage());
            return 1;
        });
        if (args.length == 0) {
            new InteractiveShell(cli).run();
            return;
        }
        int exitCode = cli.execute(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    public DocumentService documents() {
        return documents;
    }

    public SearchService searches() {
        return searches;
    }

    @Override
    public Integer call() {
        HelpCommand.printCommands();
        return 0;
    }
}
