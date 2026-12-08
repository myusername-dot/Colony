// src/test/java/io/github/colony/organism/tree/SeedTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeedTest {

    // ================= helpers =================

    private static EnvironmentTile[][] emptyGrid() {
        int w = WorldSettings.WORLD_WIDTH;
        int h = WorldSettings.WORLD_HEIGHT;
        EnvironmentTile[][] g = new EnvironmentTile[w][h];
        for (int x = 0; x < w; x++)
            for (int y = 0; y < h; y++)
                g[x][y] = new EnvironmentTile();
        return g;
    }

    private static Genome genomeWithMinWait(int ticks) {
        Genome g = Genome.defaultGenome();
        g.epigenetics.seedMinWaitingTicks = ticks;
        return g;
    }

    // ================= FALLING =================

    @Test
    void falling_belowIsWater_dies() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 9).hasWater = true;
        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DEAD);
    }

    @Test
    void falling_belowIsSoil_landsAndWaits() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 9).isSoil = true;
        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.WAITING);
        assertThat(s.y).isEqualTo(9.0f);  // y = belowY
    }

    @Test
    void falling_intoHill_landsOnSurface_notInsideSlope() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        // Склон: колонка x=11 поднимается до y=9.
        for (int y = 0; y <= 9; y++) world.getTile(11, y).isSoil = true;
        // Семя уже внутри холма (снесло ветром вбок) — ниже поверхности.
        Seed s = new Seed(11.5f, 8.5f, Genome.defaultGenome(), null);

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.WAITING);
        assertThat(s.y)
            .as("семя должно лежать на поверхности, а не в глубине холма")
            .isEqualTo(9.0f);
        assertThat(world.getTile(11, (int) s.y).isSoil).isTrue();
    }

    @Test
    void falling_belowIsAir_falls() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.FALLING);
        assertThat(s.y).isEqualTo(9.5f);  // y -= 1
    }

    @Test
    void falling_belowMap_dies() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = new Seed(5.5f, 0.5f, Genome.defaultGenome(), null);  // belowY = -1

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DEAD);
    }

    @Test
    void falling_outOfHorizontalMap_dies() {
        MockWorldGrid world = new MockWorldGrid(100, 100);
        Seed s = new Seed(WorldSettings.WORLD_WIDTH + 5f, 50f, Genome.defaultGenome(), null);

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DEAD);
    }

    // ================= WAITING =================

    private Seed waitingSeed(MockWorldGrid world) {
        world.getTile(5, 10).isSoil = true;
        world.getTile(5, 11).availableLight = 1.0f;
        Seed s = new Seed(5.5f, 10.5f, genomeWithMinWait(0), null);
        s.state = Seed.State.WAITING;
        return s;
    }

    /**
     * Снос семени симметричен: в среднем половина влево, половина вправо.
     * Раньше он всегда шёл «от ствола» и наследовал перекос кроны.
     */
    @Test
    void falling_driftIsSymmetric() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        int right = 0, left = 0;
        for (int i = 0; i < 200; i++) {
            Seed s = new Seed(6.5f, 20.5f, Genome.defaultGenome(), tw.tree);
            float x0 = s.x;
            s.update(tw.world);
            if (s.x > x0) right++;
            else if (s.x < x0) left++;
            assertThat(s.state).isEqualTo(Seed.State.FALLING);
        }
        assertThat(right).as("вправо").isGreaterThan(40);
        assertThat(left).as("влево").isGreaterThan(40);
    }

    @Test
    void waiting_allConditionsMet_germinates() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = waitingSeed(world);

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.GERMINATED);
    }

    @Test
    void waiting_occupantNodeOnTile_doesNotGerminate() {
        TestWorld tw = new TestWorld(new int[]{5, 10});
        Seed s = waitingSeed(tw.world);
        assertTrue(tw.world.authority().tryPlaceNode(5, 10,
            new TreeNode(null, tw.world.getTile(5, 10), null,
                WoodState.INSTANCE, 5, 10, Direction.up(), false, false, null)));

        s.update(tw.world);

        assertThat(s.state).isEqualTo(Seed.State.WAITING);
    }

    /**
     * Сосед больше не блокирует прорастание: проверка «слева/справа нет
     * живых клеток» оказалась слишком грубой и запирала семена в корневых
     * площадках на сотни тиков. Конкуренцию решают ресурсы и свет.
     */
    @Test
    void waiting_neighborOccupied_stillGerminates() {
        TestWorld tw = new TestWorld(new int[]{4, 10});
        Seed s = waitingSeed(tw.world);
        assertTrue(tw.world.authority().tryPlaceNode(4, 10,
            new TreeNode(null, tw.world.getTile(4, 10), null,
                WoodState.INSTANCE, 4, 10, Direction.up(), false, false, null)));

        s.update(tw.world);

        assertThat(s.state).isEqualTo(Seed.State.GERMINATED);
    }

    @Test
    void waiting_tooFewTicks_doesNotGerminate() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 10).isSoil = true;
        world.getTile(5, 11).availableLight = 1.0f;
        Seed s = new Seed(5.5f, 10.5f, genomeWithMinWait(15), null);
        s.state = Seed.State.WAITING;
        s.waitingTicks = 5;

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.WAITING);
        assertThat(s.waitingTicks).isEqualTo(6);
    }

    @Test
    void waiting_tickCounterIncrements() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = waitingSeed(world);
        s.update(world);
        // germinated → waitingTicks incremented before check
        assertThat(s.waitingTicks).isEqualTo(1);
    }

    @Test
    void waiting_resourcesDropPerTick() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = waitingSeed(world);
        // Свет больше не гейт (minSeedLight удалён): блокируем прорастание
        // минимальным временем ожидания
        s.waitingTicks = 0;
        s.genome.epigenetics.seedMinWaitingTicks = 1000;

        float e0 = s.pool.energy;
        float w0 = s.pool.water;
        float m0 = s.pool.minerals;

        s.update(world);

        float keep = 1f - Seed.WAITING_LOSS_PER_TICK;
        assertThat(s.pool.energy).isCloseTo(e0 * keep, offset(0.001f));
        assertThat(s.pool.water).isCloseTo(w0 * keep, offset(0.001f));
        assertThat(s.pool.minerals).isCloseTo(m0 * keep, offset(0.001f));
    }

    @Test
    void waiting_resourcesBelow20Percent_startsDecomposing() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = waitingSeed(world);
        // Не даём прорасти, иначе путь потери ресурсов не выполняется
        s.waitingTicks = 0;
        s.genome.epigenetics.seedMinWaitingTicks = 1000;
        // seedCostEnergy default = 70; 20% = 14
        s.pool.energy = 10f;   // < 20% от seedCostEnergy (60)

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DECOMPOSING);
        assertThat(s.decomposingTicksLeft).isEqualTo(Seed.DECOMPOSE_TICKS);
    }

    // ================= DECOMPOSING =================

    @Test
    void decomposing_returnsMineralsToTile() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 10).isSoil = true;
        world.getTile(5, 10).availableMinerals = 50f;
        world.getTile(5, 10).maxMinerals = 200f;

        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        s.state = Seed.State.DECOMPOSING;
        s.decomposingTicksLeft = 1;
        s.pool.minerals = 100f;

        s.update(world);

        assertThat(world.getTile(5, 10).availableMinerals).isEqualTo(150f);
        assertThat(s.state).isEqualTo(Seed.State.DEAD);
    }

    @Test
    void decomposing_mineralsClampedToMax() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 10).isSoil = true;
        world.getTile(5, 10).availableMinerals = 90f;
        world.getTile(5, 10).maxMinerals = 100f;

        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        s.state = Seed.State.DECOMPOSING;
        s.decomposingTicksLeft = 1;
        s.pool.minerals = 100f;

        s.update(world);

        // Ёмкость мягкая: излишек не обрезается (иначе ресурс теряется),
        // а потом расходится по соседям через SoilSystem
        assertThat(world.getTile(5, 10).availableMinerals).isEqualTo(190f);
    }

    @Test
    void decomposing_outOfMap_diesSafely() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = new Seed(-5f, -5f, Genome.defaultGenome(), null);
        s.state = Seed.State.DECOMPOSING;
        s.decomposingTicksLeft = 1;

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DEAD);
    }

    // ================= возврат ресурсов при гибели =================

    /** Семя утонуло — вода уходит в бак, минералы в почву, ничего не теряется. */
    @Test
    void falling_intoWater_returnsResources() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 9).hasWater = true;      // под семенем вода
        world.getTile(5, 5).isSoil = true;        // куда упадут минералы

        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        s.state = Seed.State.FALLING;
        s.pool.water = 20f;
        s.pool.minerals = 40f;

        float tankBefore = world.waterCycle().tank();
        float soilBefore = world.getTile(5, 5).availableMinerals;

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DEAD);
        assertThat(world.waterCycle().tank()).isGreaterThan(tankBefore);
        assertThat(world.getTile(5, 5).availableMinerals).isGreaterThan(soilBefore);
        assertThat(s.pool.minerals).isZero();
        assertThat(s.pool.water).isZero();
    }

    /** Семя ушло за нижнюю границу карты — ресурсы возвращаются. */
    @Test
    void falling_outOfMap_returnsResources() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 5).isSoil = true;

        Seed s = new Seed(5.5f, 0.5f, Genome.defaultGenome(), null);
        s.state = Seed.State.FALLING;
        s.pool.water = 15f;
        s.pool.minerals = 30f;

        float tankBefore = world.waterCycle().tank();
        float soilBefore = world.getTile(5, 5).availableMinerals;

        s.update(world);

        assertThat(s.state).isEqualTo(Seed.State.DEAD);
        assertThat(world.waterCycle().tank()).isGreaterThan(tankBefore);
        assertThat(world.getTile(5, 5).availableMinerals).isGreaterThan(soilBefore);
    }

    /** kill(world) — например, когда на тайле нет места под семя. */
    @Test
    void kill_returnsResources() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        world.getTile(5, 5).isSoil = true;

        Seed s = new Seed(5.5f, 5.5f, Genome.defaultGenome(), null);
        s.pool.water = 10f;
        s.pool.minerals = 25f;

        float tankBefore = world.waterCycle().tank();
        float soilBefore = world.getTile(5, 5).availableMinerals;

        s.kill(world);

        assertThat(s.isDead()).isTrue();
        // Вода растения пересчитывается в единицы среды по курсу
        assertThat(world.waterCycle().tank()).isEqualTo(
            tankBefore + 10f / s.genome.epigenetics.waterUnitScale, offset(0.001f));
        assertThat(world.getTile(5, 5).availableMinerals).isEqualTo(soilBefore + 25f, offset(0.001f));
    }

    // ================= API =================

    @Test
    void kill_setsDeadState() {
        Seed s = new Seed(5.5f, 10.5f, Genome.defaultGenome(), null);
        s.kill();
        assertThat(s.isDead()).isTrue();
    }
    /** Ожидание не создаёт воду: потеря пула уходит в бак 1:1. */
    @Test
    void waiting_waterLoss_goesToTank_noLeak() {
        MockWorldGrid world = new MockWorldGrid(20, 20);
        Seed s = waitingSeed(world);
        s.waitingTicks = 0;
        s.genome.epigenetics.seedMinWaitingTicks = 1000;
        s.pool.water = 100f;

        float scale = s.genome.epigenetics.waterUnitScale;
        float before = s.pool.water / scale + world.waterCycle().tank();
        for (int i = 0; i < 100; i++) {
            s.update(world);
        }
        float after = s.pool.water / scale + world.waterCycle().tank();

        assertThat(after).isCloseTo(before, offset(0.01f));
    }
}