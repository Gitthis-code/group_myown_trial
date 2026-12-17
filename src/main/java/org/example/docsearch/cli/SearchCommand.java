package org.example.docsearch.cli;

import org.example.docsearch.App;
import org.example.docsearch.search.SearchHit;
import org.example.docsearch.search.SearchService;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Parameters;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;

@Command(name = "search", description = "Sök i dokument med fulltext eller semantiska vektorer.")
public class SearchCommand implements Callable<Integer> {
    @ParentCommand
    private App app;

    @Parameters(index = "0", arity = "1..*", paramLabel = "FRÅGA", description = "Sökord eller fras.")
    private List<String> queryParts;

    @Option(names = {"-m", "--mode"}, defaultValue = "fulltext", description = "fulltext eller vector.")
    private String mode;

    @Option(names = {"-n", "--limit"}, defaultValue = "5", description = "Maximalt antal träffar.")
    private int limit;

    @Override
    public Integer call() throws Exception {
        ParsedSearch parsed = parseQuery(queryParts, mode);
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("--limit måste vara mellan 1 och 100.");
        }

        SearchService.SearchResponse response = app.searches().search(parsed.query(), parsed.mode(), limit);
        System.out.printf("Sökning (%s), källa: %s — %d träffar%n",
                parsed.mode(), response.source(), response.hits().size());
        printHits(response.hits());
        return 0;
    }

    static ParsedSearch parseQuery(List<String> queryParts, String selectedMode) {
        List<String> terms = new ArrayList<>(queryParts);
        String normalizedMode = selectedMode.toLowerCase(Locale.ROOT);
        if (terms.size() > 1 && terms.get(0).equalsIgnoreCase("mode")
                && isSupportedMode(terms.get(1))) {
            normalizedMode = terms.remove(1).toLowerCase(Locale.ROOT);
            terms.remove(0);
        }
        if (!normalizedMode.equals("fulltext") && !normalizedMode.equals("vector")) {
            throw new IllegalArgumentException("Sökläget måste vara fulltext eller vector.");
        }

        String query = String.join(" ", terms).trim();
        if (query.isBlank()) {
            throw new IllegalArgumentException("Sökfrågan får inte vara tom.");
        }
        return new ParsedSearch(query, normalizedMode);
    }

    private static boolean isSupportedMode(String value) {
        return value.equalsIgnoreCase("fulltext") || value.equalsIgnoreCase("vector");
    }

    record ParsedSearch(String query, String mode) {
    }

    private static void printHits(List<SearchHit> hits) {
        if (hits.isEmpty()) {
            System.out.println("Inga träffar.");
            return;
        }
        for (int i = 0; i < hits.size(); i++) {
            SearchHit hit = hits.get(i);
            System.out.printf("%n%d. %s — poäng %.4f%n   %s [chunk %d]%n   %s%n",
                    i + 1, hit.fileName(), hit.score(), hit.path(), hit.chunkNumber(), hit.excerpt());
        }
    }
}
