package org.example.docsearch.cli;

import org.example.docsearch.App;
import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;

import java.util.Map;
import java.util.concurrent.Callable;

@Command(name = "stats", description = "Visa Redis-räknare för import och sökning.")
public class StatsCommand implements Callable<Integer> {
    @ParentCommand
    private App app;

    @Override
    public Integer call() {
        Map<String, String> metrics = app.searches().statistics();
        System.out.println("Redis-statistik:");
        for (Map.Entry<String, String> metric : metrics.entrySet()) {
            System.out.printf("  %-24s %s%n", metric.getKey(), metric.getValue());
        }
        return 0;
    }
}
