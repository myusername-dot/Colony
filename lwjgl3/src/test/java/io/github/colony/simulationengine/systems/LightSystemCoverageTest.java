// src/test/java/io/github/colony/simulationengine/systems/LightSystemCoverageTest.java
package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.environment.WorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.tree.*;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LightSystemCoverageTest {

    private static final int W = WorldSettings.WORLD_WIDTH;
    private static final int H = WorldSettings.WORLD_HEIGHT;

    private EnvironmentTile[][] grid;
    private List<Tree> trees;
    private WorldSettings settings;
    private MockWorldGrid world;

    private void setup() {
        this.world = new MockWorldGrid(W, H);
        this.grid  = world.grid();   // ← тот же массив
        this.trees = new ArrayList<>();
        this.settings = new WorldSettings();
    }

    private Tree newTree() {
        EnvironmentTile t = grid[10][10];
        t.isSoil = true;
        Tree tree = new Tree(Genome.defaultGenome(), 10, 10, t, world,
            new ResourcePool(1000, 1000, 1000), new RandomSource(42L));
        assertTrue(world.authority().tryPlaceNode(10, 10, tree.root));   // ← корень тоже place'им
        trees.add(tree);
        return tree;
    }

    private TreeNode addNode(Tree tree, CellType type, int x, int y) {
        // TestNodes: состояния (WoodState/DormantBudState/...) package-private,
        // снаружи organism.tree их не назвать — хелпер из test-sources
        TreeNode n = TestNodes.attach(tree, type, x, y);
        return n;
    }

    private Leaf addLeaf(Tree tree, int x, int y) {
        Leaf leaf = new Leaf(tree.root, x, y, 0, tree.genome);
        assertTrue(world.authority().tryPlaceLeaf(x, y, leaf));
        tree.leaves.add(leaf);
        return leaf;
    }

    private void run() {
        new LightSystem(grid, trees, settings).update();
    }

    // ================= natural =================

    @Test
    void natural_allAir_fullLight() {
        setup();
        run();

        assertThat(grid[0][0].availableLight).isEqualTo(1.0f);
        assertThat(grid[W - 1][H - 1].availableLight).isEqualTo(1.0f);
    }

    @Test
    void natural_waterAbsorbsCumulatively() {
        setup();
        // Столбец 0: y=100..95 — вода
        for (int y = 95; y <= 100; y++) grid[0][y].hasWater = true;

        run();

        // y=100: 1.0 - 0.04 = 0.96
        // y=99:  0.92
        // y=95:  0.76
        assertThat(grid[0][100].availableLight).isCloseTo(0.96f, within(0.001f));
        assertThat(grid[0][95].availableLight).isCloseTo(0.76f, within(0.001f));
        // y=94: 0.76 (без воды)
        assertThat(grid[0][94].availableLight).isCloseTo(0.76f, within(0.001f));
    }

    @Test
    void natural_soilBlocksLight() {
        setup();
        grid[0][50].isSoil = true;

        run();

        assertThat(grid[0][50].availableLight).isEqualTo(0f);
        assertThat(grid[0][49].availableLight).isEqualTo(0f);
        assertThat(grid[0][51].availableLight).isEqualTo(1.0f);  // выше почвы — норм
    }

    // ================= biological =================

    @Test
    void bio_singleWood_shadesBelow() {
        setup();
        Tree tree = newTree();
        TreeNode wood = addNode(tree, CellType.WOOD, 20, 50);
        float s = tree.genome.epigenetics.woodShadingStrength;

        run();

        // Прямо на узле — без тени от себя
        assertThat(grid[20][50].availableLight).isEqualTo(1.0f);
        assertThat(grid[20][50].biologicalShade).isZero();

        // Ниже — тень
        assertThat(grid[20][49].availableLight).isCloseTo(1.0f - s, within(0.001f));
        assertThat(grid[20][49].biologicalShade).isCloseTo(s, within(0.001f));
        assertThat(grid[20][0].availableLight).isCloseTo(1.0f - s, within(0.001f));
    }

    @Test
    void bio_twoWoodsCumulative() {
        setup();
        Tree tree = newTree();
        addNode(tree, CellType.WOOD, 20, 50);
        addNode(tree, CellType.WOOD, 20, 40);
        float s = tree.genome.epigenetics.woodShadingStrength;

        run();

        assertThat(grid[20][50].biologicalShade).isZero();
        assertThat(grid[20][45].biologicalShade).isCloseTo(s, within(0.001f));
        assertThat(grid[20][40].biologicalShade).isCloseTo(s, within(0.001f));  // узел на 40
        assertThat(grid[20][39].biologicalShade).isCloseTo(2 * s, within(0.001f));
        assertThat(grid[20][0].availableLight).isCloseTo(1.0f - 2 * s, within(0.001f));
    }

    @Test
    void bio_rootDoesNotShade() {
        setup();
        Tree tree = newTree();
        // ROOT в воздухе — искусственно, но проверяет семантику
        addNode(tree, CellType.ROOT, 20, 50);

        run();

        assertThat(grid[20][49].availableLight).isEqualTo(1.0f);
        assertThat(grid[20][49].biologicalShade).isZero();
    }

    @Test
    void bio_leafShadesBelow() {
        setup();
        Tree tree = newTree();
        // Тень листа теперь постоянная — геномный leafShadingStrength.
        addLeaf(tree, 20, 50);
        float s = tree.genome.epigenetics.leafShadingStrength;

        run();

        assertThat(grid[20][49].availableLight).isCloseTo(1.0f - s, within(0.001f));
        assertThat(grid[20][49].biologicalShade).isCloseTo(s, within(0.001f));
        // На самом тайле листа — до учёта собственного источника
        assertThat(grid[20][50].availableLight).isEqualTo(1.0f);
        assertThat(grid[20][50].biologicalShade).isZero();
    }

    @Test
    void bio_waterAndWoodCombine() {
        setup();
        for (int y = 95; y <= 100; y++) grid[20][y].hasWater = true;
        Tree tree = newTree();
        addNode(tree, CellType.WOOD, 20, 90);
        float s = tree.genome.epigenetics.woodShadingStrength;

        run();

        // y=100..95: 0.96..0.76
        // y=90..0: 0.76 - s
        assertThat(grid[20][95].availableLight).isCloseTo(0.76f, within(0.001f));
        assertThat(grid[20][89].availableLight).isCloseTo(0.76f - s, within(0.001f));
        assertThat(grid[20][89].biologicalShade).isCloseTo(s, within(0.001f));
    }

    @Test
    void bio_budUsesBudShadingStrength() {
        setup();
        Tree tree = newTree();
        addNode(tree, CellType.BUD, 20, 50);
        float s = tree.genome.epigenetics.budShadingStrength;

        run();

        assertThat(grid[20][49].biologicalShade).isCloseTo(s, within(0.001f));
    }

    @Test
    void bio_dormantBudUsesBudShadingStrength() {
        setup();
        Tree tree = newTree();
        addNode(tree, CellType.DORMANT_BUD, 20, 50);
        float s = tree.genome.epigenetics.budShadingStrength;

        run();

        assertThat(grid[20][49].biologicalShade).isCloseTo(s, within(0.001f));
    }

    @Test
    void bio_lightClampedAtZero() {
        setup();
        Tree tree = newTree();
        // 20 WOODs в одной колонке → 20 * 0.1 = 2.0 > 1.0
        for (int y = 10; y < 30; y++) addNode(tree, CellType.WOOD, 20, y);

        run();

        assertThat(grid[20][0].availableLight).isZero();
    }
}
