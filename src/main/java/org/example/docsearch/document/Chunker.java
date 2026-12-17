package org.example.docsearch.document;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Chunker {
    public static final int VERSION = 2;
    static final int DEFAULT_MAX_WORDS = 400;
    static final int DEFAULT_OVERLAP_WORDS = 50;

    private Chunker() {
    }

    public static List<String> split(String text) {
        return split(text, DEFAULT_MAX_WORDS, DEFAULT_OVERLAP_WORDS);
    }

    public static List<String> split(String text, int maxWords, int overlapWords) {
        if (maxWords < 1 || overlapWords < 0 || overlapWords >= maxWords) {
            throw new IllegalArgumentException("Ogiltig chunkstorlek eller överlapp.");
        }
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return List.of();
        }

        List<Sentence> sentences = splitSentences(trimmed);
        if (sentences.size() == 1 && sentences.get(0).words() > maxWords
                && !endsWithSentencePunctuation(sentences.get(0).text())) {
            return splitLongSentence(sentences.get(0).text(), maxWords, overlapWords);
        }
        int start = 0;
        List<String> chunks = new ArrayList<>();
        while (start < sentences.size()) {
            int end = start;
            int wordCount = 0;
            while (end < sentences.size() && wordCount + sentences.get(end).words() <= maxWords) {
                wordCount += sentences.get(end).words();
                end++;
            }
            if (end == start) {
                end++;
            }

            chunks.add(joinSentences(sentences, start, end));
            if (end == sentences.size()) {
                break;
            }

            int nextStart = end;
            int overlap = 0;
            while (nextStart > start + 1) {
                int previousSentenceWords = sentences.get(nextStart - 1).words();
                if (overlap + previousSentenceWords > overlapWords) {
                    break;
                }
                nextStart--;
                overlap += previousSentenceWords;
            }
            start = Math.max(start + 1, nextStart);
        }
        return chunks;
    }

    private static List<Sentence> splitSentences(String text) {
        BreakIterator sentenceIterator = BreakIterator.getSentenceInstance(Locale.forLanguageTag("sv"));
        sentenceIterator.setText(text);
        List<Sentence> sentences = new ArrayList<>();
        int start = sentenceIterator.first();
        for (int end = sentenceIterator.next(); end != BreakIterator.DONE;
             start = end, end = sentenceIterator.next()) {
            String sentence = text.substring(start, end).trim();
            if (!sentence.isEmpty()) {
                sentences.add(new Sentence(sentence, sentence.split("\\s+").length));
            }
        }
        return sentences;
    }

    private static boolean endsWithSentencePunctuation(String text) {
        int index = text.length() - 1;
        while (index >= 0 && isClosingPunctuation(text.charAt(index))) {
            index--;
        }
        if (index < 0) {
            return false;
        }
        char last = text.charAt(index);
        return last == '.' || last == '!' || last == '?' || last == '\u3002'
                || last == '\uff01' || last == '\uff1f';
    }

    private static boolean isClosingPunctuation(char character) {
        return character == '"' || character == '\'' || character == ')' || character == ']'
                || character == '}' || character == '\u2019' || character == '\u201d';
    }

    private static List<String> splitLongSentence(String sentence, int maxWords, int overlapWords) {
        String[] words = sentence.split("\\s+");
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < words.length) {
            int end = Math.min(start + maxWords, words.length);
            chunks.add(String.join(" ", java.util.Arrays.copyOfRange(words, start, end)));
            if (end == words.length) {
                break;
            }
            start = end - overlapWords;
        }
        return chunks;
    }

    private static String joinSentences(List<Sentence> sentences, int start, int end) {
        List<String> parts = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            parts.add(sentences.get(i).text());
        }
        return String.join(" ", parts);
    }

    private record Sentence(String text, int words) {
    }
}
