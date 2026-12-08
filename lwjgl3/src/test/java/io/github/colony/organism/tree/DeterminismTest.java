// src/test/java/io/github/colony/organism/DeterminismTest.java
package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DeterminismTest {

    @Test
    void sameSeed_producesIdenticalGrowth() {
        TestWorld a = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(123L));
        TestWorld b = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(123L));

        a.tree.spawnInitialBud(a.world.getTile(5, 6), 5, 6, Direction.up(), "FF[+X][-X]");
        b.tree.spawnInitialBud(b.world.getTile(5, 6), 5, 6, Direction.up(), "FF[+X][-X]");

        for (int i = 0; i < 50; i++) {
            a.tree.update();
            b.tree.update();
        }

        assertThat(a.tree.allNodes.size()).isEqualTo(b.tree.allNodes.size()).isGreaterThan(1);
        assertThat(a.tree.leaves.size()).isEqualTo(b.tree.leaves.size());
        assertThat(a.tree.pool.energy).isCloseTo(b.tree.pool.energy, within(0.001f));
        assertThat(a.tree.pool.water).isCloseTo(b.tree.pool.water, within(0.001f));
    }

    @Test
    void differentWorldSeed_mayDiverge() {
        TestWorld a = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(1L));
        TestWorld b = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(2L));

        // Без buds дерево не растёт — TestWorld не спавнит их (в отличие от spawnTree)
        a.tree.spawnInitialBud(a.world.getTile(5, 6), 5, 6, Direction.up(), "FF");
        b.tree.spawnInitialBud(b.world.getTile(5, 6), 5, 6, Direction.up(), "FF");

        for (int i = 0; i < 30; i++) {
            a.tree.update();
            b.tree.update();
        }
        // Root + 2 F-роста = >= 3 узла
        assertThat(a.tree.allNodes.size()).isGreaterThan(1);
        assertThat(b.tree.allNodes.size()).isGreaterThan(1);
    }

    @Test
    void worldAndGeneticsAreIndependentStreams() {
        // Одинаковый world seed, разные genetics → одинаковый рост
        RandomSource rng1 = new RandomSource(new Random(100L), new Random(200L));
        RandomSource rng2 = new RandomSource(new Random(100L), new Random(999L));

        TestWorld a = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000), rng1);
        TestWorld b = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000), rng2);

        a.tree.spawnInitialBud(a.world.getTile(5, 6), 5, 6, Direction.up(), "FF");
        b.tree.spawnInitialBud(b.world.getTile(5, 6), 5, 6, Direction.up(), "FF");

        for (int i = 0; i < 30; i++) {
            a.tree.update();
            b.tree.update();
        }

        assertThat(a.tree.allNodes.size()).isEqualTo(b.tree.allNodes.size());
    }

    @Test
    void randomSource_differentSeeds_produceDifferentStreams() {
        RandomSource a = new RandomSource(42L);
        RandomSource b = new RandomSource(43L);
        // world отличается, genetics отличается
        boolean worldDiffers = false, geneticsDiffers = false;
        for (int i = 0; i < 100; i++) {
            if (a.world.nextFloat() != b.world.nextFloat()) worldDiffers = true;
            if (a.genetics.nextFloat() != b.genetics.nextFloat()) geneticsDiffers = true;
        }
        assertThat(worldDiffers).isTrue();
        assertThat(geneticsDiffers).isTrue();
    }

    @Test
    void differentSeed_mayDiverge() {
        TestWorld a = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(1L));
        TestWorld b = new TestWorld(new int[]{5, 5, 5, 4},
            Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(2L));

        for (int i = 0; i < 50; i++) {
            a.tree.update();
            b.tree.update();
        }

        // Не гарантирует различие — но хотя бы пусть прогоняется без исключений
        assertThat(a.tree.allNodes.size()).isGreaterThan(0);
        assertThat(b.tree.allNodes.size()).isGreaterThan(0);
    }
}
