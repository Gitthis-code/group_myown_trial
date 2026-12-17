package org.example.docsearch.cli;

import org.example.docsearch.App;
import org.slf4j.ILoggerFactory;
import org.slf4j.LoggerFactory;
import org.slf4j.helpers.NOPLoggerFactory;

public final class StartupChecks {
    private StartupChecks() {
    }

    public static void checkSlf4j() {
        System.setProperty("org.slf4j.simpleLogger.defaultLogLevel",
                System.getProperty("org.slf4j.simpleLogger.defaultLogLevel", "warn"));
        ILoggerFactory factory = LoggerFactory.getILoggerFactory();
        if (factory instanceof NOPLoggerFactory) {
            throw new IllegalStateException("Ingen SLF4J-provider hittades på classpath.");
        }
        LoggerFactory.getLogger(App.class);
        System.out.println("SLF4J-kontroll: OK (" + factory.getClass().getSimpleName() + ")");
    }
}
