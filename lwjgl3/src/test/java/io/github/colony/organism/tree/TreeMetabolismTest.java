// src/test/java/io/github/colony/organism/tree/TreeMetabolismTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeMetabolismTest {

    /** Тип стресса после пересчёта (тест не должен зависеть от порядка вызовов). */
    private static Tree.StressType stressOf(TestWorld tw) {
        tw.tree.metabolism.updateStress();
        return tw.tree.metabolism.getCurrentStress();
    }

    /** Продуктивность дерева: 1.0 в норме, ниже — при угнетении. */
    private static float vigor(TreeMetabolism m) {
        return m.vigor();
    }

    // ================= getStressType =================

    @Test
    void stress_energyBelowThreshold_isEnergy() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        // threshold = stressEnergyPerNode * nodeCount = 0.3 * 1 = 0.3
        tw.tree.pool.energy = 0.1f;
        tw.tree.pool.water = 1000f;
        assertThat(stressOf(tw)).isEqualTo(Tree.StressType.ENERGY);
    }

    @Test
    void stress_waterBelowThreshold_isWater() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0.1f;
        assertThat(stressOf(tw)).isEqualTo(Tree.StressType.WATER);
    }

    @Test
    void stress_bothAboveThreshold_isNone() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 1000f;
        assertThat(stressOf(tw)).isEqualTo(Tree.StressType.NONE);
    }

    @Test
    void stress_energyTakesPriority() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 0f;
        tw.tree.pool.water = 0f;
        assertThat(stressOf(tw)).isEqualTo(Tree.StressType.ENERGY);
    }

    @Test
    void stress_scalesWithNodeCount() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        // много узлов: порог = stressEnergyPerNode × узлов (выше прожиточного минимума)
        for (int i = 0; i < 300; i++) {
            EnvironmentTile t = tw.world.getTile(i, 0);
            TreeNode n = new TreeNode(tw.tree, t, tw.tree.root, WoodState.INSTANCE,
                i, 0, Direction.up(), false, false, "F");
            tw.tree.allNodes.add(n);
        }
        tw.tree.pool.energy = 60f;   // < 0.3 × 301 ≈ 90
        tw.tree.pool.water = 1000f;

        assertThat(stressOf(tw)).isEqualTo(Tree.StressType.ENERGY);
    }

    // ================= updateStress =================

    @Test
    void updateStress_noWaterStress_dryingCoefficientStaysAtOne() throws Exception {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 1000f;

        for (int i = 0; i < 15; i++) tw.tree.metabolism.updateStress();

        assertThat(vigor(tw.tree.metabolism)).isCloseTo(1.0f, within(0.001f));
    }

    @Test
    void updateStress_waterStress_dryingCoefficientConvergesToWiltFactor() throws Exception {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;  // → WATER stress

        // updateStress — экспоненциальное приближение: (target - cur) / T.
        // При T=10, начальном 1.0, цели 0.5: после N тиков cur = 0.5 + 0.5*0.9^N.
        // Для |cur - 0.5| < 0.005 нужно N ≈ 100 (0.5 * 0.9^100 ≈ 1.3e-5).
        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();

        assertThat(vigor(tw.tree.metabolism))
            .isCloseTo(tw.genome.epigenetics.waterStressWiltFactor, within(0.005f));
    }

    @Test
    void updateStress_recoversToFullAfterStressRemoved() throws Exception {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;
        // Достаточно тиков для сходимости вниз (см. предыдущий тест)
        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();
        assertThat(vigor(tw.tree.metabolism))
            .isCloseTo(tw.genome.epigenetics.waterStressWiltFactor, within(0.005f));

        // Убираем водный стресс
        tw.tree.pool.water = 1000f;
        for (int i = 0; i < 100; i++) tw.tree.metabolism.updateStress();

        assertThat(vigor(tw.tree.metabolism)).isCloseTo(1.0f, within(0.005f));
    }

    @Test
    void updateStress_isExponential_notLinear() throws Exception {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0f;
        int T = (int) tw.genome.epigenetics.wiltTransitionTicks;

        tw.tree.metabolism.updateStress();  // 1 тик
        // После 1 тика: 1.0 - (1.0 - 0.5)/10 = 0.95
        float expected1 = 1.0f - (1.0f - tw.genome.epigenetics.waterStressWiltFactor) / T;
        assertThat(vigor(tw.tree.metabolism))
            .isCloseTo(expected1, within(1e-4f));

        tw.tree.metabolism.updateStress();  // 2 тика
        float expected2 = expected1
            + (tw.genome.epigenetics.waterStressWiltFactor - expected1) / T;
        assertThat(vigor(tw.tree.metabolism))
            .isCloseTo(expected2, within(1e-4f));
    }

    // ================= collectResources =================

    @Test
    void collectResources_pullsWaterAndMineralsFromRootTile() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4});
        EnvironmentTile rootTile = tw.world.getTile(5, 4);
        rootTile.isSoil = true;
        rootTile.water = 1.0f;
        rootTile.availableMinerals = 100f;
        rootTile.maxMinerals = 100f;

        TreeNode rootNode = new TreeNode(tw.tree, rootTile, tw.tree.root,
            RootState.INSTANCE, 5, 4, Direction.up(), false, true, "F");
        assertTrue(tw.world.authority().tryPlaceNode(5, 4, rootNode));
        tw.tree.allNodes.add(rootNode);

        // Пул пуст — есть дефицит до целевого запаса, значит корень должен пить.
        // При полном пуле всасывания нет (см. тест ниже).
        tw.tree.pool.water = 0f;
        tw.tree.pool.minerals = 0f;
        float waterBefore = tw.tree.pool.water;
        float mineralsBefore = tw.tree.pool.minerals;

        tw.tree.metabolism.collectResources();

        assertThat(tw.tree.pool.water).isGreaterThan(waterBefore);
        assertThat(tw.tree.pool.minerals).isGreaterThan(mineralsBefore);
        assertThat(rootTile.water).isLessThan(1.0f);
        assertThat(rootTile.availableMinerals).isLessThan(100f);
    }

    /**
     * Левее первой суши (под океаном) корень не добывает ни воду, ни
     * минералы — вторая граница растительной зоны.
     */
    @Test
    void collectResources_leftOfPlantZone_takesNothing() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4});
        EnvironmentTile rootTile = tw.world.getTile(5, 4);
        rootTile.isSoil = true;
        rootTile.maxWater = 8f;
        rootTile.water = 8f;
        rootTile.maxMinerals = 100f;
        rootTile.availableMinerals = 100f;

        TreeNode rootNode = new TreeNode(tw.tree, rootTile, tw.tree.root,
            RootState.INSTANCE, 5, 4, Direction.up(), false, true, "F");
        assertTrue(tw.world.authority().tryPlaceNode(5, 4, rootNode));
        tw.tree.allNodes.add(rootNode);
        tw.tree.pool.water = 0f;
        tw.tree.pool.minerals = 0f;

        tw.world.plantZoneMinX = 6;
        tw.tree.metabolism.collectResources();
        assertThat(tw.tree.pool.water).isZero();
        assertThat(tw.tree.pool.minerals).isZero();

        tw.world.plantZoneMinX = 5;
        tw.tree.metabolism.collectResources();
        assertThat(tw.tree.pool.water).isGreaterThan(0f);
        assertThat(tw.tree.pool.minerals).isGreaterThan(0f);
    }

    /**
     * Богатая почва + полный пул → корни не качают «впрок».
     * Это регрессия на гибель сеянца: энергозатраты пропорциональны объёму
     * всасывания, поэтому бесконечная закачка съедала весь энергобаланс.
     */
    @Test
    void collectResources_storageFull_takesNothing() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 4});
        EnvironmentTile rootTile = tw.world.getTile(5, 4);
        rootTile.isSoil = true;
        rootTile.water = rootTile.maxWater = 8f;
        rootTile.availableMinerals = 100f;
        rootTile.maxMinerals = 100f;

        TreeNode rootNode = new TreeNode(tw.tree, rootTile, tw.tree.root,
            RootState.INSTANCE, 5, 4, Direction.up(), false, true, "F");
        assertTrue(tw.world.authority().tryPlaceNode(5, 4, rootNode));
        tw.tree.allNodes.add(rootNode);

        // Пул заведомо выше целевого запаса (minWaterStorage / minMineralStorage)
        tw.tree.pool.water = tw.tree.metabolism.waterStorageCap() + 100f;
        tw.tree.pool.minerals = tw.tree.metabolism.mineralStorageCap() + 100f;
        float waterBefore = tw.tree.pool.water;
        float mineralsBefore = tw.tree.pool.minerals;
        float tileWaterBefore = rootTile.water;
        float tileMineralsBefore = rootTile.availableMinerals;

        tw.tree.metabolism.collectResources();

        assertThat(tw.tree.pool.water).isEqualTo(waterBefore);
        assertThat(tw.tree.pool.minerals).isEqualTo(mineralsBefore);
        assertThat(rootTile.water).isEqualTo(tileWaterBefore);
        assertThat(rootTile.availableMinerals).isEqualTo(tileMineralsBefore);
    }

    @Test
    void collectResources_noRoots_noWaterGain() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        // Нет ROOT-узлов — только default root (WOOD)
        float waterBefore = tw.tree.pool.water;
        float mineralsBefore = tw.tree.pool.minerals;

        tw.tree.metabolism.collectResources();

        assertThat(tw.tree.pool.water).isEqualTo(waterBefore);
        assertThat(tw.tree.pool.minerals).isEqualTo(mineralsBefore);
    }

    // ================= payUpkeep =================

    @Test
    void payUpkeep_deductsResources() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        float e0 = tw.tree.pool.energy;
        float w0 = tw.tree.pool.water;
        float m0 = tw.tree.pool.minerals;

        tw.tree.metabolism.payUpkeep();

        assertThat(tw.tree.pool.energy).isLessThan(e0);
        assertThat(tw.tree.pool.water).isLessThan(w0);
        // minerals может быть 0 если нет ROOT-узлов и листьев
        assertThat(tw.tree.pool.minerals).isLessThanOrEqualTo(m0);
    }

    @Test
    void payUpkeep_negativeClampsToZero() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.tree.pool.energy = 0f;
        tw.tree.pool.water = 0f;
        tw.tree.pool.minerals = 0f;

        tw.tree.metabolism.payUpkeep();

        assertThat(tw.tree.pool.energy).isGreaterThanOrEqualTo(0f);
        assertThat(tw.tree.pool.water).isGreaterThanOrEqualTo(0f);
        assertThat(tw.tree.pool.minerals).isGreaterThanOrEqualTo(0f);
    }

    @Test
    void payUpkeep_largerTree_costsMore() {
        TestWorld tw1 = new TestWorld(new int[]{5, 5});
        // 100 узлов → sizeFactor = (100/70)^2 ≈ 2.04
        for (int i = 0; i < 100; i++) {
            EnvironmentTile t = tw1.world.getTile(i % 10, i / 10);
            TreeNode n = new TreeNode(tw1.tree, t, tw1.tree.root, WoodState.INSTANCE,
                i % 10, i / 10, Direction.up(), false, false, "F");
            tw1.tree.allNodes.add(n);
        }
        float e0 = tw1.tree.pool.energy;
        tw1.tree.metabolism.payUpkeep();
        float costBigTree = e0 - tw1.tree.pool.energy;

        TestWorld tw2 = new TestWorld(new int[]{5, 5});
        float e1 = tw2.tree.pool.energy;
        tw2.tree.metabolism.payUpkeep();
        float costSmallTree = e1 - tw2.tree.pool.energy;

        assertThat(costBigTree).isGreaterThan(costSmallTree);
    }
}
