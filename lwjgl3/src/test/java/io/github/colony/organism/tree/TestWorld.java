package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.organism.genome.Genome;
import io.github.colony.random.RandomSource;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestWorld {

    static final long DEFAULT_SEED = 42L;

    final MockWorldGrid world;
    final Tree tree;
    final Genome genome;
    final ResourcePool pool;
    final RandomSource rng;

    TestWorld(int[] soilTiles) {
        this(soilTiles, Genome.defaultGenome(), new ResourcePool(1000, 1000, 1000),
            new RandomSource(DEFAULT_SEED));
    }

    TestWorld(int[] soilTiles, Genome genome, ResourcePool pool) {
        this(soilTiles, genome, pool, new RandomSource(DEFAULT_SEED));
    }

    TestWorld(int[] soilTiles, Genome genome, ResourcePool pool, RandomSource rng) {
        this.world = new MockWorldGrid(100, 100);
        this.genome = genome;
        this.pool = pool;
        this.rng = rng;

        for (int i = 0; i < soilTiles.length; i += 2) {
            int x = soilTiles[i];
            int y = soilTiles[i + 1];
            EnvironmentTile t = world.getTile(x, y);
            t.isSoil = true;
            t.water = 1.0f;
        }

        EnvironmentTile rootTile = world.getTile(5, 5);
        rootTile.isSoil = true;
        this.tree = new Tree(genome, 5, 5, rootTile, world, pool, rng);
        assertNotNull(tree.root);
        assertTrue(world.authority().tryPlaceNode(5, 5, tree.root));
    }

    /** Создать BUD на указанном тайле и добавить в дерево. */
    TreeNode spawnBud(int x, int y, int direction, String rule) {
        EnvironmentTile tile = world.getTile(x, y);
        TreeNode bud = TreeNode.createBud(tree, tree.root, tile, x, y, direction,
            rule, 0, false, tile.isSoil);
        tree.allNodes.add(bud);
        return bud;
    }

    /** Создать DORMANT_BUD на тайле через смену state. */
    TreeNode spawnDormantBud(int x, int y, int direction, int cooldown, String rule) {
        TreeNode bud = spawnBud(x, y, direction, rule);
        bud.setState(bud.budState().toDormant(cooldown));
        return bud;
    }

    TreeNode nodeAt(int x, int y) {
        for (TreeNode n : tree.allNodes) {
            if (n.gridX == x && n.gridY == y) return n;
        }
        return null;
    }

    int count(CellType type) {
        int c = 0;
        for (TreeNode n : tree.allNodes) if (n.type() == type) c++;
        return c;
    }

    void verify() {
        TreeInvariants.verify(tree);
    }
}
