// src/test/java/io/github/colony/organism/tree/TreeReproductionTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeReproductionTest {

    private static TreeNode addMatureWoodWithSlot(TestWorld tw, int dir) {
        EnvironmentTile tile = tw.world.getTile(5, 6);
        TreeNode wood = new TreeNode(tw.tree, tile, tw.tree.root,
            WoodState.INSTANCE, 5, 6, Direction.up(), false, false, "F");
        wood.getOrCreateSlot(dir);
        assertTrue(tw.world.authority().tryPlaceNode(5, 6, wood));
        tw.tree.allNodes.add(wood);
        tw.tree.isMature = true;
        return wood;
    }

    // ================= createFruit: happy path =================

    @Test
    void createFruit_validConditions_createsFruit() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);

        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);

        assertThat(fruit).isNotNull();
        assertThat(tw.tree.fruits).containsExactly(fruit);
        assertThat(tw.world.getTile(6, 6).getOccupantFruit()).isSameAs(fruit);
        assertThat(wood.getSlot(2).isOccupied).isTrue();
        assertThat(fruit.gridX).isEqualTo(6);
        assertThat(fruit.gridY).isEqualTo(6);
    }

    // ================= createFruit: guards =================

    @Test
    void createFruit_notMature_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        tw.tree.isMature = false;

        assertThat(tw.tree.reproduction.createFruit(wood, 2)).isNull();
    }

    @Test
    void createFruit_maxFruitsReached_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        // Заполняем tree.fruits
        for (int i = 0; i < tw.genome.epigenetics.maxFruitingNodes; i++) {
            tw.tree.fruits.add(new Fruit(wood, 0, 0, 0, tw.genome));
        }

        assertThat(tw.tree.reproduction.createFruit(wood, 2)).isNull();
    }

    @Test
    void createFruit_slotOccupied_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        wood.getSlot(2).isOccupied = true;

        assertThat(tw.tree.reproduction.createFruit(wood, 2)).isNull();
    }

    @Test
    void createFruit_targetIsSoil_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        tw.world.getTile(6, 6).isSoil = true;

        assertThat(tw.tree.reproduction.createFruit(wood, 2)).isNull();
    }

    @Test
    void createFruit_targetHasWater_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        tw.world.getTile(6, 6).hasWater = true;

        assertThat(tw.tree.reproduction.createFruit(wood, 2)).isNull();
    }

    @Test
    void createFruit_targetHasLeaf_returnsNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        assertTrue(tw.world.authority().tryPlaceLeaf(6, 6, new Leaf(wood, 6, 6, 2, tw.genome)));

        assertThat(tw.tree.reproduction.createFruit(wood, 2)).isNull();
    }

    // ================= updateFruits =================

    @Test
    void updateFruits_ripe_createsSeedAndFreesSlot() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);
        fruit.ripeTicksLeft = 0;

        tw.tree.reproduction.updateFruits();

        assertThat(tw.tree.fruits).isEmpty();
        assertThat(tw.tree.pendingSeeds).hasSize(1);
        assertThat(tw.world.getTile(6, 6).getOccupantFruit()).isNull();
        assertThat(wood.getSlot(2).isOccupied).isFalse();
        assertThat(wood.getSlot(2).regrowCooldown).isEqualTo(tw.genome.epigenetics.regrowDelay);
    }

    @Test
    void updateFruits_ripe_seedGenomeLinksToParentOrInherits() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);
        fruit.ripeTicksLeft = 0;
        String parentUuid = tw.genome.uuid;
        String grandParentUuid = tw.genome.parentUuid;  // null

        tw.tree.reproduction.updateFruits();

        Seed seed = tw.tree.pendingSeeds.get(0);
        Genome sg = seed.genome;

        if (sg.uuid.equals(parentUuid)) {
            // Мутации не было → геном — клон родителя (uuid и parentUuid унаследованы).
            // Это контракт Genome.mutate: «нет мутации — нет новой линии».
            assertThat(sg.parentUuid).isEqualTo(grandParentUuid);
        } else {
            // Мутация была → ребёнок ссылается на родителя.
            assertThat(sg.parentUuid).isEqualTo(parentUuid);
        }
    }

    @Test
    void updateFruits_notRipe_paysCostAndDecrements() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);
        fruit.ripeTicksLeft = 5;

        float e0 = tw.tree.pool.energy;
        float w0 = tw.tree.pool.water;
        float m0 = tw.tree.pool.minerals;

        tw.tree.reproduction.updateFruits();

        assertThat(fruit.ripeTicksLeft).isEqualTo(4);
        assertThat(tw.tree.pool.energy).isCloseTo(e0 - fruit.costPerTickEnergy, within(0.001f));
        assertThat(tw.tree.pool.water).isCloseTo(w0 - fruit.costPerTickWater, within(0.001f));
        assertThat(tw.tree.pool.minerals).isCloseTo(m0 - fruit.costPerTickMinerals, within(0.001f));
    }

    @Test
    void updateFruits_notRipe_noResources_doesNotDecrement() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);
        fruit.ripeTicksLeft = 5;
        tw.tree.pool.energy = 0f;
        tw.tree.pool.water = 0f;
        tw.tree.pool.minerals = 0f;

        tw.tree.reproduction.updateFruits();

        assertThat(fruit.ripeTicksLeft).isEqualTo(5);
        assertThat(tw.tree.pool.energy).isZero();
        assertThat(tw.tree.pool.water).isZero();
        assertThat(tw.tree.pool.minerals).isZero();
    }
    /**
     * Плод только копит то, что списано из пула: сумма «пул + накоплено
     * плодом» не должна меняться от тика к тику.
     */
    @Test
    void updateFruits_doesNotCreateWater() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);
        assertThat(fruit).isNotNull();

        tw.tree.pool.water = 500f;
        tw.tree.pool.minerals = 500f;
        tw.tree.pool.energy = 500f;

        float before = tw.tree.pool.water + fruit.storedWater;
        for (int i = 0; i < 10; i++) {
            tw.tree.reproduction.updateFruits();
        }
        float after = tw.tree.pool.water + fruit.storedWater;

        assertThat(after).as("вода не должна появляться при созревании плода")
            .isCloseTo(before, within(0.5f));
    }

    /**
     * Энергия тоже копится в плоде, а не берётся из воздуха: сумма
     * «пул + накоплено плодом» не меняется за тик созревания.
     */
    @Test
    void updateFruits_doesNotCreateEnergy() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = addMatureWoodWithSlot(tw, 2);
        Fruit fruit = tw.tree.reproduction.createFruit(wood, 2);
        assertThat(fruit).isNotNull();

        tw.tree.pool.energy = 500f;
        tw.tree.pool.water = 500f;
        tw.tree.pool.minerals = 500f;

        float before = tw.tree.pool.energy + fruit.storedEnergy;
        for (int i = 0; i < 10; i++) {
            tw.tree.reproduction.updateFruits();
        }
        float after = tw.tree.pool.energy + fruit.storedEnergy;

        assertThat(after).as("энергия плода должна списываться из пула")
            .isCloseTo(before, within(0.5f));
        assertThat(fruit.storedEnergy).isGreaterThan(0f);
    }
}