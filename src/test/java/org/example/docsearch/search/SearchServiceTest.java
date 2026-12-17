package org.example.docsearch.search;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SearchServiceTest {
    @Test
    void excerptReturnsWholeMatchingSentenceEvenWhenItExceedsTargetLength() {
        String text = "An earlier sentence. The matching sentence has enough details to exceed the limit. A final sentence.";

        assertEquals(
                "…The matching sentence has enough details to exceed the limit.…",
                SearchService.excerpt(text, "matching", 30)
        );
    }

    @Test
    void excerptIncludesAdjacentWholeSentencesWhenTheyFit() {
        assertEquals(
                "First sentence. Second sentence.",
                SearchService.excerpt("First sentence. Second sentence.", "First", 40)
        );
    }
}
