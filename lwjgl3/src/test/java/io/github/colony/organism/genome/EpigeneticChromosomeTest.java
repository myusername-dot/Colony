package io.github.colony.organism.genome;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Objects;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class EpigeneticChromosomeTest {

    private EpigeneticChromosome mutateCopy(EpigeneticChromosome original, Random rnd) {
        EpigeneticChromosome copy = original.copy();
        original.mutate(copy, rnd);
        return copy;
    }

    @Test
    void mutate_doesNotReturnSameInstance() {
        EpigeneticChromosome original = new EpigeneticChromosome();
        EpigeneticChromosome mutated = original.copy();
        Random rnd = new Random(42);
        for (int i = 0; i < 1000; i++) {
            if (original.mutate(mutated, rnd)) break;
        }
        assertThat(mutated).isNotSameAs(original);
    }

    @Test
    void mutate_preservesFIXEDFields() {
        EpigeneticChromosome original = new EpigeneticChromosome();
        EpigeneticChromosome mutated = original.copy();
        Random rnd = new Random(42);
        for (int i = 0; i < 1000; i++) {
            if (original.mutate(mutated, rnd)) break;
        }
        assertThat(mutated.maxLeavesPerNode).isEqualTo(original.maxLeavesPerNode);
        assertThat(mutated.growCostEnergy).isEqualTo(original.growCostEnergy);
        assertThat(mutated.leafUpkeepEnergy).isEqualTo(original.leafUpkeepEnergy);
        assertThat(mutated.neighborUptakePenalty).isEqualTo(original.neighborUptakePenalty);
        assertThat(mutated.regrowDelay).isEqualTo(original.regrowDelay);
    }

    @Test
    void mutate_allFieldsInRange() {
        Random rnd = new Random(42);
        EpigeneticChromosome original = new EpigeneticChromosome();
        for (int i = 0; i < 1000; i++) {
            EpigeneticChromosome m = mutateCopy(original, rnd);
            assertThat(m.leafMaxAge).isBetween((int) GeneRanges.LEAF_MAX_AGE.min, (int) GeneRanges.LEAF_MAX_AGE.max);
            assertThat(m.minLeafLight).isBetween(GeneRanges.MIN_LEAF_LIGHT.min, GeneRanges.MIN_LEAF_LIGHT.max);
            assertThat(m.leafPhotosynthesisRate).isBetween(GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.min, GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.max);
            assertThat(m.rootWaterUptakeRate).isBetween(GeneRanges.ROOT_WATER_UPTAKE_RATE.min, GeneRanges.ROOT_WATER_UPTAKE_RATE.max);
            assertThat(m.rootMineralUptakeRate).isBetween(GeneRanges.ROOT_MINERAL_UPTAKE_RATE.min, GeneRanges.ROOT_MINERAL_UPTAKE_RATE.max);
            assertThat(m.storageMultiplier).isBetween(GeneRanges.STORAGE_MULTIPLIER.min, GeneRanges.STORAGE_MULTIPLIER.max);
            assertThat(m.stressUptakeCut).isBetween(GeneRanges.STRESS_UPTAKE_CUT.min, GeneRanges.STRESS_UPTAKE_CUT.max);
            assertThat(m.growthSafetyFactor).isBetween(GeneRanges.GROWTH_SAFETY_FACTOR.min, GeneRanges.GROWTH_SAFETY_FACTOR.max);
            assertThat(m.stressGrowthSlowdown).isBetween(GeneRanges.STRESS_GROWTH_SLOWDOWN.min, GeneRanges.STRESS_GROWTH_SLOWDOWN.max);
            assertThat(m.stressEnergyPerNode).isBetween(GeneRanges.STRESS_ENERGY_PER_NODE.min, GeneRanges.STRESS_ENERGY_PER_NODE.max);
            assertThat(m.stressWaterPerNode).isBetween(GeneRanges.STRESS_WATER_PER_NODE.min, GeneRanges.STRESS_WATER_PER_NODE.max);
            assertThat(m.waterStressWiltFactor).isBetween(GeneRanges.STRESS_WATER_WILT_FACTOR.min, GeneRanges.STRESS_WATER_WILT_FACTOR.max);
            assertThat(m.normalRegrowChance).isBetween(GeneRanges.NORMAL_REGROW_CHANCE.min, GeneRanges.NORMAL_REGROW_CHANCE.max);
            assertThat(m.stressRegrowChance).isBetween(GeneRanges.STRESS_REGROW_CHANCE.min, GeneRanges.STRESS_REGROW_CHANCE.max);
            assertThat(m.rootGrowthSlowdown).isBetween(GeneRanges.ROOT_GROWTH_SLOWDOWN.min, GeneRanges.ROOT_GROWTH_SLOWDOWN.max);
            assertThat(m.fruitChance).isBetween(GeneRanges.FRUIT_CHANCE.min, GeneRanges.FRUIT_CHANCE.max);
            assertThat(m.fruitMaturityAge).isBetween((int) GeneRanges.FRUIT_MATURITY_AGE.min, (int) GeneRanges.FRUIT_MATURITY_AGE.max);
            assertThat(m.seedCostEnergy).isBetween(GeneRanges.SEED_COST_ENERGY.min, GeneRanges.SEED_COST_ENERGY.max);
            assertThat(m.seedCostWater).isBetween(GeneRanges.SEED_COST_WATER.min, GeneRanges.SEED_COST_WATER.max);
            assertThat(m.seedCostMinerals).isBetween(GeneRanges.SEED_COST_MINERALS.min, GeneRanges.SEED_COST_MINERALS.max);
            assertThat(m.seedMinWaitingTicks).isBetween((int) GeneRanges.SEED_MIN_WAITING_TICKS.min, (int) GeneRanges.SEED_MIN_WAITING_TICKS.max);
            assertThat(m.maxOrganismAge).isBetween((int) GeneRanges.MAX_ORGANISM_AGE.min, (int) GeneRanges.MAX_ORGANISM_AGE.max);
            assertThat(m.maturityFraction).isBetween(GeneRanges.MATURITY_FRACTION.min, GeneRanges.MATURITY_FRACTION.max);
            assertThat(m.maturityMinNodes).isBetween((int) GeneRanges.MATURITY_MIN_NODES.min, (int) GeneRanges.MATURITY_MIN_NODES.max);
            assertThat(m.postMaturityGrowthSlowdown).isBetween(GeneRanges.POST_MATURITY_GROWTH_SLOWDOWN.min, GeneRanges.POST_MATURITY_GROWTH_SLOWDOWN.max);
        }
    }

    @Test
    void mutate_normalRegrowChanceNeverExceedsStress() {
        Random rnd = new Random(42);
        for (int i = 0; i < 1000; i++) {
            EpigeneticChromosome m = mutateCopy(new EpigeneticChromosome(), rnd);
            assertThat(m.normalRegrowChance)
                .as("stress >= normal")
                .isLessThanOrEqualTo(m.stressRegrowChance);
        }
    }

    @Test
    void mutate_eventuallyChangesFields() {
        Random rnd = new Random(42);
        EpigeneticChromosome original = new EpigeneticChromosome();
        boolean anyChange = false;
        for (int i = 0; i < 1000; i++) {
            EpigeneticChromosome m = mutateCopy(original, rnd);  // ← возвращённая копия
            if (m.maxOrganismAge != original.maxOrganismAge
                || m.leafMaxAge != original.leafMaxAge
                || m.seedCostEnergy != original.seedCostEnergy) {
                anyChange = true;
                break;
            }
        }
        assertThat(anyChange).as("хотя бы одна мутация затронула проверяемые поля").isTrue();
    }

    @Test
    void mutate_organismMutationRateIsAboutPercent() {
        Random rnd = new Random(42);
        EpigeneticChromosome original = new EpigeneticChromosome();
        int mutants = 0;
        int total = 10_000;
        for (int i = 0; i < total; i++) {
            EpigeneticChromosome copy = original.copy();
            if (original.mutate(copy, rnd)) mutants++;
        }
        float rate = (float) mutants / total;
        assertThat(rate).as("ORGANISM_MUTATION_CHANCE ≈30Percent").isBetween(
            MutationConfig.ORGANISM_MUTATION_CHANCE * 0.8f,
            MutationConfig.ORGANISM_MUTATION_CHANCE * 1.2f
        );
    }

    @Test
    void mutate_returnsFalse_whenNoMutation() {
        // Если ORGANISM_MUTATION_CHANCE=0.1, ~90% вызовов — false
        Random rnd = new Random(42);
        EpigeneticChromosome original = new EpigeneticChromosome();
        int noMutation = 0;
        for (int i = 0; i < 1000; i++) {
            EpigeneticChromosome copy = original.copy();
            if (!original.mutate(copy, rnd)) noMutation++;
        }
        assertThat(noMutation).isGreaterThan((int) (MutationConfig.ORGANISM_MUTATION_CHANCE * 0.8f * 1000f));  // ~900 из 1000
    }

    private boolean allFieldsEqual(EpigeneticChromosome a, EpigeneticChromosome b) throws IllegalAccessException {
        for (Field f : EpigeneticChromosome.class.getDeclaredFields()) {
            if (f.isSynthetic() || Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            if (!Objects.equals(f.get(a), f.get(b))) return false;
        }
        return true;
    }

    @Test
    void mutate_deterministicWithSeed() {
        EpigeneticChromosome a = mutateCopy(new EpigeneticChromosome(), new Random(42));
        EpigeneticChromosome b = mutateCopy(new EpigeneticChromosome(), new Random(42));
        assertThat(a.leafMaxAge).isEqualTo(b.leafMaxAge);
        assertThat(a.seedCostEnergy).isEqualTo(b.seedCostEnergy);
        assertThat(a.maxOrganismAge).isEqualTo(b.maxOrganismAge);
    }

    @Test
    void mutate_leafPeakEndAgeAlwaysLessThanMaxAge() {
        // peakFraction fixed, но leafMaxAge мутирует — надо убедиться,
        // что leafPeakEndAge() всегда < leafMaxAge
        Random rnd = new Random(42);
        for (int i = 0; i < 1000; i++) {
            EpigeneticChromosome m = mutateCopy(new EpigeneticChromosome(), rnd);
            assertThat(m.leafPeakEndAge()).isLessThan(m.leafMaxAge);
        }
    }

    @Test
    void mutate_fruitMaturityAgeBoundedBySeedCost() {
        Random rnd = new Random(42);
        for (int i = 0; i < 1000; i++) {
            EpigeneticChromosome m = mutateCopy(new EpigeneticChromosome(), rnd);
            float expectedMaturity = m.seedCostEnergy / 3f;
            int minMaturity = (int) Math.max(5, expectedMaturity / 2f);   // половина ожидаемого
            int maxMaturity = (int) Math.max(5, expectedMaturity * 2f);   // в два раза больше ожидаемого
            assertThat(m.fruitMaturityAge)
                .as("fruitMaturityAge >= seedCostEnergy/6 (half of expected)")
                .isGreaterThanOrEqualTo(minMaturity);
            assertThat(m.fruitMaturityAge)
                .as("fruitMaturityAge <= 2 * (seedCostEnergy/3)")
                .isLessThanOrEqualTo(maxMaturity);
        }
    }
}
