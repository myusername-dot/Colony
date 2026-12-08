package io.github.colony.environment;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Профиль рельефа: мягкие холмы на суше, рябь на дне, одна граница
 * вода/суша без внутренних водоёмов.
 */
class WorldTerrainTest {

    private static WorldTerrain terrain(long seed) {
        return new WorldTerrain(new WorldSettings(), new Random(seed));
    }

    @Test
    void heightsStayInWorldBounds() {
        for (long seed = 1; seed <= 20; seed++) {
            WorldTerrain t = terrain(seed);
            for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
                assertThat(t.heightAt(x))
                    .as("seed %d, x %d", seed, x)
                    .isBetween(WorldSettings.SOIL_Y_MIN, WorldSettings.TERRAIN_MAX_Y);
            }
        }
    }

    @Test
    void waterAndLandAreSeparatedByOneShore() {
        WorldSettings settings = new WorldSettings();
        int level = settings.currentWaterHeight;
        WorldTerrain t = terrain(7);

        assertThat(t.shoreX()).isBetween(1, WorldSettings.WORLD_WIDTH - 1);
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            if (x < t.shoreX()) {
                assertThat(t.heightAt(x))
                    .as("океан слева от берега, x=%d", x)
                    .isLessThanOrEqualTo(level - 1);
            } else {
                assertThat(t.heightAt(x))
                    .as("суша справа от берега, x=%d", x)
                    .isGreaterThanOrEqualTo(level + 1);
            }
        }
    }

    @Test
    void plateauHasSoftHills() {
        WorldTerrain t = terrain(7);
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int x = 200; x < WorldSettings.WORLD_WIDTH; x++) {
            min = Math.min(min, t.heightAt(x));
            max = Math.max(max, t.heightAt(x));
        }
        assertThat(max - min)
            .as("на плато есть перепад высот")
            .isGreaterThanOrEqualTo(2);
        assertThat(max)
            .as("холмы поднимаются выше базового плато")
            .isGreaterThan(WorldSettings.SOIL_Y_MAX);
    }

    @Test
    void sameSeed_sameProfile_differentSeed_differs() {
        WorldTerrain a = terrain(42);
        WorldTerrain b = terrain(42);
        WorldTerrain c = terrain(43);

        assertThat(a.heights()).containsExactly(b.heights());
        assertThat(a.heights()).as("разные seed — разный рисунок").isNotEqualTo(c.heights());
    }

    @Test
    void baseHeightIsMonotoneAndWithinRange() {
        float previous = -1f;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            float h = WorldTerrain.baseHeight(x);
            assertThat(h).isBetween((float) WorldSettings.SOIL_Y_MIN,
                (float) WorldSettings.SOIL_Y_MAX);
            assertThat(h).isGreaterThanOrEqualTo(previous);
            previous = h;
        }
    }
}
