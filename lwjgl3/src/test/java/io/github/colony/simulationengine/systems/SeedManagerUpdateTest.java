// src/test/java/io/github/colony/simulationengine/systems/SeedManagerUpdateTest.java
package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.environment.WorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeedManagerUpdateTest {

    private static final int W = WorldSettings.WORLD_WIDTH;
    private static final int H = WorldSettings.WORLD_HEIGHT;
    private static final RandomSource RNG = new RandomSource(42L);

    // ================= ДВИЖЕНИЕ =================

    @Test
    void update_seedMoves_decrementsOldIncrementsNew() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, trees, seeds,
            new WorldSettings(), RNG);

        world.getTile(5, 9).isSoil = true;  // ниже (y=10) → ниже (y=9) — почва
        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        sm.addSeed(s);
        assertThat(world.getTile(5, 10).getSeedsCount()).isEqualTo(1);

        sm.update();

        assertThat(world.getTile(5, 10).getSeedsCount()).isZero();
        assertThat(world.getTile(5, 9).getSeedsCount()).isEqualTo(1);
        assertThat(s.state).isEqualTo(Seed.State.WAITING);
        assertThat(seeds).containsExactly(s);
    }

    @Test
    void update_seedMovesIntoFullTile_dies() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds,
            new WorldSettings(), RNG);

        // Заполняем целевой тайл (5,9) до максимума
        for (int i = 0; i < EnvironmentTile.MAX_SEEDS_PER_TILE; i++) {
            world.authority().tryAddSeed(5, 9);
        }

        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        sm.addSeed(s);
        assertThat(world.getTile(5, 10).getSeedsCount()).isEqualTo(1);

        sm.update();

        assertThat(seeds).isEmpty();
        assertThat(s.isDead()).isTrue();
        assertThat(world.getTile(5, 10).getSeedsCount()).isZero();
    }

    // ================= ГЕРМИНАЦИЯ =================

    @Test
    void update_germination_createsTreeAndRemovesSeed() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, trees, seeds,
            new WorldSettings(), RNG);

        world.getTile(5, 10).isSoil = true;
        world.getTile(5, 11).availableLight = 1.0f;

        Genome g = Genome.defaultGenome();
        g.epigenetics.seedMinWaitingTicks = 0;
        Seed s = new Seed(5.5f, 10.5f, g, null);
        s.state = Seed.State.WAITING;
        sm.addSeed(s);

        sm.update();

        assertThat(seeds).isEmpty();
        assertThat(trees).hasSize(1);
        assertThat(world.getTile(5, 10).getSeedsCount()).isZero();
        assertThat(world.getTile(5, 10).getOccupantNode()).isSameAs(trees.get(0).root);
    }

    @Test
    void update_germination_spawnsBudsAboveAndBelow() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, trees, seeds, new WorldSettings(), RNG);

        world.getTile(5, 10).isSoil = true;
        world.getTile(5, 11).availableLight = 1.0f;  // клетка над
        world.getTile(5, 9).isSoil = true;           // клетка под

        Genome g = Genome.defaultGenome();
        g.epigenetics.seedMinWaitingTicks = 0;
        Seed s = new Seed(5.5f, 10.5f, g, null);
        s.state = Seed.State.WAITING;
        sm.addSeed(s);

        sm.update();

        // Спавнятся 2 BUD: (5,11) вверх (воздух) и (5,9) вниз (почва)
        assertThat(world.getTile(5, 11).getOccupantNode()).isNotNull();
        assertThat(world.getTile(5, 9).getOccupantNode()).isNotNull();
    }

    // ================= СМЕРТЬ =================

    @Test
    void update_deadSeed_removedAndDecremented() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds, new WorldSettings(), RNG);

        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        s.kill();  // DEAD до update
        sm.addSeed(s);
        assertThat(world.getTile(5, 10).getSeedsCount()).isEqualTo(1);

        sm.update();

        assertThat(seeds).isEmpty();
        assertThat(world.getTile(5, 10).getSeedsCount()).isZero();
    }

    @Test
    void update_seedFallsIntoWater_diesAndRemoves() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds,
            new WorldSettings(), RNG);

        world.getTile(5, 9).hasWater = true;
        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        sm.addSeed(s);

        sm.update();

        assertThat(seeds).isEmpty();
        assertThat(s.isDead()).isTrue();
        assertThat(world.getTile(5, 10).getSeedsCount()).isZero();
    }

    // ================= addSeed guard =================

    @Test
    void addSeed_outOfBounds_killsSeed() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds, new WorldSettings(), RNG);

        Seed s = new Seed(-1f, 50f, Genome.defaultGenome(), null);
        sm.addSeed(s);

        assertThat(s.isDead()).isTrue();
        assertThat(seeds).isEmpty();
    }
}
