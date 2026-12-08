package io.github.colony.simulationengine.analytics;

import io.github.colony.annotation.Tracked;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Tree;
import io.github.colony.organism.genome.EpigeneticChromosome;
import io.github.colony.organism.genome.StructuralChromosome;
import io.github.colony.simulationengine.SimulationEngine;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Stream;

public class AnalyticsLogger {

    /** Список MUTATING-полей, собранный через рефлексию один раз. */
    private static final List<Field> MUTATING_FIELDS = collectTrackedFields();

    private final SimulationEngine sim;
    private final WorldSettings settings;
    private final Path outputDir;
    private final int intervalTicks;
    private final Path summaryFile;

    public AnalyticsLogger(SimulationEngine sim, WorldSettings settings,
                           String outputDir, int intervalTicks) {
        this.sim = sim;
        this.settings = settings;
        this.outputDir = Paths.get(outputDir);
        this.intervalTicks = intervalTicks;
        try {
            Files.createDirectories(this.outputDir);
        } catch (IOException e) {
            System.err.println("AnalyticsLogger: " + e.getMessage());
        }
        deleteCsvFiles();
        this.summaryFile = this.outputDir.resolve("summary.csv");
        StructureMutationLogger.init(this.outputDir);
    }

    private void deleteCsvFiles() {
        if (!Files.isDirectory(outputDir)) {
            throw new IllegalArgumentException("Указанный путь не является директорией: " + outputDir);
        }

        try (Stream<Path> files = Files.list(outputDir)) {
            files.filter(Files::isRegularFile)
                .filter(path -> {
                    String fileName = path.getFileName().toString();
                    // Условие: файл начинается с "full_" и заканчивается на ".csv"
                    // ИЛИ файл называется "summary.csv"
                    return (fileName.startsWith("full_") && fileName.endsWith(".csv"))
                        || fileName.equals("summary.csv");
                })
                .forEach(path -> {
                    try {
                        Files.delete(path);
                        System.out.println("Удален файл: " + path.getFileName());
                    } catch (IOException e) {
                        System.err.println("Не удалось удалить файл " + path + ": " + e.getMessage());
                    }
                });
        } catch (IOException e) {
            System.err.println("Ошибка при удалении файлов: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static List<Field> collectTrackedFields() {
        List<Field> fields = new ArrayList<>();
        collectTrackedFrom(EpigeneticChromosome.class, fields);
        collectTrackedFrom(StructuralChromosome.class, fields);
        fields.sort(Comparator.comparing(AnalyticsLogger::columnName));
        return fields;
    }

    private static void collectTrackedFrom(Class<?> clazz, List<Field> out) {
        for (Field f : clazz.getDeclaredFields()) {
            if (!f.isAnnotationPresent(Tracked.class)) continue;

            // Defensive: мета-тест должен ловить это до прода, но если как-то проскочило —
            // лучше громко предупредить и не тащить мусор в CSV.
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) {
                System.err.println("@Tracked ignored: " + clazz.getSimpleName() + "."
                    + f.getName() + " is static/final");
                continue;
            }
            Class<?> t = f.getType();
            if (t != float.class && t != int.class) {
                System.err.println("@Tracked ignored: " + clazz.getSimpleName() + "."
                    + f.getName() + " has type " + t.getSimpleName() + " (only float/int)");
                continue;
            }
            f.setAccessible(true);
            out.add(f);
        }
    }

    /** Префикс struct-полей, чтобы избежать коллизий с эпи-полями. */
    private static String columnName(Field f) {
        if (f.getDeclaringClass() == StructuralChromosome.class) {
            return "struct_" + f.getName();
        }
        return f.getName();
    }

    /** Прочитать поле из правильной хромосомы дерева. */
    private static Object readField(Tree t, Field f) throws IllegalAccessException {
        Object target = (f.getDeclaringClass() == StructuralChromosome.class)
            ? t.genome.structure
            : t.genome.epigenetics;
        return f.get(target);
    }

    public void maybeLog(long totalTicks) {
        if (totalTicks % intervalTicks != 0) return;
        try {
            writeFull(totalTicks);
            writeSummary(totalTicks);
        } catch (IOException e) {
            System.err.println("AnalyticsLogger: ошибка на тике " + totalTicks + ": " + e.getMessage());
        }
    }

    // ================= SUMMARY =================

    private void writeSummary(long tick) throws IOException {
        List<Tree> trees = sim.getTrees();
        boolean writeHeader = !Files.exists(summaryFile);

        try (BufferedWriter w = new BufferedWriter(new FileWriter(summaryFile.toFile(), true))) {
            if (writeHeader) {
                w.write(buildSummaryHeader());
                w.newLine();
            }
            w.write(buildSummaryRow(tick, trees));
            w.newLine();
        }
    }

    private String buildSummaryHeader() {
        StringBuilder sb = new StringBuilder();
        sb.append("tick,population,seeds");
        for (Field f : MUTATING_FIELDS) {
            sb.append(",").append(columnName(f)).append("_avg");
            sb.append(",").append(columnName(f)).append("_std");
            sb.append(",").append(columnName(f)).append("_min");
            sb.append(",").append(columnName(f)).append("_max");
        }
        sb.append(",dominant_uuid,dominant_count");
        return sb.toString();
    }

    private String buildSummaryRow(long tick, List<Tree> trees) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append(tick).append(",").append(trees.size()).append(",").append(sim.getSeeds().size());

        if (trees.isEmpty()) {
            for (int i = 0; i < MUTATING_FIELDS.size(); i++) sb.append(",0,0,0,0");
            sb.append(",-,0");
            return sb.toString();
        }

        for (Field f : MUTATING_FIELDS) {
            appendStats(sb, trees, f);
        }

        // Dominant genome
        Map<String, Integer> counts = new HashMap<>();
        for (Tree t : trees) counts.merge(t.genome.uuid, 1, Integer::sum);
        Map.Entry<String, Integer> dominant = counts.entrySet().stream()
            .max(Map.Entry.comparingByValue()).orElse(null);
        if (dominant != null) {
            sb.append(",").append(dominant.getKey()).append(",").append(dominant.getValue());
        } else {
            sb.append(",-,0");
        }
        return sb.toString();
    }

