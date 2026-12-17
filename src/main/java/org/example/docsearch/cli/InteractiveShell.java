package org.example.docsearch.cli;

import picocli.CommandLine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

public final class InteractiveShell {
    private final CommandLine commandLine;

    public InteractiveShell(CommandLine commandLine) {
        this.commandLine = commandLine;
    }

    public void run() {
        System.out.println("Lokal dokumentsökning. Skriv 'help' för hjälp eller 'exit' för att avsluta.");
        try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in))) {
            while (true) {
                System.out.print("docsearch> ");
                System.out.flush();
                String line = input.readLine();
                if (line == null) {
                    break;
                }
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (trimmed.equalsIgnoreCase("exit") || trimmed.equalsIgnoreCase("quit")) {
                    break;
                }
                try {
                    String[] command = tokenize(trimmed);
                    if (command.length == 1 && command[0].equalsIgnoreCase("help")) {
                        commandLine.execute("help");
                    } else if (command.length > 0) {
                        commandLine.execute(command);
                    }
                } catch (IllegalArgumentException e) {
                    System.err.println("Fel: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("Fel vid läsning från terminalen: " + e.getMessage());
        }
        System.out.println("Avslutar.");
    }

    public static String[] tokenize(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        char quote = 0;
        boolean tokenStarted = false;
        for (int i = 0; i < line.length(); i++) {
            char current = line.charAt(i);
            if (current == '\\' && i + 1 < line.length()
                    && (Character.isWhitespace(line.charAt(i + 1))
                    || line.charAt(i + 1) == '"' || line.charAt(i + 1) == '\''
                    || line.charAt(i + 1) == '\\')) {
                token.append(line.charAt(++i));
                tokenStarted = true;
            } else if (quote != 0) {
                if (current == quote) {
                    quote = 0;
                } else {
                    token.append(current);
                }
                tokenStarted = true;
            } else if (current == '"' || current == '\'') {
                quote = current;
                tokenStarted = true;
            } else if (Character.isWhitespace(current)) {
                if (tokenStarted) {
                    tokens.add(token.toString());
                    token.setLength(0);
                    tokenStarted = false;
                }
            } else {
                token.append(current);
                tokenStarted = true;
            }
        }
        if (quote != 0) {
            throw new IllegalArgumentException("Citattecken saknar avslutande tecken.");
        }
        if (tokenStarted) {
            tokens.add(token.toString());
        }
        return tokens.toArray(String[]::new);
    }
}
