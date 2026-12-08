// src/test/java/io/github/colony/organism/tree/LeafTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class LeafTest {

    private Leaf newLeaf(TestWorld tw) {
        return new Leaf(tw.tree.root, 5, 6, Direction.up(), tw.genome);
    }

    // ================= updateEfficiency =================

    @Test
    void efficiency_young_growsLinearly() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        Leaf leaf = newLeaf(tw);
        // Границы берём из генома: они мутируемые, константы в тесте — источник
        // ложных падений при подборе параметров.
        int maturity = tw.genome.epigenetics.leafMaturityAge();

        leaf.age = 0; leaf.updateEfficiency(tw.genome);
        assertThat(leaf.efficiency).isEqualTo(0f);

        int half = Math.max(1, maturity / 2);
        leaf.age = half; leaf.updateEfficiency(tw.genome);
        assertThat(leaf.efficiency).isCloseTo((float) half / maturity, within(0.001f));

        leaf.age = maturity; leaf.updateEfficiency(tw.genome);
        assertThat(leaf.efficiency).isEqualTo(1f);
    }

    @Test
    void efficiency_peak_isFlat() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        Leaf leaf = newLeaf(tw);
        int maturity = tw.genome.epigenetics.leafMaturityAge();
        int peakEnd = tw.genome.epigenetics.leafPeakEndAge();

        for (int age : new int[]{maturity, (maturity + peakEnd) / 2, peakEnd - 1}) {
            leaf.age = age;
            leaf.updateEfficiency(tw.genome);
            assertThat(leaf.efficiency).as("age " + age).isEqualTo(1f);
        }
    }

    @Test
    void efficiency_old_declinesToZero() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        Leaf leaf = newLeaf(tw);
        int peakEnd = tw.genome.epigenetics.leafPeakEndAge();
        int maxAge = tw.genome.epigenetics.leafMaxAge;
        int middle = (peakEnd + maxAge) / 2;

        leaf.age = peakEnd; leaf.updateEfficiency(tw.genome);
        assertThat(leaf.efficiency).isEqualTo(1f);

        leaf.age = middle; leaf.updateEfficiency(tw.genome);
        float expected = 1f - (float) (middle - peakEnd) / Math.max(1, maxAge - peakEnd);
        assertThat(leaf.efficiency).isCloseTo(expected, within(0.001f));

        leaf.age = maxAge; leaf.updateEfficiency(tw.genome);
        assertThat(leaf.efficiency).isEqualTo(0f);
    }

    @Test
    void isDead_atMaxAge() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        Leaf leaf = newLeaf(tw);

        leaf.age = leaf.maxAge - 1;
        assertThat(leaf.isDead()).isFalse();

        leaf.age = leaf.maxAge;
        assertThat(leaf.isDead()).isTrue();
    }
}
