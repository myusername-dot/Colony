// src/test/java/io/github/colony/render/TreeColorMapperTest.java
package io.github.colony.render;

import io.github.colony.environment.WorldSettings.TreeColorMode;
import io.github.colony.organism.genome.GeneRanges;
import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TreeColorMapperTest {

    private static float[] newBuf() { return new float[4]; }

    /** Контракт канала «инвестиции в размножение»: сумма seedCost → полоса 0..1. */
    private static float reproduction(Genome g) {
        float total = g.epigenetics.seedCostEnergy
            + g.epigenetics.seedCostWater + g.epigenetics.seedCostMinerals;
        return Math.max(0f, Math.min(1f, (total - 20f) / 380f));
    }

    /** Ожидаемые каналы ствола, посчитанные из GeneRanges, а не из констант. */
    private static float[] expectedTrunk(Genome g) {
        float growth = GeneRanges.STRESS_GROWTH_SLOWDOWN.normalize(g.epigenetics.stressGrowthSlowdown);
        float lifespan = GeneRanges.MATURITY_FRACTION.normalize(g.epigenetics.maturityFraction);
        return new float[]{
            0.30f + 0.65f * growth,
            0.20f + 0.70f * lifespan,
            0.25f + 0.55f * reproduction(g)
        };
    }

    // ================= trunkColor: LEGACY =================

    @Test
    void trunkColor_legacy_fixedColor() {
        float[] out = newBuf();
        TreeColorMapper.trunkColor(Genome.defaultGenome(), 0, TreeColorMode.LEGACY, out);

        assertThat(out[0]).isEqualTo(1f);
        assertThat(out[1]).isEqualTo(0.3f);
        assertThat(out[2]).isEqualTo(0.15f);
        assertThat(out[3]).isEqualTo(1f);
    }

    // ================= trunkColor: SEMANTIC =================

    @Test
    void trunkColor_semantic_midValues() {
        Genome g = Genome.defaultGenome();
        float[] expected = expectedTrunk(g);

        float[] out = newBuf();
        TreeColorMapper.trunkColor(g, 0, TreeColorMode.SEMANTIC, out);

        assertThat(out[0]).isCloseTo(expected[0], within(0.001f));
        assertThat(out[1]).isCloseTo(expected[1], within(0.001f));
        assertThat(out[2]).isCloseTo(expected[2], within(0.001f));
        assertThat(out[3]).isEqualTo(1f);
    }

    @Test
    void trunkColor_semantic_extremeLow() {
        Genome g = Genome.defaultGenome();
        g.epigenetics.stressGrowthSlowdown = GeneRanges.STRESS_GROWTH_SLOWDOWN.min;
        g.epigenetics.maturityFraction = GeneRanges.MATURITY_FRACTION.min;
        g.epigenetics.seedCostEnergy = GeneRanges.SEED_COST_ENERGY.min;
        g.epigenetics.seedCostWater = GeneRanges.SEED_COST_WATER.min;
        g.epigenetics.seedCostMinerals = GeneRanges.SEED_COST_MINERALS.min;

        float[] out = newBuf();
        TreeColorMapper.trunkColor(g, 0, TreeColorMode.SEMANTIC, out);

        assertThat(out[0]).isCloseTo(0.30f, within(0.01f));
        assertThat(out[1]).isCloseTo(0.20f, within(0.01f));
        assertThat(out[2]).isCloseTo(0.25f, within(0.01f));
    }

    @Test
    void trunkColor_semantic_extremeHigh() {
        Genome g = Genome.defaultGenome();
        g.epigenetics.stressGrowthSlowdown = GeneRanges.STRESS_GROWTH_SLOWDOWN.max;
        g.epigenetics.maturityFraction = GeneRanges.MATURITY_FRACTION.max;
        g.epigenetics.seedCostEnergy = GeneRanges.SEED_COST_ENERGY.max;
        g.epigenetics.seedCostWater = GeneRanges.SEED_COST_WATER.max;
        g.epigenetics.seedCostMinerals = GeneRanges.SEED_COST_MINERALS.max;

        float[] out = newBuf();
        TreeColorMapper.trunkColor(g, 0, TreeColorMode.SEMANTIC, out);

        assertThat(out[0]).isCloseTo(0.95f, within(0.01f));
        assertThat(out[1]).isCloseTo(0.90f, within(0.01f));
        assertThat(out[2]).isCloseTo(0.80f, within(0.01f));
    }

    // ================= trunkColor: AGE =================

    @Test
    void trunkColor_age_atZero_isDark() {
        Genome g = Genome.defaultGenome();
        g.epigenetics.maxOrganismAge = 200;

        float[] out = newBuf();
        TreeColorMapper.trunkColor(g, 0, TreeColorMode.AGE, out);

        assertThat(out[0]).isEqualTo(0.15f);
        assertThat(out[1]).isEqualTo(0.10f);
        assertThat(out[2]).isEqualTo(0.10f);
    }

    @Test
    void trunkColor_age_atMax_isBright() {
        Genome g = Genome.defaultGenome();
        g.epigenetics.maxOrganismAge = 200;

        float[] out = newBuf();
        TreeColorMapper.trunkColor(g, 200, TreeColorMode.AGE, out);

        assertThat(out[0]).isEqualTo(0.90f);
        assertThat(out[1]).isEqualTo(0.80f);
        assertThat(out[2]).isEqualTo(0.75f);
    }

    @Test
    void trunkColor_age_aboveMaxClamps() {
        Genome g = Genome.defaultGenome();
        g.epigenetics.maxOrganismAge = 200;

        float[] out = newBuf();
        TreeColorMapper.trunkColor(g, 10000, TreeColorMode.AGE, out);

        assertThat(out[0]).isEqualTo(0.90f);
    }

    // ================= trunkColor: LINEAGE / ALL_PARAMS =================

    @Test
    void trunkColor_lineage_deterministic() {
        Genome g1 = Genome.defaultGenome();
        Genome g2 = g1.copy();

        float[] a = newBuf();
        float[] b = newBuf();
        TreeColorMapper.trunkColor(g1, 0, TreeColorMode.LINEAGE, a);
        TreeColorMapper.trunkColor(g2, 0, TreeColorMode.LINEAGE, b);

        assertThat(a[0]).isEqualTo(b[0]);
        assertThat(a[1]).isEqualTo(b[1]);
        assertThat(a[2]).isEqualTo(b[2]);
    }

    @Test
    void trunkColor_allParams_deterministic() {
        Genome g1 = Genome.defaultGenome();
        Genome g2 = g1.copy();

        float[] a = newBuf();
        float[] b = newBuf();
        TreeColorMapper.trunkColor(g1, 0, TreeColorMode.ALL_PARAMS, a);
        TreeColorMapper.trunkColor(g2, 0, TreeColorMode.ALL_PARAMS, b);

        assertThat(a[0]).isEqualTo(b[0]);
        assertThat(a[1]).isEqualTo(b[1]);
        assertThat(a[2]).isEqualTo(b[2]);
    }

    // ================= leafBaseColor =================

    @Test
    void leafBase_legacy_isGreen() {
        float[] out = newBuf();
        TreeColorMapper.leafBaseColor(Genome.defaultGenome(), TreeColorMode.LEGACY, out);

        assertThat(out[0]).isEqualTo(0.2f);
        assertThat(out[1]).isEqualTo(0.9f);
        assertThat(out[2]).isEqualTo(0.2f);
        assertThat(out[3]).isEqualTo(1f);
    }

    @Test
    void leafBase_semantic_channelsFromEpi() {
        Genome g = Genome.defaultGenome();
        float sun = GeneRanges.MIN_LEAF_LIGHT.normalize(g.epigenetics.minLeafLight);
        float photo = GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.normalize(g.epigenetics.leafPhotosynthesisRate);
        float lifespan = GeneRanges.LEAF_MAX_AGE.normalize(g.epigenetics.leafMaxAge);

        float[] out = newBuf();
        TreeColorMapper.leafBaseColor(g, TreeColorMode.SEMANTIC, out);

        assertThat(out[0]).isCloseTo(0.15f + 0.35f * sun, within(0.001f));
        assertThat(out[1]).isCloseTo(0.35f + 0.45f * photo, within(0.001f));
        assertThat(out[2]).isCloseTo(0.10f + 0.15f * lifespan, within(0.001f));
    }

    @Test
    void leafBase_allModes_haveAlphaOne() {
        Genome g = Genome.defaultGenome();
        for (TreeColorMode mode : TreeColorMode.values()) {
            float[] out = newBuf();
            TreeColorMapper.leafBaseColor(g, mode, out);
            assertThat(out[3]).as("mode " + mode).isEqualTo(1f);
        }
    }

    // ================= hueToRgb (via reflection) =================

    private static void hueToRgb(float h, float s, float v, float[] out) throws Exception {
        Method m = TreeColorMapper.class.getDeclaredMethod("hueToRgb",
            float.class, float.class, float.class, float[].class);
        m.setAccessible(true);
        m.invoke(null, h, s, v, out);
    }

    @Test
    void hueToRgb_red() throws Exception {
        float[] out = newBuf();
        hueToRgb(0f, 1f, 1f, out);
        assertThat(out[0]).isCloseTo(1f, within(0.001f));
        assertThat(out[1]).isCloseTo(0f, within(0.001f));
        assertThat(out[2]).isCloseTo(0f, within(0.001f));
    }

    @Test
    void hueToRgb_yellow() throws Exception {
        float[] out = newBuf();
        hueToRgb(1f / 6f, 1f, 1f, out);
        assertThat(out[0]).isCloseTo(1f, within(0.001f));
        assertThat(out[1]).isCloseTo(1f, within(0.001f));
        assertThat(out[2]).isCloseTo(0f, within(0.001f));
    }

    @Test
    void hueToRgb_green() throws Exception {
        float[] out = newBuf();
        hueToRgb(1f / 3f, 1f, 1f, out);
        assertThat(out[0]).isCloseTo(0f, within(0.001f));
        assertThat(out[1]).isCloseTo(1f, within(0.001f));
        assertThat(out[2]).isCloseTo(0f, within(0.001f));
    }

    @Test
    void hueToRgb_cyan() throws Exception {
        float[] out = newBuf();
        hueToRgb(0.5f, 1f, 1f, out);
        assertThat(out[0]).isCloseTo(0f, within(0.001f));
        assertThat(out[1]).isCloseTo(1f, within(0.001f));
        assertThat(out[2]).isCloseTo(1f, within(0.001f));
    }

    @Test
    void hueToRgb_blue() throws Exception {
        float[] out = newBuf();
        hueToRgb(2f / 3f, 1f, 1f, out);
        assertThat(out[0]).isCloseTo(0f, within(0.001f));
        assertThat(out[1]).isCloseTo(0f, within(0.001f));
        assertThat(out[2]).isCloseTo(1f, within(0.001f));
    }

    @Test
    void hueToRgb_grayWhenSaturationZero() throws Exception {
        float[] out = newBuf();
        hueToRgb(0.3f, 0f, 0.5f, out);
        assertThat(out[0]).isEqualTo(0.5f);
        assertThat(out[1]).isEqualTo(0.5f);
        assertThat(out[2]).isEqualTo(0.5f);
    }
}
