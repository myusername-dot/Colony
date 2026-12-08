// src/test/java/io/github/colony/organism/tree/ResourcePoolTest.java
package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResourcePoolTest {

    @Test
    void constructor_setsFields() {
        ResourcePool p = new ResourcePool(10f, 20f, 30f);
        assertThat(p.energy).isEqualTo(10f);
        assertThat(p.water).isEqualTo(20f);
        assertThat(p.minerals).isEqualTo(30f);
    }

    @Test
    void empty_returnsZeros() {
        ResourcePool p = ResourcePool.empty();
        assertThat(p.energy).isZero();
        assertThat(p.water).isZero();
        assertThat(p.minerals).isZero();
    }

    @Test
    void trySpend_sufficient_returnsTrueAndDeducts() {
        ResourcePool p = new ResourcePool(100f, 200f, 300f);
        assertThat(p.trySpend(10f, 20f, 30f)).isTrue();
        assertThat(p.energy).isEqualTo(90f);
        assertThat(p.water).isEqualTo(180f);
        assertThat(p.minerals).isEqualTo(270f);
    }

    @Test
    void trySpend_exact_returnsTrueAndZeroes() {
        ResourcePool p = new ResourcePool(10f, 20f, 30f);
        assertThat(p.trySpend(10f, 20f, 30f)).isTrue();
        assertThat(p.energy).isZero();
        assertThat(p.water).isZero();
        assertThat(p.minerals).isZero();
    }

    @Test
    void trySpend_insufficientEnergy_noChange() {
        ResourcePool p = new ResourcePool(5f, 100f, 100f);
        assertThat(p.trySpend(10f, 1f, 1f)).isFalse();
        assertThat(p.energy).isEqualTo(5f);
        assertThat(p.water).isEqualTo(100f);
        assertThat(p.minerals).isEqualTo(100f);
    }

    @Test
    void trySpend_insufficientWater_noChange() {
        ResourcePool p = new ResourcePool(100f, 5f, 100f);
        assertThat(p.trySpend(1f, 10f, 1f)).isFalse();
        assertThat(p.water).isEqualTo(5f);
    }

    @Test
    void trySpend_insufficientMinerals_noChange() {
        ResourcePool p = new ResourcePool(100f, 100f, 5f);
        assertThat(p.trySpend(1f, 1f, 10f)).isFalse();
        assertThat(p.minerals).isEqualTo(5f);
    }

    @Test
    void add_accumulates() {
        ResourcePool p = new ResourcePool(10f, 20f, 30f);
        p.add(5f, 10f, 15f);
        assertThat(p.energy).isEqualTo(15f);
        assertThat(p.water).isEqualTo(30f);
        assertThat(p.minerals).isEqualTo(45f);
    }

    @Test
    void isEmpty_allZero_returnsTrue() {
        assertThat(ResourcePool.empty().isEmpty()).isTrue();
    }

    @Test
    void isEmpty_anyPositive_returnsFalse() {
        assertThat(new ResourcePool(0f, 0f, 0.01f).isEmpty()).isFalse();
        assertThat(new ResourcePool(0.01f, 0f, 0f).isEmpty()).isFalse();
        assertThat(new ResourcePool(0f, 0.01f, 0f).isEmpty()).isFalse();
    }

    @Test
    void isEmpty_allNegative_returnsTrue() {
        assertThat(new ResourcePool(-1f, -1f, -1f).isEmpty()).isTrue();
    }

    @Test
    void copy_isIndependent() {
        ResourcePool p = new ResourcePool(10f, 20f, 30f);
        ResourcePool c = p.copy();
        c.energy = 999f;
        assertThat(p.energy).isEqualTo(10f);
        assertThat(c.energy).isEqualTo(999f);
    }

    @Test
    void seedStartingPool_matchesGenomeCosts() {
        Genome g = Genome.defaultGenome();
        ResourcePool p = ResourcePool.seedStartingPool(g);
        assertThat(p.energy).isEqualTo(g.epigenetics.seedCostEnergy);
        assertThat(p.water).isEqualTo(g.epigenetics.seedCostWater);
        assertThat(p.minerals).isEqualTo(g.epigenetics.seedCostMinerals);
    }
}
