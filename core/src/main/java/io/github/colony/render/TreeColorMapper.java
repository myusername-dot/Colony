package io.github.colony.render;

import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.genome.EpigeneticChromosome;
import io.github.colony.organism.genome.GeneRanges;
import io.github.colony.organism.genome.Genome;
import io.github.colony.organism.genome.StructuralChromosome;

/**
 * Маппинг генома → float-RGB. Без создания Color (GC-friendly).
 * <p>
 * Три семантических канала для ствола:
 * <ul>
 *   <li>R — «агрессивность роста» (weightF);</li>
 *   <li>G — «долголетие» (maxOrganismAge);</li>
 *   <li>B — «инвестиции в размножение» (seedCost*).</li>
 * </ul>
 * Для листа:
 * <ul>
 *   <li>R — светолюбие (minLeafLight);</li>
 *   <li>G — фотосинтез (leafPhotosynthesisRate);</li>
 *   <li>B — долговечность листа (leafMaxAge).</li>
 * </ul>
 * <p>
 * Все методы пишут в {@code out[0..2]}, alpha — в {@code out[3]} (обычно 1f).
 */
public final class TreeColorMapper {

    private TreeColorMapper() {}

    /** Цвет ствола (WOOD). Пишет 3 float в out. */
    public static void trunkColor(Genome g, int age, WorldSettings.TreeColorMode mode, float[] out) {
        switch (mode) {
            case LEGACY:     legacyColor(out);      break;
            case SEMANTIC:   semanticTrunk(g, out); break;
            case ALL_PARAMS: hashColor(g, out);     break;
            case AGE:        ageColor(g, age, out); break;
            case LINEAGE:    lineageColor(g, out);  break;
        }
        out[3] = 1f;
    }

    /** Базовый цвет «здорового» листа (без wilt). */
    public static void leafBaseColor(Genome g, WorldSettings.TreeColorMode mode, float[] out) {
        if (mode == WorldSettings.TreeColorMode.LEGACY) {
            out[0] = 0.2f;
            out[1] = 0.9f;
            out[2] = 0.2f;
        } else if (mode == WorldSettings.TreeColorMode.SEMANTIC) {
            EpigeneticChromosome e = g.epigenetics;
            float sun = GeneRanges.MIN_LEAF_LIGHT.normalize(e.minLeafLight);
            float photo = GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.normalize(e.leafPhotosynthesisRate);
            float lifespan = GeneRanges.LEAF_MAX_AGE.normalize(e.leafMaxAge);

            out[0] = 0.15f + 0.35f * sun;
            out[1] = 0.35f + 0.45f * photo;
            out[2] = 0.10f + 0.15f * lifespan;
        } else {
            // В остальных режимах база — цвет ствола с осветлением
            trunkColor(g, 0, mode, out);
            out[0] = 0.5f + 0.5f * out[0];
            out[1] = 0.5f + 0.5f * out[1];
            out[2] = 0.2f + 0.3f * out[2];
        }
        out[3] = 1f;
    }

    // ================= CHANNELS =================

    private static void legacyColor(float[] out) {
        out[0] = 1f;
        out[1] = 0.3f;
        out[2] = 0.15f;
    }

    private static void semanticTrunk(Genome g, float[] out) {
        EpigeneticChromosome e = g.epigenetics;
        StructuralChromosome s = g.structure;

        //float growth = GeneRanges.WEIGHT_F.normalize(s.weightF);
        float growth = GeneRanges.STRESS_GROWTH_SLOWDOWN.normalize(e.stressGrowthSlowdown);
        //float lifespan = GeneRanges.MAX_ORGANISM_AGE.normalize(e.maxOrganismAge);
        float lifespan = GeneRanges.MATURITY_FRACTION.normalize(e.maturityFraction);
        float seedTotal = e.seedCostEnergy + e.seedCostWater + e.seedCostMinerals;
        float reproduction = (seedTotal - 20f) / (400f - 20f);
        if (reproduction < 0f) reproduction = 0f;
        if (reproduction > 1f) reproduction = 1f;

        out[0] = 0.30f + 0.65f * growth;        // 0.30..0.95
        out[1] = 0.20f + 0.70f * lifespan;      // 0.20..0.90
        out[2] = 0.25f + 0.55f * reproduction;  // 0.25..0.80
    }

    private static void ageColor(Genome g, int age, float[] out) {
        float t = age / (float) Math.max(1, g.epigenetics.maxOrganismAge);
        if (t > 1f) t = 1f;
        out[0] = 0.15f + 0.75f * t;
        out[1] = 0.10f + 0.70f * t;
        out[2] = 0.10f + 0.65f * t;
    }

