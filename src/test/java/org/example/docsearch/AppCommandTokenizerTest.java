package org.example.docsearch;

import org.example.docsearch.cli.InteractiveShell;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AppCommandTokenizerTest {
    @Test
    void preservesQuotedQueriesAndWindowsPaths() {
        assertArrayEquals(
                new String[]{"search", "--mode", "vector", "two words"},
                InteractiveShell.tokenize("search --mode vector \"two words\"")
        );
        assertArrayEquals(
                new String[]{"import", "C:\\My Docs\\notes.md"},
                InteractiveShell.tokenize("import \"C:\\My Docs\\notes.md\"")
        );
    }

    @Test
    void rejectsUnclosedQuotes() {
        assertThrows(IllegalArgumentException.class,
                () -> InteractiveShell.tokenize("search \"unfinished"));
    }
}
