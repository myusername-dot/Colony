// src/test/java/io/github/colony/simulationengine/SimulationEngineTest.java
package io.github.colony.simulationengine;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.random.RandomSource;
import io.github.colony.simulationengine.analytics.StructureMutationLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SimulationEngineTest {

    @TempDir
    Path tmp;

    @AfterEach
    void closeWriter() {
        StructureMutationLogger.close();
    }

    private SimulationEngine newEngine() {
        return new SimulationEngine(new WorldSettings(),
            new RandomSource(42L), tmp.toString());
    }

    // ================= getTile границы =================

    @Test
    void getTile_outOfBounds_returnsNull() {
        SimulationEngine e = newEngine();
        assertThat(e.getTile(-1, 0)).isNull();
        assertThat(e.getTile(0, -1)).isNull();
        assertThat(e.getTile(WorldSettings.WORLD_WIDTH, 0)).isNull();
        assertThat(e.getTile(0, WorldSettings.WORLD_HEIGHT)).isNull();
    }

    @Test
    void getTile_inBounds_returnsTile() {
        SimulationEngine e = newEngine();
        assertThat(e.getTile(0, 0)).isNotNull();
        assertThat(e.getTile(WorldSettings.WORLD_WIDTH - 1,
            WorldSettings.WORLD_HEIGHT - 1)).isNotNull();
    }

    @Test
    void getWidthAndHeight_matchSettings() {
        SimulationEngine e = newEngine();
        assertThat(e.getWidth()).isEqualTo(WorldSettings.WORLD_WIDTH);
        assertThat(e.getHeight()).isEqualTo(WorldSettings.WORLD_HEIGHT);
    }

    // ================= initStaticWorldStructure =================

    @Test
    void constructor_spawnsTestTree() {
        SimulationEngine e = newEngine();
        assertThat(e.getTrees()).isNotEmpty();
    }

    @Test
    void constructor_rootTileOccupiedByTree() {
        SimulationEngine e = newEngine();
        int rootX = e.getTrees().get(0).root.gridX;
        int rootY = e.getTrees().get(0).root.gridY;
        EnvironmentTile tile = e.getTile(rootX, rootY);
        assertThat(tile).isNotNull();
        assertThat(tile.getOccupantNode()).isSameAs(e.getTrees().get(0).root);
    }

    /**
     * Рельеф: дно не выше уровня, суша — непрерывный участок справа от океана,
     * а на плато есть мягкие холмы, а не линейка.
     */
    @Test
    void terrain_keepsOceanFloorLandAndHills() {
        SimulationEngine e = newEngine();
        EnvironmentTile[][] grid = e.getEnvGrid();
        int level = WorldSettings.OCEAN_LEVEL_MIN
            + (WorldSettings.OCEAN_LEVEL_MAX - WorldSettings.OCEAN_LEVEL_MIN) / 2;

        boolean landStarted = false;
        int landMin = Integer.MAX_VALUE;
        int landMax = Integer.MIN_VALUE;
        int plateauMin = Integer.MAX_VALUE;
        int plateauMax = Integer.MIN_VALUE;

        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            int top = -1;
            for (int y = WorldSettings.WORLD_HEIGHT - 1; y >= 0; y--) {
                if (grid[x][y].isSoil) { top = y; break; }
            }
            assertThat(top)
                .as("колонка %d должна иметь почву", x)
                .isBetween(WorldSettings.SOIL_Y_MIN, WorldSettings.TERRAIN_MAX_Y);

            if (top >= level + 1) {
                landStarted = true;
                landMin = Math.min(landMin, top);
                landMax = Math.max(landMax, top);
                if (x >= 200) {
                    plateauMin = Math.min(plateauMin, top);
                    plateauMax = Math.max(plateauMax, top);
                }
            } else {
                assertThat(landStarted)
                    .as("вода не должна встречаться правее суши (x=%d, top=%d)", x, top)
                    .isFalse();
                assertThat(top).as("дно слева от берега").isLessThan(level);
            }
        }

        assertThat(landStarted).as("на карте должна быть суша").isTrue();
        assertThat(landMin).as("первая суша — над водой").isGreaterThan(level);
        assertThat(landMax).as("холмы поднимаются выше базового плато")
            .isGreaterThan(WorldSettings.SOIL_Y_MAX);
        assertThat(plateauMax - plateauMin)
            .as("на плато должны быть мягкие холмы, а не плоская линейка")
            .isGreaterThanOrEqualTo(2);
    }

    /**
     * Вторая граница: растительная зона начинается с первой суши правее
     * самого правого верхнего тайла океана на уровне воды.
     */
    @Test
    void plantZone_startsAtFirstLandRightOfOcean() {
        SimulationEngine e = newEngine();
        // Дефолтный уровень воды в конструкторе — середина диапазона
        int level = WorldSettings.OCEAN_LEVEL_MIN
            + (WorldSettings.OCEAN_LEVEL_MAX - WorldSettings.OCEAN_LEVEL_MIN) / 2;
        int expected = 0;
        for (int x = WorldSettings.WORLD_WIDTH - 1; x >= 0; x--) {
            EnvironmentTile tile = e.getTile(x, level);
            if (tile != null && !tile.isSoil) { expected = x + 1; break; }
        }

        assertThat(expected).isBetween(1, WorldSettings.WORLD_WIDTH - 1);
        assertThat(e.plantZoneMinX()).isEqualTo(expected);
        assertThat(e.getTile(expected, level).isSoil)
            .as("граница должна стоять на первой суше").isTrue();
        assertThat(e.getTile(expected - 1, level).isSoil)
            .as("слева от границы — океан").isFalse();
    }

    @Test
    void constructor_waterTilesBelowCurrentWaterHeight() {
        SimulationEngine e = newEngine();
        // Дефолтный currentWaterHeight = (MIN+MAX)/2 = 62
        int waterHeight = WorldSettings.OCEAN_LEVEL_MIN
            + (WorldSettings.OCEAN_LEVEL_MAX - WorldSettings.OCEAN_LEVEL_MIN) / 2;

        // Тайлы y <= waterHeight в воздушной зоне (x=0, beachLine=35) — вода
        // x=0: y=36..62 → вода, y=63..119 → воздух
        assertThat(e.getTile(0, 50).hasWater).isTrue();
        assertThat(e.getTile(0, 50).isSoil).isFalse();
        assertThat(e.getTile(0, 90).hasWater).isFalse();
    }

    // ================= updateStep =================

    @Test
    void updateStep_doesNotThrow() {
        SimulationEngine e = newEngine();
        for (int i = 0; i < 10; i++) e.updateStep();
    }

    @Test
    void updateStep_setsLightForAllTiles() {
        SimulationEngine e = newEngine();
        e.updateStep();

        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                float light = e.getTile(x, y).availableLight;
                assertThat(light)
                    .as("tile " + x + "," + y)
                    .isBetween(0f, 1.0f);
            }
        }
    }

    @Test
    void updateStep_leavesTreeAliveForFewTicks() {
        SimulationEngine e = newEngine();
        for (int i = 0; i < 5; i++) e.updateStep();

        assertThat(e.getTrees()).isNotEmpty();
        assertThat(e.getTrees().get(0).alive).isTrue();
    }

    @Test
    void updateStep_treeAgeIncrements() {
        SimulationEngine e = newEngine();
        int age0 = e.getTrees().get(0).age;

        for (int i = 0; i < 5; i++) e.updateStep();

        assertThat(e.getTrees().get(0).age).isEqualTo(age0 + 5);
    }

    // ================= spawnTestSeed =================

    @Test
    void spawnTestSeed_addsSeed() {
        SimulationEngine e = newEngine();
        assertThat(e.getSeeds()).isEmpty();

        e.spawnTestSeed();

        assertThat(e.getSeeds()).isNotEmpty();
    }

    @Test
    void spawnTestSeed_withoutTrees_noOp() {
        SimulationEngine e = newEngine();
        // Очищаем деревья, имитируя что их нет
        e.getTrees().clear();

        e.spawnTestSeed();

        assertThat(e.getSeeds()).isEmpty();
    }
}
