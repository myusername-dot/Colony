// src/test/java/io/github/colony/organism/genome/GeneRangesTest.java
package io.github.colony.organism.genome;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

class GeneRangesTest {

    private static final Random RND = new Random(42);

    // ================= normalize =================

    @Test
    void normalize_midpointReturnsHalf() {
        assertThat(new GeneRanges.Range(0f, 10f).normalize(5f)).isEqualTo(0.5f);
    }

    @Test
    void normalize_minAndMaxReturnBounds() {
        GeneRanges.Range r = new GeneRanges.Range(0f, 10f);
        assertThat(r.normalize(0f)).isEqualTo(0f);
        assertThat(r.normalize(10f)).isEqualTo(1f);
    }

    @Test
    void normalize_belowMin_clampsToZero() {
        GeneRanges.Range r = new GeneRanges.Range(10f, 20f);
        assertThat(r.normalize(-100f)).isZero();
        assertThat(r.normalize(9.99f)).isZero();
    }

    @Test
    void normalize_aboveMax_clampsToOne() {
        GeneRanges.Range r = new GeneRanges.Range(0f, 1f);
        assertThat(r.normalize(100f)).isEqualTo(1f);
        assertThat(r.normalize(1.01f)).isEqualTo(1f);
    }

    @Test
    void normalize_invalidRange_returnsHalf() {
        assertThat(new GeneRanges.Range(5f, 5f).normalize(5f)).isEqualTo(0.5f);
        assertThat(new GeneRanges.Range(10f, 5f).normalize(7f)).isEqualTo(0.5f);
    }

    // ================= mutateFloat =================

    @Test
    void mutateFloat_zeroDelta_returnsSameValue() {
        GeneRanges.Range r = new GeneRanges.Range(0f, 1f);
        assertThat(r.mutateFloat(0.5f, 0f, RND)).isEqualTo(0.5f);
    }

    @Test
    void mutateFloat_hugeDelta_alwaysClamped() {
        GeneRanges.Range r = new GeneRanges.Range(0f, 1f);
        for (int i = 0; i < 1000; i++) {
            assertThat(r.mutateFloat(0.5f, 1000f, RND)).isBetween(0f, 1f);
        }
    }

    @Test
    void mutateFloat_centeredAtInput() {
        GeneRanges.Range r = new GeneRanges.Range(-100f, 100f);
        float sum = 0f;
        int n = 10_000;
        for (int i = 0; i < n; i++) sum += r.mutateFloat(0f, 1f, RND);
        assertThat(sum / n).isCloseTo(0f, offset(0.05f));
    }

    // ================= mutateInt =================

    @Test
    void mutateInt_zeroDelta_returnsSameValue() {
        assertThat(new GeneRanges.Range(0, 100).mutateInt(50, 0f, RND)).isEqualTo(50);
    }

    @Test
    void mutateInt_hugeDelta_alwaysClamped() {
        GeneRanges.Range r = new GeneRanges.Range(10, 20);
        for (int i = 0; i < 1000; i++) {
            assertThat(r.mutateInt(15, 1000f, RND)).isBetween(10, 20);
        }
    }

    @Test
    void mutateInt_returnsIntWithinRange() {
        GeneRanges.Range r = new GeneRanges.Range(5, 60);
        for (int i = 0; i < 1000; i++) {
            assertThat(r.mutateInt(30, 5f, RND)).isBetween(5, 60);
        }
    }

    // ================= Санитарные проверки констант =================

    @Test
    void allRanges_haveMinLessThanMax() {
        GeneRanges.Range[] all = {
            GeneRanges.LEAF_MAX_AGE, GeneRanges.MIN_LEAF_LIGHT,
            GeneRanges.LEAF_PHOTOSYNTHESIS_RATE,
            GeneRanges.ROOT_WATER_UPTAKE_RATE, GeneRanges.ROOT_MINERAL_UPTAKE_RATE,
            GeneRanges.STORAGE_MULTIPLIER, GeneRanges.STRESS_UPTAKE_CUT,
            GeneRanges.GROWTH_SAFETY_FACTOR,
            GeneRanges.STRESS_GROWTH_SLOWDOWN, GeneRanges.STRESS_ENERGY_PER_NODE,
            GeneRanges.STRESS_WATER_PER_NODE, GeneRanges.STRESS_WATER_WILT_FACTOR,
            GeneRanges.NORMAL_REGROW_CHANCE, GeneRanges.STRESS_REGROW_CHANCE,
            GeneRanges.ROOT_GROWTH_SLOWDOWN,
            GeneRanges.FRUIT_CHANCE, GeneRanges.FRUIT_MATURITY_AGE,
            GeneRanges.SEED_COST_ENERGY, GeneRanges.SEED_COST_WATER,
            GeneRanges.SEED_COST_MINERALS, GeneRanges.MIN_SEED_LIGHT,
            GeneRanges.SEED_MIN_WAITING_TICKS,
            GeneRanges.MAX_ORGANISM_AGE, GeneRanges.MATURITY_FRACTION,
            GeneRanges.MATURITY_MIN_NODES,
            GeneRanges.POST_MATURITY_GROWTH_SLOWDOWN,
            GeneRanges.WEIGHT_F, GeneRanges.WEIGHT_SUB,
            GeneRanges.WEIGHT_L, GeneRanges.WEIGHT_PM,
            GeneRanges.BRACKET_SIZE_DECAY, GeneRanges.BRACKET_MUTATION_CHANCE,
            GeneRanges.STRUCTURAL_MUTATION_CHANCE,
        };
        for (GeneRanges.Range r : all) {
            assertThat(r.min).isLessThan(r.max);
        }
    }

