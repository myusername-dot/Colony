// src/test/java/io/github/colony/environment/EnvironmentTileSeedsCountTest.java
package io.github.colony.envtest;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvironmentTileSeedsCountTest {

    @Test
    void newTile_hasZeroSeeds() {
        Assertions.assertThat(new EnvironmentTile().getSeedsCount()).isZero();
    }

    @Test
    void canAddSeed_initiallyTrue() {
        assertThat(new EnvironmentTile().canAddSeed()).isTrue();
    }

    @Test
    void canAddSeed_atMax_returnsFalse() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        for (int i = 0; i < EnvironmentTile.MAX_SEEDS_PER_TILE; i++) {
            assertTrue(world.authority().tryAddSeed(0, 0));
        }
        assertFalse(world.authority().tryAddSeed(0, 0));
    }

    @Test
    void increment_incrementsByOne() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        assertTrue(world.authority().tryAddSeed(0, 0));
        assertThat(world.getTile(0, 0).getSeedsCount()).isEqualTo(1);
        assertTrue(world.authority().tryAddSeed(0, 0));
        assertThat(world.getTile(0, 0).getSeedsCount()).isEqualTo(2);
    }

    @Test
    void increment_atMax_returnsFalse() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        for (int i = 0; i < EnvironmentTile.MAX_SEEDS_PER_TILE; i++) {
            assertTrue(world.authority().tryAddSeed(0, 0));
        }
        assertFalse(() -> world.authority().tryAddSeed(0, 0));
    }

    @Test
    void decrement_decrementsByOne() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        assertTrue(world.authority().tryAddSeed(0, 0));
        assertTrue(world.authority().tryAddSeed(0, 0));
        world.authority().removeSeed(0, 0);
        assertThat(world.getTile(0, 0).getSeedsCount()).isEqualTo(1);
    }

    @Test
    void decrement_atZero_throws() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        assertThatThrownBy(() -> world.authority().removeSeed(0, 0))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("already 0");
    }

    @Test
    void incrementThenDecrement_backToZero() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        assertTrue(world.authority().tryAddSeed(0, 0));
        world.authority().removeSeed(0, 0);
        assertThat(world.getTile(0, 0).getSeedsCount()).isZero();
        assertThat(world.getTile(0, 0).canAddSeed()).isTrue();
    }
}
