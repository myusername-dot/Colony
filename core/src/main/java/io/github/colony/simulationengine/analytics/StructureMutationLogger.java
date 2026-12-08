package io.github.colony.simulationengine.analytics;

import io.github.colony.organism.genome.RuleMutator;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Лог структурных мутаций правил (plain text).
 * <p>
 * Файл: {@code <outputDir>/structure_mutations.log}. Перезаписывается
 * при {@link #init(Path)} (т.е. при старте симуляции).
 * <p>
 * Формат строки (пример):
 * <pre>
 * uuid SUBSTITUTE pos=5 'F' -> 'X' | before="F[+XL][-XL]" | after="X[+XL][-XL]"
 * uuid INSERT (bracket) pos=3 | before="..." | after="..."
 * uuid DELETE (symbol) pos=2 'X' | before="..." | after="..."
 * </pre>
 * {@code uuid} — это {@code uuid} РОДИТЕЛЬСКОГО генома (источник события).
 * {@code after} — правило ПОСЛЕ cleanupBrackets. {@code before} — исходное.
 * <p>
 * Никаких {@code [CLEANUP]}, {@code side=}, {@code anchorPos=} — не логируем.
 * Счётчика нет — идентификация по uuid.
 * <p>
 * Если {@link #init} не вызывался — {@link #log} тихо no-op.
 */
public final class StructureMutationLogger {

    private static PrintWriter writer;
    private static final Object LOCK = new Object();

    private StructureMutationLogger() {}

    /**
     * Открыть (перезаписать) файл лога.
     * Вызывается из конструктора {@link AnalyticsLogger}.
     */
    public static void init(Path outputDir) {
        try {
            Files.createDirectories(outputDir);
            Path file = outputDir.resolve("structure_mutations.log");
            synchronized (LOCK) {
                if (writer != null) writer.close();
                writer = new PrintWriter(new FileWriter(file.toFile(), false), true);
            }
        } catch (IOException e) {
            System.err.println("StructureMutationLogger: " + e.getMessage());
        }
    }

    /** Записать одно событие rule-мутации. */
    public static void log(String uuid, RuleMutator.MutationResult r) {
        synchronized (LOCK) {
            if (writer == null) return;

            StringBuilder sb = new StringBuilder();
            sb.append(uuid).append(" [").append(r.isRoot ? "root" : "aerial").append("] ").append(r.type);
            if (r.subtype != null) sb.append(" (").append(r.subtype).append(")");
            sb.append(" pos=").append(r.pos);
            if (r.oldChar != 0 && r.newChar != 0) {
                sb.append(" '").append(r.oldChar).append("' -> '").append(r.newChar).append("'");
            } else if (r.oldChar != 0) {
                sb.append(" '").append(r.oldChar).append("'");
            } else if (r.newChar != 0) {
                sb.append(" '").append(r.newChar).append("'");
            }
            sb.append(" | before=\"").append(r.before).append("\"");
            sb.append(" | after=\"").append(r.after).append("\"");
            writer.println(sb);
        }
    }

    public static void close() {
        synchronized (LOCK) {
            if (writer != null) {
                writer.close();
                writer = null;
            }
        }
    }
}