    @Test
    void defaultGenomeValues_areWithinTheirRanges() {
        EpigeneticChromosome e = new EpigeneticChromosome();
        assertThat(e.leafMaxAge).isBetween((int) GeneRanges.LEAF_MAX_AGE.min, (int) GeneRanges.LEAF_MAX_AGE.max);
        assertThat(e.minLeafLight).isBetween(GeneRanges.MIN_LEAF_LIGHT.min, GeneRanges.MIN_LEAF_LIGHT.max);
        assertThat(e.leafPhotosynthesisRate).isBetween(GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.min, GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.max);
        assertThat(e.rootWaterUptakeRate).isBetween(GeneRanges.ROOT_WATER_UPTAKE_RATE.min, GeneRanges.ROOT_WATER_UPTAKE_RATE.max);
        assertThat(e.rootMineralUptakeRate).isBetween(GeneRanges.ROOT_MINERAL_UPTAKE_RATE.min, GeneRanges.ROOT_MINERAL_UPTAKE_RATE.max);
        assertThat(e.storageMultiplier).isBetween(GeneRanges.STORAGE_MULTIPLIER.min, GeneRanges.STORAGE_MULTIPLIER.max);
        assertThat(e.stressUptakeCut).isBetween(GeneRanges.STRESS_UPTAKE_CUT.min, GeneRanges.STRESS_UPTAKE_CUT.max);
        assertThat(e.growthSafetyFactor).isBetween(GeneRanges.GROWTH_SAFETY_FACTOR.min, GeneRanges.GROWTH_SAFETY_FACTOR.max);
        assertThat(e.stressGrowthSlowdown).isBetween(GeneRanges.STRESS_GROWTH_SLOWDOWN.min, GeneRanges.STRESS_GROWTH_SLOWDOWN.max);
        assertThat(e.stressEnergyPerNode).isBetween(GeneRanges.STRESS_ENERGY_PER_NODE.min, GeneRanges.STRESS_ENERGY_PER_NODE.max);
        assertThat(e.stressWaterPerNode).isBetween(GeneRanges.STRESS_WATER_PER_NODE.min, GeneRanges.STRESS_WATER_PER_NODE.max);
        assertThat(e.waterStressWiltFactor).isBetween(GeneRanges.STRESS_WATER_WILT_FACTOR.min, GeneRanges.STRESS_WATER_WILT_FACTOR.max);
        assertThat(e.normalRegrowChance).isBetween(GeneRanges.NORMAL_REGROW_CHANCE.min, GeneRanges.NORMAL_REGROW_CHANCE.max);
        assertThat(e.stressRegrowChance).isBetween(GeneRanges.STRESS_REGROW_CHANCE.min, GeneRanges.STRESS_REGROW_CHANCE.max);
        assertThat(e.rootGrowthSlowdown).isBetween(GeneRanges.ROOT_GROWTH_SLOWDOWN.min, GeneRanges.ROOT_GROWTH_SLOWDOWN.max);
        assertThat(e.fruitChance).isBetween(GeneRanges.FRUIT_CHANCE.min, GeneRanges.FRUIT_CHANCE.max);
        assertThat(e.fruitMaturityAge).isBetween((int) GeneRanges.FRUIT_MATURITY_AGE.min, (int) GeneRanges.FRUIT_MATURITY_AGE.max);
        assertThat(e.seedCostEnergy).isBetween(GeneRanges.SEED_COST_ENERGY.min, GeneRanges.SEED_COST_ENERGY.max);
        assertThat(e.seedCostWater).isBetween(GeneRanges.SEED_COST_WATER.min, GeneRanges.SEED_COST_WATER.max);
        assertThat(e.seedCostMinerals).isBetween(GeneRanges.SEED_COST_MINERALS.min, GeneRanges.SEED_COST_MINERALS.max);
        assertThat(e.seedMinWaitingTicks).isBetween((int) GeneRanges.SEED_MIN_WAITING_TICKS.min, (int) GeneRanges.SEED_MIN_WAITING_TICKS.max);
        assertThat(e.maxOrganismAge).isBetween((int) GeneRanges.MAX_ORGANISM_AGE.min, (int) GeneRanges.MAX_ORGANISM_AGE.max);
        assertThat(e.maturityFraction).isBetween(GeneRanges.MATURITY_FRACTION.min, GeneRanges.MATURITY_FRACTION.max);
        assertThat(e.maturityMinNodes).isBetween((int) GeneRanges.MATURITY_MIN_NODES.min, (int) GeneRanges.MATURITY_MIN_NODES.max);
        assertThat(e.postMaturityGrowthSlowdown).isBetween(GeneRanges.POST_MATURITY_GROWTH_SLOWDOWN.min, GeneRanges.POST_MATURITY_GROWTH_SLOWDOWN.max);
    }
}
