// src/test/java/io/github/colony/organism/tree/TreeLeavesCoverageTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeLeavesCoverageTest {

    /** Добавляет WOOD-узел в (5,6) с одним слотом в направлении 2 (→). */
    private static TreeNode addWoodWithSlot(TestWorld tw, int dir) {
        EnvironmentTile tile = tw.world.getTile(5, 6);
        TreeNode wood = new TreeNode(tw.tree, tile, tw.tree.root,
            WoodState.INSTANCE, 5, 6, Direction.up(), false, false, "F");
        wood.getOrCreateSlot(dir);
        assertTrue(tw.world.authority().tryPlaceNode(5, 6, wood));
        tw.tree.allNodes.add(wood);
        return wood;
    }

    // ================= createLeaf: happy path =================

    @Test
    void createLeaf_validConditions_createsLeaf() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);

        Leaf leaf = tw.tree.leavesLogic.createLeaf(wood, 2);

        assertThat(leaf).isNotNull();
        assertThat(tw.tree.leaves).containsExactly(leaf);
        assertThat(tw.world.getTile(6, 6).getOccupantLeaf()).isSameAs(leaf);
        assertThat(wood.getSlot(2).isOccupied).isTrue();
        assertThat(wood.getSlot(2).regrowCooldown).isZero();
        assertThat(leaf.gridX).isEqualTo(6);
        assertThat(leaf.gridY).isEqualTo(6);
    }

    // ================= createLeaf: guards =================

    @Test
    void createLeaf_slotOccupied_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        wood.getSlot(2).isOccupied = true;

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNull();
    }

    @Test
    void createLeaf_targetIsSoil_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        tw.world.getTile(6, 6).isSoil = true;

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNull();
    }

    @Test
    void createLeaf_targetHasWater_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        tw.world.getTile(6, 6).hasWater = true;

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNull();
    }

    // FIX ME?
    @Test
    void createLeaf_targetOccupiedByLeaf_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        // Заглушка — любая не-null ссылка
        assertTrue(tw.world.authority().tryPlaceLeaf(6, 6,
            new Leaf(wood, 6, 6, 2, tw.genome)));

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNull();
    }

    @Test
    void createLeaf_zeroLight_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        tw.world.getTile(6, 6).availableLight = 0f;
        tw.genome.epigenetics.minLeafLight = 0.5f;

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNull();
    }

    /**
     * minLeafLight — точка насыщения, а не жёсткий запрет: в тени лист
     * создаётся, просто работает с меньшей эффективностью. Это спасает
     * сеянцы под пологом от «не могу сделать ни одного листа».
     */
    @Test
    void createLeaf_lowLight_stillCreated() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        tw.world.getTile(6, 6).availableLight = 0.1f;
        tw.genome.epigenetics.minLeafLight = 0.5f;

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNotNull();
    }

    @Test
    void createLeaf_poolEmpty_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        tw.tree.pool.energy = 0f;

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNull();
    }

    @Test
    void createLeaf_exceedsMaxPerNode_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        wood.getOrCreateSlot(3);
        wood.getOrCreateSlot(4);

        assertThat(tw.tree.leavesLogic.createLeaf(wood, 2)).isNotNull();
        assertThat(tw.tree.leavesLogic.createLeaf(wood, 3)).isNotNull();
        // Уже 2 листа (maxLeavesPerNode = 2) — третий не создаётся
        assertThat(tw.tree.leavesLogic.createLeaf(wood, 4)).isNull();
    }

    // ================= updateLeaves: смерть =================

    @Test
    @Disabled("TODO")
    void updateLeaves_deadLeaf_returnsMineralsToPoolAndTile() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        Leaf leaf = tw.tree.leavesLogic.createLeaf(wood, 2);
        assertThat(leaf).isNotNull();

        // В реальной симуляции SoilSystem.updateMaxMinerals() ставит
        // maxMinerals > 0 для воздушных тайлов каждый тик.
        // Без этого availableMinerals клампится в 0 и минералы «исчезают».
        tw.world.getTile(6, 6).maxMinerals = 100f;

        leaf.age = leaf.maxAge - 1;

        float poolMinBefore = tw.tree.pool.minerals;
        float tileMinBefore = tw.world.getTile(6, 6).availableMinerals;
        float expectedToPool = leaf.mineralContent * tw.genome.epigenetics.leafMineralReturnRatio;
        float expectedToTile = leaf.mineralContent * (1f - tw.genome.epigenetics.leafMineralReturnRatio);

        tw.tree.leavesLogic.updateLeaves();

        assertThat(tw.tree.leaves).isEmpty();
        assertThat(tw.tree.pool.minerals).isCloseTo(poolMinBefore + expectedToPool, within(0.001f));
        assertThat(tw.world.getTile(6, 6).availableMinerals)
            .isCloseTo(tileMinBefore + expectedToTile, within(0.001f));
    }

    @Test
    @Disabled("TODO")
    void updateLeaves_deadLeaf_mineralsClampedToTileMax() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        Leaf leaf = tw.tree.leavesLogic.createLeaf(wood, 2);
        leaf.age = leaf.maxAge;

        // maxMinerals = 0 (default) — весь toTile-остаток уйдёт в никуда
        tw.world.getTile(6, 6).availableMinerals = 0f;
        tw.world.getTile(6, 6).maxMinerals = 0f;

        tw.tree.leavesLogic.updateLeaves();

        assertThat(tw.world.getTile(6, 6).availableMinerals).isZero();
        // Но в пул всё равно попало 85%
        assertThat(tw.tree.pool.minerals).isGreaterThan(1000f);
    }

    @Test
    void updateLeaves_deadLeaf_freesSlotWithCooldown() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        Leaf leaf = tw.tree.leavesLogic.createLeaf(wood, 2);
        leaf.age = leaf.maxAge;

        tw.tree.leavesLogic.updateLeaves();

        assertThat(wood.getSlot(2).isOccupied).isFalse();
        assertThat(wood.getSlot(2).regrowCooldown).isEqualTo(tw.genome.epigenetics.regrowDelay);
        assertThat(tw.world.getTile(6, 6).getOccupantLeaf()).isNull();
    }

    @Test
    void updateLeaves_aliveLeaf_staysPut() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        Leaf leaf = tw.tree.leavesLogic.createLeaf(wood, 2);
        leaf.age = 0;

        tw.tree.leavesLogic.updateLeaves();

        assertThat(tw.tree.leaves).containsExactly(leaf);
        assertThat(wood.getSlot(2).isOccupied).isTrue();
    }

    // ================= recoverSlots =================

    @Test
    void recoverSlots_chanceOne_createsLeafOnWood() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        tw.genome.epigenetics.normalRegrowChance = 1f;
        tw.genome.epigenetics.fruitChance = 0f;
        tw.tree.isMature = false;

        tw.tree.leavesLogic.recoverSlots(false);

        assertThat(tw.tree.leaves).hasSize(1);
        assertThat(tw.tree.fruits).isEmpty();
    }

    @Test
    void recoverSlots_chanceZero_noCreation() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        addWoodWithSlot(tw, 2);
        tw.genome.epigenetics.normalRegrowChance = 0f;

        tw.tree.leavesLogic.recoverSlots(false);

        assertThat(tw.tree.leaves).isEmpty();
    }

    @Test
    void recoverSlots_matureWithFruitChance_createsFruit() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        addWoodWithSlot(tw, 2);
        tw.tree.isMature = true;
        tw.genome.epigenetics.normalRegrowChance = 1f;
        tw.genome.epigenetics.fruitChance = 1f;

        tw.tree.leavesLogic.recoverSlots(false);

        assertThat(tw.tree.fruits).hasSize(1);
        assertThat(tw.tree.leaves).isEmpty();
    }

    @Test
    void recoverSlots_fastRecover_usesStressChance() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        addWoodWithSlot(tw, 2);
        tw.genome.epigenetics.normalRegrowChance = 0f;
        tw.genome.epigenetics.stressRegrowChance = 1f;
        tw.genome.epigenetics.fruitChance = 0f;

        tw.tree.leavesLogic.recoverSlots(true);   // ← fast
        assertThat(tw.tree.leaves).hasSize(1);
    }

    @Test
    void recoverSlots_slotOnCooldown_skipped() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addWoodWithSlot(tw, 2);
        wood.getSlot(2).regrowCooldown = 10;
        tw.genome.epigenetics.normalRegrowChance = 1f;
        tw.genome.epigenetics.fruitChance = 0f;

        tw.tree.leavesLogic.recoverSlots(false);

        assertThat(tw.tree.leaves).isEmpty();
    }
}
