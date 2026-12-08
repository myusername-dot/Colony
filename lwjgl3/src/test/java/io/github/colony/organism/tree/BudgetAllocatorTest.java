package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class BudgetAllocatorTest {

    /**
     * Fresh allocator на каждый тест. Random(42) — тот же seed, что был
     * в старом TreeGrowthTest через RandomSource(42L), значит
     * распределение случайного «лишнего» слота (случай 7) стабильно.
     */
    private BudgetAllocator newAllocator() {
        return new BudgetAllocator(new Random(42));
    }

    /**
     * Snapshot для computeGrowSlots. Параметры генома фиксированы по
     * дефолтному геному: costWater=5, safetyFactor=0.2, nodesPerMaxF=20.
     * totalNodesExcludingBuds и water — параметры теста.
     */
    private TickSnapshot snap(int totalNodes, float water) {
        // Энергии/минералов заведомо хватает: тесты ниже проверяют только воду.
        return snap(totalNodes, water, 1e6f, 1e6f);
    }

    private TickSnapshot snap(int totalNodes, float water, float energy, float minerals) {
        return new TickSnapshot(
            0,                                  // age
            totalNodes,                         // totalNodesExcludingBuds
            energy,                             // energy
            water,                              // water
            minerals,                           // minerals
            Tree.StressType.NONE,               // stress
            false,                              // isMature
            5f,                                 // growCostWater
            5f,                                 // growCostEnergy
            4f,                                 // growCostMinerals
            0.2f,                               // growthSafetyFactor
            20                                  // nodesPerMaxF
        );
    }

    // ================= distributeSlots =================

    /** Случай 1: N == 0 → [0,0]. */
    @Test
    void distributeSlots_zeroReturnsBothZero() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(0, 5, 5)).containsExactly(0, 0);
        assertThat(a.distributeSlots(0, 0, 0)).containsExactly(0, 0);
    }

    /** Случай 2: X == 0, Y == 0, N > 0 → [0,0] (обрезается по BUD). */
    @Test
    void distributeSlots_noBudsReturnsBothZero() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(5, 0, 0)).containsExactly(0, 0);
    }

    /** Случай 3: N >= 2B, X == Y → остаток теряется. N=10, X=2, Y=2 → [2,2]. */
    @Test
    void distributeSlots_equalContexts_losesRemainder() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(10, 2, 2)).containsExactly(2, 2);
    }

    /** Случай 4: N >= 2B, X > Y → остаток в aerial, не больше D. N=10, X=5, Y=2 → [5,2]. */
    @Test
    void distributeSlots_aerialBigger_remainderToAerialCappedByDiff() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(10, 5, 2)).containsExactly(5, 2);
    }

    /** Случай 5: N >= 2B, Y > X → остаток в root, не больше D. N=10, X=2, Y=5 → [2,5]. */
    @Test
    void distributeSlots_rootBigger_remainderToRootCappedByDiff() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(10, 2, 5)).containsExactly(2, 5);
    }

    /** Случай 6: N < 2B, чётное N → поровну. N=4, X=5, Y=5 → [2,2]. */
    @Test
    void distributeSlots_smallEvenN_splitsEqually() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(4, 5, 5)).containsExactly(2, 2);
    }

    /** Случай 7: N < 2B, нечётное N → один слот случайному. N=3, X=5, Y=5 → [2,1] или [1,2]. */
    @Test
    void distributeSlots_smallOddN_splitsWithRandomExtra() {
        BudgetAllocator a = newAllocator();
        boolean sawAerialExtra = false;
        boolean sawRootExtra = false;
        for (int i = 0; i < 200; i++) {
            int[] s = a.distributeSlots(3, 5, 5);
            assertThat(s[0] + s[1]).isEqualTo(3);
            assertThat(s[0]).isBetween(1, 2);
            assertThat(s[1]).isBetween(1, 2);
            if (s[0] == 2) sawAerialExtra = true;
            if (s[1] == 2) sawRootExtra = true;
        }
        assertThat(sawAerialExtra).as("должен быть хотя бы один [2,1]").isTrue();
        assertThat(sawRootExtra).as("должен быть хотя бы один [1,2]").isTrue();
    }

    /** Случай 8: результат не превышает число BUD. N=10, X=1, Y=1 → [1,1]. */
    @Test
    void distributeSlots_cappedByBudCount() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(10, 1, 1)).containsExactly(1, 1);
    }

    /** Случай 9: N=1, X=0, Y=5 → весь слот в root. */
    @Test
    void distributeSlots_onlyRootBuds_getsAll() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(1, 0, 5)).containsExactly(0, 1);
    }

    /** Случай 10: N=1, X=5, Y=0 → весь слот в aerial. */
    @Test
    void distributeSlots_onlyAerialBuds_getsAll() {
        BudgetAllocator a = newAllocator();
        assertThat(a.distributeSlots(1, 5, 0)).containsExactly(1, 0);
    }

    // ================= computeGrowSlots =================

    /** Нулевая вода → 0 слотов. */
    @Test
    void computeGrowSlots_zeroWater_returnsZero() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 0f))).isZero();
    }

    /**
     * Воды ровно costWater → «гарантия одного слота» → 1.
     * floor(5*0.2/5)=0, но water>=costWater → 1.
     */
    @Test
    void computeGrowSlots_exactCostWater_grantsOneSlot() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 5f))).isEqualTo(1);
    }

    /**
     * Много воды, totalNodes=0 → maxF = max(3, 0/20) = 3.
     * poolSlots=400 → N = min(3, 400) = 3.
     */
    @Test
    void computeGrowSlots_bigWater_cappedByMinMaxF() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(0, 10000f))).isEqualTo(3);
    }

    /** totalNodes=100 → maxF = max(3, 5) = 5. N = min(5, 400) = 5. */
    @Test
    void computeGrowSlots_bigTree_maxFScalesWithNodes() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(100, 10000f))).isEqualTo(5);
    }

    /** totalNodes=1000 → maxF = max(3, 50) = 50. */
    @Test
    void computeGrowSlots_hugeTree_maxFGrows() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(1000, 10000f))).isEqualTo(50);
    }

    /**
     * Вода чуть ниже costWater → 0 слотов.
     * floor(4.99*0.2/5)=0, и water<costWater → 0.
     */
    @Test
    void computeGrowSlots_belowCostWater_returnsZero() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 4.99f))).isZero();
    }

    /** Вода 30 → floor(30*0.2/5)=1. maxF=max(3, 10/20)=3 → min(3,1)=1. */
    @Test
    void computeGrowSlots_water30_returns1() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 30f))).isEqualTo(1);
    }

    /**
     * Ровно один рост + один слот запаса по энергии → один слот выдаётся.
     * Это тот самый fallback, который снимает «зомби-сеянцев»: иначе при
     * энергии 10 и цене 5 сеянец не мог сделать ни шага.
     */
    @Test
    void computeGrowSlots_energyOneGrowthPlusReserve_grantsOne() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 10_000f, 10f, 10_000f))).isEqualTo(1);
    }

    /** Чуть меньше, чем рост + запас, — уже нельзя: последний слот не тратим. */
    @Test
    void computeGrowSlots_energyBelowGrowthPlusReserve_returnsZero() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 10_000f, 9.99f, 10_000f))).isZero();
    }

    /** Минералам резерв не нужен: вода и минералы добираются корнями. */
    @Test
    void computeGrowSlots_mineralsExactlyOneCost_grantsOne() {
        BudgetAllocator a = newAllocator();
        assertThat(a.computeGrowSlots(snap(10, 10_000f, 10_000f, 4f))).isEqualTo(1);
    }
}
