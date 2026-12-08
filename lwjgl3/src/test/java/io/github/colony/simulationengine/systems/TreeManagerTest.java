package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.*;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeManagerTest {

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

    @Test
    void update_removesDeadTrees() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        WorldSettings settings = new WorldSettings();
        SeedManager seedManager = new SeedManager(world, trees, seeds, settings, RNG);
        TreeManager tm = new TreeManager(world, trees, seedManager, settings, RNG);

        // Мёртвое дерево
        EnvironmentTile tile = world.getTile(50, 50);
        tile.isSoil = true;
        Tree deadTree = new Tree(Genome.defaultGenome(), 50, 50, tile, world,
            new ResourcePool(0, 0, 0), RNG);
        deadTree.alive = false;
        assertTrue(world.authority().tryPlaceNode(50, 50, deadTree.root));
        trees.add(deadTree);

        tm.update();

        assertThat(trees).doesNotContain(deadTree);
        assertThat(tile.getOccupantNode()).isNull();  // dispose очистил
    }

    @Test
    void spawnTree_validTile_createsTree() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        WorldSettings settings = new WorldSettings();
        SeedManager seedManager = new SeedManager(world, trees, seeds, settings, RNG);
        TreeManager tm = new TreeManager(world, trees, seedManager, settings, RNG);

        // Настраиваем тайл через world, а не через отдельный grid
        EnvironmentTile tile = world.getTile(50, 50);
        tile.isSoil = true;

        Tree tree = tm.spawnTree(50, 50, Genome.defaultGenome(), new ResourcePool(100, 100, 100));

        assertThat(tree).isNotNull();
        assertThat(trees).containsExactly(tree);
        assertThat(tile.getOccupantNode()).isSameAs(tree.root);
    }

    @Test
    void spawnTree_occupiedTile_returnsNull() {
        MockWorldGrid world = new MockWorldGrid(W, H);
        List<Tree> trees = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        WorldSettings settings = new WorldSettings();
        SeedManager seedManager = new SeedManager(world, trees, seeds, settings, RNG);
        TreeManager tm = new TreeManager(world, trees, seedManager, settings, RNG);

        // Настраиваем через world, а не через отдельный grid
        EnvironmentTile tile = world.getTile(50, 50);
        tile.isSoil = true;
        assertTrue(world.authority().tryPlaceNode(50, 50,
            TestNodes.create(null, null, CellType.WOOD, tile, 50, 50, Direction.up(),
                false, true, null)));

        Tree tree = tm.spawnTree(50, 50, Genome.defaultGenome(), new ResourcePool(100, 100, 100));

        assertThat(tree).isNull();
    }
}
