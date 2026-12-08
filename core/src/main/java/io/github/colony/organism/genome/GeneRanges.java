package io.github.colony.organism.genome;

import java.util.Random;

/**
 * Диапазоны мутируемых генов. Единый источник правды:
 * используется и в {@link EpigeneticChromosome#buildMutators}, и в
 * {@link io.github.colony.render.TreeColorMapper} для нормализации в [0..1].
 * <p>
 * delta в мутациях передаётся отдельно (исторически она «привязана» к полю),
 * но при желании можно вынести сюда же.
 */
public final class GeneRanges {

    private GeneRanges() {}

    public static class Range {

        public final float min;
        public final float max;

        public Range(float min, float max) {
            this.min = min;
            this.max = max;
        }

        /** Применить мутацию к int-значению (гаусс × delta, clamp). */
        public int mutateInt(int value, float delta, Random rnd) {
            float factor = (float) rnd.nextGaussian() * delta;
            return Math.max((int) min, Math.min((int) max, Math.round(value + factor)));
        }

        /** Применить мутацию к float-значению (гаусс × delta, clamp). */
        public float mutateFloat(float value, float delta, Random rnd) {
            float factor = (float) rnd.nextGaussian() * delta;
            return Math.max(min, Math.min(max, value + factor));
        }

        /** Нормализовать значение в [0..1]. */
        public float normalize(float value) {
            if (max <= min) return 0.5f;
            float t = (value - min) / (max - min);
            return t < 0f ? 0f : Math.min(t, 1f);
        }
    }

    // ================= EPIGENETIC =================

    public static final Range LEAF_MAX_AGE                 = new Range(20, 200);
    public static final Range MIN_LEAF_LIGHT               = new Range(0.05f, 1f);
    public static final Range LEAF_PHOTOSYNTHESIS_RATE     = new Range(0.5f, 12f);

    public static final Range ROOT_WATER_UPTAKE_RATE       = new Range(0.02f, 1f);
    public static final Range ROOT_MINERAL_UPTAKE_RATE     = new Range(0.02f, 5f);

    /** Во сколько раз целевой запас выше порога стресса на узел (1..8). */
    public static final Range STORAGE_MULTIPLIER           = new Range(1f, 8f);
    /** Доля целевого запаса, снимаемая при полном энергетическом стрессе. */
    public static final Range STRESS_UPTAKE_CUT            = new Range(0f, 0.9f);
    /** Доля пула, которую можно тратить на рост за тик (риск/агрессивность). */
    public static final Range GROWTH_SAFETY_FACTOR         = new Range(0.05f, 0.5f);

    public static final Range STRESS_GROWTH_SLOWDOWN       = new Range(0.0f, 0.95f);
    public static final Range STRESS_ENERGY_PER_NODE       = new Range(0.0f, 1f);
    public static final Range STRESS_WATER_PER_NODE        = new Range(0.0f, 2f);
    public static final Range STRESS_MINERAL_PER_NODE      = new Range(0.0f, 0.9f);
    public static final Range STRESS_WATER_WILT_FACTOR = new Range(0.05f, 0.8f);
    public static final Range STRESS_REGROW_CHANCE         = new Range(0.0f, 1f);
    public static final Range NORMAL_REGROW_CHANCE         = new Range(0.0f, 0.5f);
    public static final Range ROOT_GROWTH_SLOWDOWN         = new Range(0.0f, 0.8f);

    public static final Range FRUIT_CHANCE                 = new Range(0.05f, 0.8f);
    public static final Range FRUIT_MATURITY_AGE           = new Range(5, 60);
    public static final Range SEED_COST_ENERGY             = new Range(5, 200);
    public static final Range SEED_COST_WATER              = new Range(5, 100);
    public static final Range SEED_COST_MINERALS           = new Range(5, 100);
    public static final Range MIN_SEED_LIGHT               = new Range(0, 1);
    public static final Range SEED_MIN_WAITING_TICKS       = new Range(5, 50);

    public static final Range MAX_ORGANISM_AGE             = new Range(50, 1200);
    public static final Range MATURITY_FRACTION            = new Range(0.1f, 0.7f);
    public static final Range MATURITY_MIN_NODES           = new Range(5, 200);
    public static final Range POST_MATURITY_GROWTH_SLOWDOWN = new Range(0, 0.9f);

    // ================= STRUCTURAL =================
    //
    // Границы должны совпадать с тем, что реально применяет
    // StructuralChromosome.mutateOneGene(): это единственный источник правды
    // для мутаций, нормализации цветов и контрактных тестов.
    // Значения ниже — текущая настроенная эволюционная оболочка, а не
    // «красивые круглые числа»: менять их нужно осознанно, вместе с тестами.

    public static final Range WEIGHT_F                     = new Range(1, 9);
    public static final Range WEIGHT_SUB                   = new Range(1, 9);
    public static final Range WEIGHT_L                     = new Range(3, 9);
    public static final Range WEIGHT_PM                    = new Range(1, 9);
    public static final Range BRACKET_SIZE_DECAY           = new Range(0.1f, 0.9f);
    public static final Range BRACKET_MUTATION_CHANCE      = new Range(0.1f, 0.7f);

    /**
     * Диапазон гена {@link StructuralChromosome#structuralMutationChance}.
     * Выводится из {@link MutationConfig}, чтобы база и разброс не дублировались.
     */
    public static final Range STRUCTURAL_MUTATION_CHANCE = new Range(
        MutationConfig.STRUCTURAL_MUTATION_CHANCE * (1f - MutationConfig.STRUCTURAL_MUTATION_CHANCE_SPREAD),
        MutationConfig.STRUCTURAL_MUTATION_CHANCE * (1f + MutationConfig.STRUCTURAL_MUTATION_CHANCE_SPREAD));
}