    private void appendStats(StringBuilder sb, List<Tree> trees, Field field) throws IOException {
        float sum = 0f, sumSq = 0f, min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        try {
            for (Tree t : trees) {
                Object v = readField(t, field);
                float fv = (v instanceof Integer) ? (Integer) v : (Float) v;
                sum += fv;
                sumSq += fv * fv;
                if (fv < min) min = fv;
                if (fv > max) max = fv;
            }
        } catch (IllegalAccessException e) {
            throw new IOException("Не удалось прочитать поле " + field.getName(), e);
        }
        int n = trees.size();
        float avg = sum / n;
        float std = (float) Math.sqrt(Math.max(0, sumSq / n - avg * avg));
        sb.append(",").append(formatFloat(avg))
            .append(",").append(formatFloat(std))
            .append(",").append(formatFloat(min))
            .append(",").append(formatFloat(max));
    }

    private String formatFloat(float f) {
        return String.format(Locale.ROOT, "%.3f", f);
    }

    // ================= FULL =================

    private void writeFull(long tick) throws IOException {
        Path file = outputDir.resolve("full_" + tick + ".csv");
        List<Tree> trees = sim.getTrees();

        try (BufferedWriter w = new BufferedWriter(new FileWriter(file.toFile()))) {
            // Header
            w.write("tree_index,uuid,parent_uuid,age,nodes,leaves,energy,water,minerals");
            for (Field f : MUTATING_FIELDS) {
                w.write(",");
                w.write(columnName(f));
            }
            w.newLine();

            // Rows
            for (int i = 0; i < trees.size(); i++) {
                Tree t = trees.get(i);
                StringBuilder sb = new StringBuilder();
                sb.append(i).append(",")
                    .append(t.genome.uuid).append(",")
                    .append(t.genome.parentUuid == null ? "-" : t.genome.parentUuid).append(",")
                    .append(t.age).append(",")
                    .append(t.allNodes.size()).append(",")
                    .append(t.leaves.size()).append(",")
                    .append(formatFloat(t.pool.energy)).append(",")
                    .append(formatFloat(t.pool.water)).append(",")
                    .append(formatFloat(t.pool.minerals));
                try {
                    for (Field f : MUTATING_FIELDS) {
                        Object v = readField(t, f);
                        sb.append(",");
                        if (v instanceof Integer) {
                            sb.append((int) (Integer) v);
                        } else {
                            sb.append(formatFloat((Float) v));
                        }
                    }
                } catch (IllegalAccessException e) {
                    throw new IOException("Не удалось прочитать поле на тике " + tick, e);
                }
                w.write(sb.toString());
                w.newLine();
            }
        }
    }
}
