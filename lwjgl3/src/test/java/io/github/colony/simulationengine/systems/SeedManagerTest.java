package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeedManagerTest {

    private static final int W = WorldSettings.WORLD_WIDTH;
    private static final int H = WorldSettings.WORLD_HEIGHT;
    private static final RandomSource RNG = new RandomSource(42L);

    private EnvironmentTile[][] emptyGrid() {
        EnvironmentTile[][] grid = new EnvironmentTile[W][H];
        for (int x = 0; x < W; x++) {
            for (int y = 0; y < H; y++) {
                grid[x][y] = new EnvironmentTile();
            }
        }
        return grid;
    }

    // ================= addSeed =================

    @Test
    void addSeed_validTile_addsToSeeds() {
        MockWorldGrid world = new MockWorldGrid(100, 100);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        WorldSettings s = new WorldSettings();
        SeedManager sm = new SeedManager(world, trees, seeds, s, RNG);

        Seed seed = new Seed(5.5f, 50.5f, Genome.defaultGenome(), null);
        sm.addSeed(seed);

        assertThat(seeds).containsExactly(seed);
        assertThat(world.getTile(5, 50).getSeedsCount()).isEqualTo(1);
    }

    @Test
    void addSeed_invalidTile_killsSeed() {
        MockWorldGrid world = new MockWorldGrid(100, 100);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds, new WorldSettings(), RNG);

        Seed seed = new Seed(-1f, 50f, Genome.defaultGenome(), null);
        sm.addSeed(seed);

        assertThat(seeds).isEmpty();
        assertThat(seed.isDead()).isTrue();
    }

    @Test
    void addSeed_fullTile_killsSeed() {
        MockWorldGrid world = new MockWorldGrid(100, 100);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds, new WorldSettings(), RNG);

        // Заполнить тайл семян до максимума
        for (int i = 0; i < EnvironmentTile.MAX_SEEDS_PER_TILE; i++) {
            world.authority().tryAddSeed(5, 50);
        }

        Seed seed = new Seed(5.5f, 50.5f, Genome.defaultGenome(), null);
        sm.addSeed(seed);

        assertThat(seeds).isEmpty();
        assertThat(seed.isDead()).isTrue();
    }

    // ================= update (без полного мира) =================

    @Test
    void update_noSeeds_doesNothing() {
        MockWorldGrid world = new MockWorldGrid(100, 100);
        List<Seed> seeds = new ArrayList<>();
        SeedManager sm = new SeedManager(world, new ArrayList<>(), seeds, new WorldSettings(), RNG);

        sm.update();

        assertThat(seeds).isEmpty();
    }
}
