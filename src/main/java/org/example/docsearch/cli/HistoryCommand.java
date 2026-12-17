package org.example.docsearch.cli;

import org.example.docsearch.App;
import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;

import java.util.List;
import java.util.concurrent.Callable;

@Command(name = "history", description = "Visa de 20 senaste sökningarna.")
public class HistoryCommand implements Callable<Integer> {
    @ParentCommand
    private App app;

    @Override
    public Integer call() {
        List<String> queries = app.searches().history();
        if (queries.isEmpty()) {
            System.out.println("Sökhistoriken är tom.");
        } else {
            for (int i = 0; i < queries.size(); i++) {
                System.out.printf("%d. %s%n", i + 1, queries.get(i));
            }
        }
        return 0;
    }
}
