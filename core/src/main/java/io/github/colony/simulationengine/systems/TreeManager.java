package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.Direction;
import io.github.colony.organism.tree.ResourcePool;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.random.RandomSource;

import java.util.Iterator;
import java.util.List;

/**
 * Система деревьев: обновление, сбор семян, удаление мёртвых.
 * <p>
 * Отвечает за:
 * - update() — тик всех деревьев (Tree.update());
 * - сбор созревших семян из tree.pendingSeeds → seedManager.addSeed();
 * - удаление мёртвых деревьев через Tree.dispose().
 * <p>
 * НЕ создаёт деревья (это SeedManager.createTreeFromSeed).
 * НЕ хранит список деревьев — он в SimulationEngine.trees (это данные).
 * НЕ управляет семенами — только передаёт их в seedManager.
 * <p>
 * ВАЖНО: при удалении дерева Tree.dispose() очищает tile.occupantNode,
 * tile.occupantLeaf, tile.occupantFruit — после этого дерево безопасно
 * удалить из списка.
 */
public class TreeManager {

    private final WorldGrid world;
    private final List<Tree> trees;
    private final SeedManager seedManager;
    private final WorldSettings settings;
    private final RandomSource rng;

    public TreeManager(WorldGrid world, List<Tree> trees, SeedManager seedManager,
                       WorldSettings settings, RandomSource rng) {
        this.world = world;
        this.trees = trees;
        this.seedManager = seedManager;
        this.settings = settings;
        this.rng = rng;
    }

    /**
     * Один тик всех деревьев:
     * 1. tree.update();
     * 2. забрать созревшие семена (tree.pendingSeeds → seedManager.addSeed);
     * 3. если дерево мертво — tree.dispose() и удалить из trees.
     */
    public void update() {
        Iterator<Tree> it = trees.iterator();
        while (it.hasNext()) {
            Tree tree = it.next();
            tree.update();

            // Забираем созревшие семена
            for (Seed seed : tree.pendingSeeds) {
                seedManager.addSeed(seed);
            }
            tree.pendingSeeds.clear();

            if (!tree.alive) {
                tree.dispose();
                it.remove();
            }
        }
    }

    /**
     * Создать тестовое дерево в точке (rootX, rootY) с дефолтным геномом.
     * Используется в SimulationEngine.spawnTestTree (debug-API).
     *
     * @return созданное дерево или null, если не удалось.
     */
    public Tree spawnTree(int rootX, int rootY, Genome genome, ResourcePool pool) {
        if (rootX < world.plantZoneMinX()) return null;
        EnvironmentTile tile = world.getTile(rootX, rootY);
        if (tile == null || !tile.isSoil || tile.hasWater) return null;
        if (tile.getOccupantNode() != null) return null;

        Tree tree = new Tree(genome, rootX, rootY, tile, world, pool, rng);
        if (!world.authority().tryPlaceNode(rootX, rootY, tree.root)) return null;   // было: tile.occupantNode = tree.root
        trees.add(tree);

        if (rootY + 1 < WorldSettings.WORLD_HEIGHT) {
            EnvironmentTile above = world.getTile(rootX, rootY + 1);
            tree.spawnInitialBud(above, rootX, rootY + 1, Direction.up(),
                genome.structure.aerialRules.get('X'));
        }
        if (rootY - 1 >= 0) {
            EnvironmentTile below = world.getTile(rootX, rootY - 1);
            tree.spawnInitialBud(below, rootX, rootY - 1, Direction.down(),
                genome.structure.subterraneanRules.get('X'));
        }
        return tree;
    }
}
