package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.organism.genome.Genome;
import io.github.colony.random.RandomSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Гранулярные проверки инвариантов.
 * <p>
 * После рефакторинга «инварианты внутрь TreeNode» большинство точечных
 * assert'ов удалено: их условия стали структурно невозможными (проверяются
 * конструкторами {@link TreeNode}/{@link BudState}/{@link DormantBudState}).
 * <p>
 * Здесь остались те, что проверяют <b>внешний мир</b> (тайл) и контракт
 * пайплайна ({@code assertIsForwardAt}), плюс тесты на новую структурную защиту —
 * они доказывают, что невалидное состояние нельзя даже создать.
 */
class TreeInvariantsGranularTest {

    private static Tree newTree(MockWorldGrid world) {
        return new Tree(Genome.defaultGenome(), 5, 5, world.getTile(5, 5), world,
            new ResourcePool(100, 100, 100), new RandomSource(42L));
    }

    private TreeNode bud(MockWorldGrid world, int x, int y) {
        Tree tree = newTree(world);
        return TreeNode.createBud(tree, tree.root, world.getTile(x, y), x, y,
            Direction.up(), "F", 0, false, false);
    }

    // ================= TILE OCCUPANCY (единственный «внешний» инвариант) =================

    @Test
    void assertTileOccupancy_mismatch_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        TreeNode n = bud(world, 5, 6);
        // Портим: тайл больше не знает про node (node.tile всё ещё ссылается на тайл)
        world.authority().releaseNode(5, 6, n);
        assertThatThrownBy(() -> TreeInvariants.assertTileOccupancy(n))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("tile.occupantNode != node");
    }

    @Test
    void assertTileOccupancy_match_ok() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        TreeNode n = bud(world, 5, 6);   // createBud уже place'ит
        assertThatCode(() -> TreeInvariants.assertTileOccupancy(n)).doesNotThrowAnyException();
    }

    @Test
    void assertTileOccupancy_staleTileRef_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        TreeNode n = bud(world, 5, 6);
        n.tile = world.getTile(7, 7);   // node.tile указывает не туда
        assertThatThrownBy(() -> TreeInvariants.assertTileOccupancy(n))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("node.tile != world.getTile");
    }

    // ================= КОНТРАКТ ПАЙПЛАЙНА: assertIsForwardAt =================

    @Test
    void assertIsForwardAt_notForward_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        // BUD с символом 'X' на текущей позиции — пайплайн не должен звать его в growForward
        Tree tree = newTree(world);
        TreeNode n = TreeNode.createBud(tree, tree.root, world.getTile(5, 6), 5, 6,
            Direction.up(), "X", 0, false, false);
        assertThatThrownBy(() -> TreeInvariants.assertIsForwardAt(n))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("expected F at ruleIndex");
    }

    @Test
    void assertIsForwardAt_atF_ok() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        TreeNode n = bud(world, 5, 6);   // правило "F", ruleIndex 0
        assertThatCode(() -> TreeInvariants.assertIsForwardAt(n)).doesNotThrowAnyException();
    }

    // ================= СТРУКТУРНАЯ ЗАЩИТА: конструкторы =================

    @Test
    void treeNode_cloneWithTile_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        Tree tree = newTree(world);
        assertThatThrownBy(() ->
            new TreeNode(tree, world.getTile(5, 6), tree.root, new BudState(0),
                5, 6, Direction.up(), true, false, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("clone with tile");
    }

    @Test
    void treeNode_cloneWithoutParent_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        Tree tree = newTree(world);
        assertThatThrownBy(() ->
            new TreeNode(tree, null, null, new BudState(0),
                5, 6, Direction.up(), true, false, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("clone without parent");
    }

    @Test
    void treeNode_nullState_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        Tree tree = newTree(world);
        assertThatThrownBy(() ->
            new TreeNode(tree, world.getTile(5, 6), tree.root, null,
                5, 6, Direction.up(), false, false, "F"))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("null state");
    }

    @Test
    void treeNode_nonRootWithoutRule_throws() {
        MockWorldGrid world = new MockWorldGrid(10, 10);
        Tree tree = newTree(world);
        assertThatThrownBy(() ->
            new TreeNode(tree, world.getTile(5, 6), tree.root, WoodState.INSTANCE,
                5, 6, Direction.up(), false, false, null))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("non-root with null ruleString");
    }

    @Test
    void budState_negativeRuleIndex_throws() {
        assertThatThrownBy(() -> new BudState(-1))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("ruleIndex < 0");
    }

    @Test
    void dormantBudState_negativeCooldown_throws() {
        assertThatThrownBy(() -> new DormantBudState(0, -1))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("cooldown < 0");
    }

    @Test
    void dormantBudState_negativeRuleIndex_throws() {
        assertThatThrownBy(() -> new DormantBudState(-1, 0))
            .isInstanceOf(TreeInvariantException.class)
            .hasMessageContaining("ruleIndex < 0");
    }

    // ================= ПАЙПЛАЙН ЦЕЛИКОМ =================

    @Test
    void growForward_producesValidTree() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 6});
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");
        LSystemInterpreter.stepBud(bud);
        tw.verify();   // — если что-то не так, упадёт здесь, а не через 3 теста
    }

    @Test
    void simulate100Ticks_invariantsHold() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 6, 5, 7, 5, 8});
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FFX");
        for (int i = 0; i < 100; i++) {
            tw.tree.update();
            tw.verify();
        }
    }
}
