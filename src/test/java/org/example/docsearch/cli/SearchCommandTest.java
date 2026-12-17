package org.example.docsearch.cli;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SearchCommandTest {
    @Test
    void positionalModeIsNotIncludedInTheSearchQuery() {
        SearchCommand.ParsedSearch search = SearchCommand.parseQuery(
                List.of("mode", "vector", "how", "does", "this", "work"),
                "fulltext"
        );

        assertEquals("vector", search.mode());
        assertEquals("how does this work", search.query());
    }

    @Test
    void optionModeKeepsAllPositionalTermsAsTheQuery() {
        SearchCommand.ParsedSearch search = SearchCommand.parseQuery(
                List.of("mode", "is", "part", "of", "the", "question"),
                "vector"
        );

        assertEquals("vector", search.mode());
        assertEquals("mode is part of the question", search.query());
    }

    @Test
    void positionalModeRequiresAQueryAndSearchModeMustBeValid() {
        assertThrows(IllegalArgumentException.class,
                () -> SearchCommand.parseQuery(List.of("mode", "vector"), "fulltext"));
        assertThrows(IllegalArgumentException.class,
                () -> SearchCommand.parseQuery(List.of("some query"), "other"));
    }
}
