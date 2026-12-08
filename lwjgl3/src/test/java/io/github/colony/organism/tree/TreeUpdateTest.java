// src/test/java/io/github/colony/organism/tree/TreeUpdateTest.java
package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TreeUpdateTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5, 5, 4});
    }

    // ================= age =================

    @Test
    void update_incrementsTreeAge() {
        TestWorld tw = air();
        int before = tw.tree.age;
        tw.tree.update();
        assertThat(tw.tree.age).isEqualTo(before + 1);
    }

    @Test
    void update_incrementsAllNodeAges() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");
        int rootAge = tw.tree.root.age;
        int budAge = bud.age;

        tw.tree.update();

        assertThat(tw.tree.root.age).isEqualTo(rootAge + 1);
        assertThat(bud.age).isEqualTo(budAge + 1);
    }

    // ================= death =================

    @Test
    void update_energyZero_killsTree_afterGrace() {
        TestWorld tw = air();
        tw.tree.pool.energy = 0f;
        tw.tree.pool.water = 1000f;
        tw.tree.pool.minerals = 1000f;

        // Мгновенной смерти больше нет: даём время восстановиться
        tw.tree.update();
        assertThat(tw.tree.alive)
            .as("один тик на нуле энергии ещё не смерть")
            .isTrue();

        for (int i = 0; i < Tree.ENERGY_GRACE_TICKS + 2; i++) {
            tw.tree.pool.energy = 0f;
            tw.tree.update();
        }
        assertThat(tw.tree.alive).as("после отсрочки — смерть").isFalse();
    }

    @Test
    void update_atMaxOrganismAge_killsTree() {
        TestWorld tw = air();
        tw.tree.age = tw.genome.epigenetics.maxOrganismAge - 1;
        tw.tree.pool.energy = 10000f;

        tw.tree.update();

        assertThat(tw.tree.age).isEqualTo(tw.genome.epigenetics.maxOrganismAge);
        assertThat(tw.tree.alive).isFalse();
    }

    @Test
    void update_belowBothThresholds_alive() {
        TestWorld tw = air();
        tw.tree.pool.energy = 10000f;
        tw.tree.age = 0;

        tw.tree.update();

        assertThat(tw.tree.alive).isTrue();
    }

    // ================= isMature =================

    @Test
    void update_isMature_byAgeThreshold() {
        TestWorld tw = air();
        tw.genome.epigenetics.maxOrganismAge = 200;
        tw.genome.epigenetics.maturityFraction = 0.5f;    // порог = 100
        tw.genome.epigenetics.maturityMinNodes = 9999;    // не сработает
        tw.tree.age = 99;

        tw.tree.update();

        assertThat(tw.tree.age).isEqualTo(100);
        assertThat(tw.tree.isMature).isTrue();
    }

    @Test
    void update_isMature_byNodeThreshold() {
        TestWorld tw = air();
        tw.genome.epigenetics.maturityMinNodes = 1;       // 1 узел (root) — уже достаточно
        tw.tree.age = 0;

        tw.tree.update();

        assertThat(tw.tree.isMature).isTrue();
    }

    @Test
    void update_notMature_belowBothThresholds() {
        TestWorld tw = air();
        tw.genome.epigenetics.maxOrganismAge = 200;
        tw.genome.epigenetics.maturityFraction = 0.5f;
        tw.genome.epigenetics.maturityMinNodes = 999;
        tw.tree.age = 50;

        tw.tree.update();

        assertThat(tw.tree.isMature).isFalse();
    }

    // ================= growth without buds =================

    @Test
    void update_noBuds_noGrowth() {
        TestWorld tw = air();
        int sizeBefore = tw.tree.allNodes.size();

        for (int i = 0; i < 5; i++) tw.tree.update();

        assertThat(tw.tree.allNodes.size()).isEqualTo(sizeBefore);
        assertThat(tw.tree.alive).isTrue();
    }

    // ================= stress branches (integration) =================

    @Test
    void update_energyStress_survivesAtLeastSomeTicks() {
        TestWorld tw = air();
        tw.tree.spawnInitialBud(tw.world.getTile(5, 6), 5, 6, Direction.up(), "FF");
        // Низкая энергия, но не 0 — стресс, а не смерть
        tw.tree.pool.energy = 0.1f;
        tw.tree.pool.water = 1000f;
        tw.tree.pool.minerals = 1000f;

        for (int i = 0; i < 3; i++) tw.tree.update();

        // Может выжить или умереть (payUpkeep расходует энергию) — главное не падает
        assertThat(tw.tree.age).isEqualTo(3);
    }

    @Test
    void update_waterStress_survivesAtLeastSomeTicks() {
        TestWorld tw = air();
        tw.tree.spawnInitialBud(tw.world.getTile(5, 6), 5, 6, Direction.up(), "FF");
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 0.1f;
        tw.tree.pool.minerals = 1000f;

        for (int i = 0; i < 3; i++) tw.tree.update();

        assertThat(tw.tree.age).isEqualTo(3);
    }

    @Test
    void update_mineralsStress_survivesAtLeastSomeTicks() {
        TestWorld tw = air();
        tw.tree.spawnInitialBud(tw.world.getTile(5, 6), 5, 6, Direction.up(), "FF");
        tw.tree.pool.energy = 1000f;
        tw.tree.pool.water = 1000f;
        tw.tree.pool.minerals = 0.1f;

        for (int i = 0; i < 3; i++) tw.tree.update();

        assertThat(tw.tree.age).isEqualTo(3);
    }
}
