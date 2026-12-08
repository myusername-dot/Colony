// src/test/java/io/github/colony/simulationengine/analytics/AnalyticsLoggerTest.java
package io.github.colony.simulationengine.analytics;

import io.github.colony.annotation.Tracked;
import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.EpigeneticChromosome;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.genome.StructuralChromosome;
import io.github.colony.organism.tree.ResourcePool;
import io.github.colony.organism.tree.Tree;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyticsLoggerTest {

    @TempDir
    Path tmp;

    // ВАЖНО: AnalyticsLogger в конструкторе открывает structure_mutations.log.
    // На Windows @TempDir cleanup не удалит директорию, пока writer открыт.
    // @AfterEach выполняется ДО cleanup → успеваем закрыть.
    @AfterEach
    void closeMutationLogger() {
        StructureMutationLogger.close();
    }

    // ================= reflection helpers =================

    @SuppressWarnings("unchecked")
    private static List<Field> mutatingFields() throws Exception {
        Field f = AnalyticsLogger.class.getDeclaredField("MUTATING_FIELDS");
        f.setAccessible(true);
        return (List<Field>) f.get(null);
    }

    private static String columnName(Field field) throws Exception {
        Method m = AnalyticsLogger.class.getDeclaredMethod("columnName", Field.class);
        m.setAccessible(true);
        return (String) m.invoke(null, field);
    }

    private static Object readField(Tree tree, Field field) throws Exception {
        Method m = AnalyticsLogger.class.getDeclaredMethod("readField", Tree.class, Field.class);
        m.setAccessible(true);
        return m.invoke(null, tree, field);
    }

    /**
     * appendStats — instance-метод. Тестируем на «пустом» logger'е:
     * sim = null (не используется внутри), settings = fresh.
     */
    private static String appendStats(AnalyticsLogger logger, List<Tree> trees, Field field)
        throws Exception {
        Method m = AnalyticsLogger.class.getDeclaredMethod(
            "appendStats", StringBuilder.class, List.class, Field.class);
        m.setAccessible(true);
        StringBuilder sb = new StringBuilder();
        m.invoke(logger, sb, trees, field);
        return sb.toString();
    }

    private AnalyticsLogger newLogger() {
        return new AnalyticsLogger(null, new WorldSettings(), tmp.toString(), 10_000);
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Tree treeWithField(Field f, Object value) throws Exception {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        EnvironmentTile tile = world.getTile(0, 0);
        tile.isSoil = true;
        Tree t = new Tree(Genome.defaultGenome(), 0, 0, tile, world,
            new ResourcePool(0, 0, 0), new RandomSource(42L));
        Object target = (f.getDeclaringClass() == StructuralChromosome.class)
            ? t.genome.structure : t.genome.epigenetics;
        f.set(target, value);
        return t;
    }

    // ================= columnName =================

    @Test
    void columnName_epigenetic_noPrefix() throws Exception {
        Field f = field(EpigeneticChromosome.class, "leafMaxAge");
        assertThat(columnName(f)).isEqualTo("leafMaxAge");
    }

    @Test
    void columnName_structural_hasPrefix() throws Exception {
        Field f = field(StructuralChromosome.class, "weightF");
        assertThat(columnName(f)).isEqualTo("struct_weightF");
    }

    // ================= MUTATING_FIELDS =================

    @Test
    void mutatingFields_matchesAllTrackedFields() throws Exception {
        List<Field> expected = new ArrayList<>();
        for (Field f : EpigeneticChromosome.class.getDeclaredFields()) {
            if (f.isAnnotationPresent(Tracked.class)) expected.add(f);
        }
        for (Field f : StructuralChromosome.class.getDeclaredFields()) {
            if (f.isAnnotationPresent(Tracked.class)) expected.add(f);
        }
        assertThat(mutatingFields()).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void mutatingFields_sortedByColumnName() throws Exception {
        List<Field> fields = mutatingFields();
        List<String> names = new ArrayList<>();
        for (Field f : fields) names.add(columnName(f));
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(String::compareTo);
        assertThat(names).isEqualTo(sorted);
    }

    // ================= readField =================

    @Test
    void readField_epigenetic_readsFromEpigenetics() throws Exception {
        Field f = field(EpigeneticChromosome.class, "leafMaxAge");
        Tree tree = treeWithField(f, 999);
        assertThat(readField(tree, f)).isEqualTo(999);
    }

    @Test
    void readField_structural_readsFromStructure() throws Exception {
        Field f = field(StructuralChromosome.class, "weightF");
        Tree tree = treeWithField(f, 8.5f);
        assertThat(readField(tree, f)).isEqualTo(8.5f);
    }

    // ================= appendStats =================

    @Test
    void appendStats_computesAvgMinMax() throws Exception {
        Field f = field(EpigeneticChromosome.class, "leafMaxAge");
        Tree t1 = treeWithField(f, 100);
        Tree t2 = treeWithField(f, 200);
        Tree t3 = treeWithField(f, 300);

        List<Tree> trees = new ArrayList<>();
        trees.add(t1);
        trees.add(t2);
        trees.add(t3);
        String result = appendStats(newLogger(), trees, f);

        assertThat(result).startsWith(",");
        assertThat(result).contains("200.000", "100.000", "300.000");
        // std = sqrt((10000 + 0 + 10000)/3) ≈ 81.65
        assertThat(result).contains("81.6");
    }

    @Test
    void appendStats_singleValue_zeroStd() throws Exception {
        Field f = field(EpigeneticChromosome.class, "leafMaxAge");
        Tree t = treeWithField(f, 42);

        List<Tree> trees = new ArrayList<>();
        trees.add(t);

        String result = appendStats(newLogger(), trees, f);

        assertThat(result).isEqualTo(",42.000,0.000,42.000,42.000");
    }

    @Test
    void appendStats_floatField() throws Exception {
        Field f = field(EpigeneticChromosome.class, "minLeafLight");
        Tree t1 = treeWithField(f, 0.2f);
        Tree t2 = treeWithField(f, 0.4f);

        List<Tree> trees = new ArrayList<>();
        trees.add(t1);
        trees.add(t2);

        String result = appendStats(newLogger(), trees, f);

        assertThat(result).contains("0.300", "0.200", "0.400");
    }
}
