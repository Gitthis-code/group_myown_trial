package org.example.docsearch;

import org.example.docsearch.document.Chunker;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkerTest {
    @Test
    void shortTextProducesOneChunkAndBlankTextProducesNone() {
        assertEquals(List.of("ett kort dokument"), Chunker.split("  ett kort dokument  "));
        assertTrue(Chunker.split(" \n ").isEmpty());
    }

    @Test
    void longTextKeepsOverlapBetweenAdjacentChunks() {
        String text = String.join(" ", java.util.Collections.nCopies(500, "word"));
        List<String> chunks = Chunker.split(text);

        assertTrue(chunks.size() > 1);
        String[] first = chunks.get(0).split(" ");
        String[] second = chunks.get(1).split(" ");
        assertEquals(400, first.length);
        assertEquals(first[first.length - 1], second[49]);
    }

    @Test
    void configuredWordLimitAndOverlapAreApplied() {
        assertEquals(List.of("one two three four", "four five six"),
                Chunker.split("one two three four five six", 4, 1));
    }

    @Test
    void chunksEndOnSentenceBoundariesAndOverlapByWholeSentences() {
        String text = "First sentence ends here. Second sentence ends here. Third sentence ends here.";

        assertEquals(
                List.of(
                        "First sentence ends here. Second sentence ends here.",
                        "Second sentence ends here. Third sentence ends here."
                ),
                Chunker.split(text, 8, 4)
        );
    }

    @Test
    void keepsLongPunctuatedSentenceWhole() {
        String sentence = "one two three four five six.";

        assertEquals(List.of(sentence), Chunker.split(sentence, 4, 1));
    }
}