    private static void lineageColor(Genome g, float[] out) {
        int h = g.uuid.hashCode();
        hueToRgb((h & 0xFFFF) / 65535f, 0.7f, 0.85f, out);
    }

    /** Хеш всех мутируемых параметров → HSV → RGB. */
    private static void hashColor(Genome g, float[] out) {
        int hash = 1;
        // Структурные
        hash = hash * 31 + Float.floatToIntBits(g.structure.weightF);
        hash = hash * 31 + Float.floatToIntBits(g.structure.weightSUB);
        hash = hash * 31 + Float.floatToIntBits(g.structure.weightL);
        hash = hash * 31 + Float.floatToIntBits(g.structure.weightPM);
        hash = hash * 31 + Float.floatToIntBits(g.structure.bracketSizeDecay);
        hash = hash * 31 + Float.floatToIntBits(g.structure.bracketMutationChance);
        // Эпигенетические (все MUTATING-поля)
        EpigeneticChromosome e = g.epigenetics;
        hash = hash * 31 + e.leafMaxAge;
        hash = hash * 31 + Float.floatToIntBits(e.minLeafLight);
        hash = hash * 31 + Float.floatToIntBits(e.leafPhotosynthesisRate);
        hash = hash * 31 + Float.floatToIntBits(e.rootWaterUptakeRate);
        hash = hash * 31 + Float.floatToIntBits(e.rootMineralUptakeRate);
        hash = hash * 31 + Float.floatToIntBits(e.storageMultiplier);
        hash = hash * 31 + Float.floatToIntBits(e.stressUptakeCut);
        hash = hash * 31 + Float.floatToIntBits(e.growthSafetyFactor);
        hash = hash * 31 + Float.floatToIntBits(e.stressGrowthSlowdown);
        hash = hash * 31 + Float.floatToIntBits(e.stressEnergyPerNode);
        hash = hash * 31 + Float.floatToIntBits(e.stressWaterPerNode);
        hash = hash * 31 + Float.floatToIntBits(e.stressMineralPerNode);
        hash = hash * 31 + Float.floatToIntBits(e.waterStressWiltFactor);
        hash = hash * 31 + Float.floatToIntBits(e.normalRegrowChance);
        hash = hash * 31 + Float.floatToIntBits(e.stressRegrowChance);
        hash = hash * 31 + Float.floatToIntBits(e.rootGrowthSlowdown);
        hash = hash * 31 + Float.floatToIntBits(e.fruitChance);
        hash = hash * 31 + e.fruitMaturityAge;
        hash = hash * 31 + Float.floatToIntBits(e.seedCostEnergy);
        hash = hash * 31 + Float.floatToIntBits(e.seedCostWater);
        hash = hash * 31 + Float.floatToIntBits(e.seedCostMinerals);
        //hash = hash * 31 + Float.floatToIntBits(e.minSeedLight);
        hash = hash * 31 + e.seedMinWaitingTicks;
        hash = hash * 31 + e.maxOrganismAge;
        hash = hash * 31 + Float.floatToIntBits(e.maturityFraction);
        hash = hash * 31 + e.maturityMinNodes;
        hash = hash * 31 + Float.floatToIntBits(e.postMaturityGrowthSlowdown);

        float hue = (hash & 0xFFFFFF) / (float) 0xFFFFFF;
        hueToRgb(hue, 0.7f, 0.85f, out);
    }

    /** HSV (h ∈ [0,1), s, v ∈ [0,1]) → RGB в out. Без аллокаций. */
    private static void hueToRgb(float h, float s, float v, float[] out) {
        if (s <= 0f) { out[0] = out[1] = out[2] = v; return; }
        float hh = h * 6f;
        int i = (int) hh;
        float f = hh - i;
        float p = v * (1f - s);
        float q = v * (1f - s * f);
        float t = v * (1f - s * (1f - f));
        switch (i % 6) {
            case 0: out[0] = v; out[1] = t; out[2] = p; break;
            case 1: out[0] = q; out[1] = v; out[2] = p; break;
            case 2: out[0] = p; out[1] = v; out[2] = t; break;
            case 3: out[0] = p; out[1] = q; out[2] = v; break;
            case 4: out[0] = t; out[1] = p; out[2] = v; break;
            default: out[0] = v; out[1] = p; out[2] = q; break;
        }
    }
}
