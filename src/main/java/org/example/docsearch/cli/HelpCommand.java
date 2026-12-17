package org.example.docsearch.cli;

import picocli.CommandLine.Command;

import java.util.concurrent.Callable;

@Command(name = "help", description = "Visa alla kommandon i formatet kommando <input> - \"beskrivning\".")
public class HelpCommand implements Callable<Integer> {
    @Override
    public Integer call() {
        printCommands();
        return 0;
    }

    public static void printCommands() {
        System.out.println("Kommandon:");
        System.out.println("  import <sökväg> - Importera en fil eller alla .txt/.md-filer i en mapp.");
        System.out.println("  search <fråga> [--mode fulltext|vector] [--limit antal] - "
                + "Sök efter ord eller betydelse i de importerade dokumenten.");
        System.out.println("  history - Visa de senaste sökningarna.");
        System.out.println("  stats - Visa import-, sök- och cache-statistik.");
        System.out.println("  clear --yes - Ta bort alla dokument och chunks ur MongoDB.");
        System.out.println("  help - Visa kommandolistan.");
        System.out.println("  exit - Avsluta programmet.");
    }
}
