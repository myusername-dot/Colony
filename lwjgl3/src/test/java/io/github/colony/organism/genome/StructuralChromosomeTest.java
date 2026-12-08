// src/test/java/io/github/colony/organism/genome/StructuralChromosomeTest.java
package io.github.colony.organism.genome;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class StructuralChromosomeTest {

    @Test
    void copy_isIndependent() {
        StructuralChromosome s = new StructuralChromosome();
        s.aerialRules.put('X', "FX");
        s.weightF = 5f;

        StructuralChromosome copy = s.copy();
        copy.weightF = 99f;
        copy.aerialRules.put('X', "XYZ");

        assertThat(s.weightF).isEqualTo(5f);
        assertThat(s.aerialRules.get('X')).isEqualTo("FX");
    }

    // ================= mutate: no-mutation path =================

    @Test
    void mutate_noMutation_returnsNone() {
        StructuralChromosome s = new StructuralChromosome();
        StructuralChromosome target = s.copy();
        Random noMutation = new Random() {
            @Override public float nextFloat() { return 1.0f; } // >= 0.2
        };
        StructuralChromosome.Outcome o = s.mutate(target, noMutation);
        assertThat(o.mutated).isFalse();
        assertThat(o.ruleResult).isNull();
        assertThat(o.geneName).isNull();
    }

    // ================= mutate: gene path (forced) =================

    @Test
    void mutate_forcedGenePath_changesExactlyOneGene() {
        StructuralChromosome s = new StructuralChromosome();
        s.weightF = 5f;
        StructuralChromosome target = s.copy();
        Random force = new Random() {
            int call = 0;
            @Override public float nextFloat() { return 0.1f; } // mutation + gene
            @Override public int nextInt(int bound) { return 0; } // → weightF
            @Override public double nextGaussian() { return 0.5; }
        };
        StructuralChromosome.Outcome o = s.mutate(target, force);
        assertThat(o.mutated).isTrue();
        assertThat(o.geneName).isEqualTo("weightF");
        assertThat(o.newGeneValue).isNotEqualTo(o.oldGeneValue);
    }

    // ================= mutate: rule path (forced) =================

    @Test
    void mutate_forcedRulePath_changesRule() {
        StructuralChromosome s = Genome.defaultGenome().structure;
        StructuralChromosome target = s.copy();

        // Два вызова nextFloat() управляют развилкой:
        //   call #1: gate  (< 0.2  → проходим)
        //   call #2: rule  (>= 0.25 → mutateRule)
        //   call #3+: внутри RuleMutator (любое, 0.5 — безопасно)
        int[] calls = {0};
        Random force = new Random() {
            @Override public float nextFloat() {
                calls[0]++;
                if (calls[0] == 1) return 0.18f;  // gate pass
                if (calls[0] == 2) return 0.30f;  // rule path
                return 0.5f;                       // внутри substitute/substituteChar
            }
            @Override public boolean nextBoolean() { return false; }   // aerial
            @Override public int    nextInt(int b){ return 0; }        // SUBSTITUTE
            @Override public double nextGaussian(){ return 0.5; }
        };

        StructuralChromosome.Outcome o = s.mutate(target, force);
        assertThat(o.mutated).isTrue();
        assertThat(o.ruleResult).isNotNull();
        assertThat(o.geneName).isNull();
    }

    // ================= mutate: invariants =================

    @Test
    void mutate_geneValuesStayInRange() {
        StructuralChromosome s = new StructuralChromosome();
        Random rnd = new Random(42);
        for (int i = 0; i < 10_000; i++) {
            StructuralChromosome target = s.copy();
            s.mutate(target, rnd);
            assertThat(target.weightF).isBetween(GeneRanges.WEIGHT_F.min, GeneRanges.WEIGHT_F.max);
            assertThat(target.weightSUB).isBetween(GeneRanges.WEIGHT_SUB.min, GeneRanges.WEIGHT_SUB.max);
            assertThat(target.weightL).isBetween(GeneRanges.WEIGHT_L.min, GeneRanges.WEIGHT_L.max);
            assertThat(target.weightPM).isBetween(GeneRanges.WEIGHT_PM.min, GeneRanges.WEIGHT_PM.max);
            assertThat(target.bracketSizeDecay)
                .isBetween(GeneRanges.BRACKET_SIZE_DECAY.min, GeneRanges.BRACKET_SIZE_DECAY.max);
            assertThat(target.bracketMutationChance)
                .isBetween(GeneRanges.BRACKET_MUTATION_CHANCE.min, GeneRanges.BRACKET_MUTATION_CHANCE.max);
            assertThat(target.structuralMutationChance)
                .isBetween(GeneRanges.STRUCTURAL_MUTATION_CHANCE.min,
                    GeneRanges.STRUCTURAL_MUTATION_CHANCE.max);
        }
    }

    /**
     * Контракт «GeneRanges — единственный источник границ»: при большом
     * положительном гауссиане мутатор должен упереться ровно в GeneRanges.max,
     * а не в своё захардкоженное число.
     */
    @Test
    void mutate_geneUpperBounds_matchGeneRanges() {
        assertThat(forcedGeneMax(0)).isEqualTo(GeneRanges.WEIGHT_F.max);
        assertThat(forcedGeneMax(1)).isEqualTo(GeneRanges.WEIGHT_SUB.max);
        assertThat(forcedGeneMax(2)).isEqualTo(GeneRanges.WEIGHT_L.max);
        assertThat(forcedGeneMax(3)).isEqualTo(GeneRanges.WEIGHT_PM.max);
        assertThat(forcedGeneMax(4)).isEqualTo(GeneRanges.BRACKET_SIZE_DECAY.max);
        assertThat(forcedGeneMax(5)).isEqualTo(GeneRanges.BRACKET_MUTATION_CHANCE.max);
        assertThat(forcedGeneMax(6)).isEqualTo(GeneRanges.STRUCTURAL_MUTATION_CHANCE.max);
    }

    /** Принудительно выбрать ген {@code choice} и сдвинуть его вверх до clamp. */
    private static float forcedGeneMax(int choice) {
        StructuralChromosome s = new StructuralChromosome();
        StructuralChromosome target = s.copy();
        Random force = new Random() {
            @Override public float nextFloat() { return 0.1f; } // gate + gene path
            @Override public int nextInt(int bound) { return choice; }
            @Override public double nextGaussian() { return 1000.0; }
        };
        StructuralChromosome.Outcome o = s.mutate(target, force);
        assertThat(o.geneName).as("gene path must be forced").isNotNull();
        return o.newGeneValue;
    }

    @Test
    void mutate_geneNameIsOneOfKnown() {
        Set<String> known = new HashSet<>();
        known.add("weightF");
        known.add("weightSUB");
        known.add("weightL");
        known.add("weightPM");
        known.add("bracketSizeDecay");
        known.add("bracketMutationChance");
        known.add("structuralMutationChance");

        StructuralChromosome s = new StructuralChromosome();
        Random rnd = new Random(42);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            StructuralChromosome target = s.copy();
            StructuralChromosome.Outcome o = s.mutate(target, rnd);
            if (o.geneName != null) {
                assertThat(known).contains(o.geneName);
                seen.add(o.geneName);
            }
        }
        assertThat(seen.size()).as("должны встретиться разные гены").isGreaterThanOrEqualTo(2);
    }

    @Test
    void mutate_gateRate_roughlyMatchesConstant() {
        // Используем ЗАПОЛНЕННЫЕ правила, иначе mutateRule всегда none.
        StructuralChromosome s = Genome.defaultGenome().structure;
        Random rnd = new Random(42);
        int mutated = 0;
        int total = 20_000;
        for (int i = 0; i < total; i++) {
            if (s.mutate(s.copy(), rnd).mutated) mutated++;
        }
        float rate = (float) mutated / total;

        // Gate rate = STRUCTURAL_MUTATION_CHANCE (0.2). Effective rate ниже,
        // т.к. часть gate-passed мутаций оказываются нейтральными
        // (substitute на тот же символ, RuleMutator вернул null, и т.п.).
        // Ожидаем ~0.10–0.20; допускаем широкий коридор.
        assertThat(rate)
            .as("effective rate должно быть > 0 и <= gate chance")
            .isBetween(0.05f, MutationConfig.STRUCTURAL_MUTATION_CHANCE);
    }

    @Test
    void mutate_outcomeAtLeastOneOfRuleOrGene() {
        StructuralChromosome s = Genome.defaultGenome().structure;  // populated rules
        Random rnd = new Random(42);
        int ruleCount = 0, geneCount = 0, noneCount = 0;
        for (int i = 0; i < 2000; i++) {
            StructuralChromosome target = s.copy();
            StructuralChromosome.Outcome o = s.mutate(target, rnd);
            if (!o.mutated)                noneCount++;
            else if (o.ruleResult != null) ruleCount++;
            else if (o.geneName != null)   geneCount++;
        }
        assertThat(ruleCount).as("rule mutations").isGreaterThan(0);
        assertThat(geneCount).as("gene mutations").isGreaterThan(0);
        assertThat(noneCount).as("no mutations").isGreaterThan(0);
    }
}
