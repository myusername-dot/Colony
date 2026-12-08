package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WaterCycle;
import io.github.colony.environment.WorldSettings;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Отступление и возврат океана:
 * <ul>
 *   <li>минералы осушённого тайла не остаются в воздухе, а уходят в
 *       растворённый запас и возвращаются при затоплении;</li>
 *   <li>подъём уровня стоит воды на пропитку новой полосы почвы — это
 *       цена, которую движок обязан учитывать, иначе берег дребезжит.</li>
 * </ul>
 */
class OceanRecessionTest {

    private static final int W = WorldSettings.WORLD_WIDTH;
    private static final int H = WorldSettings.WORLD_HEIGHT;

    private static EnvironmentTile[][] flatWorld() {
        EnvironmentTile[][] grid = new EnvironmentTile[W][H];
        for (int x = 0; x < W; x++) {
            for (int y = 0; y < H; y++) {
                EnvironmentTile t = new EnvironmentTile();
                t.isSoil = y <= 60;
                t.maxWater = 8f;
                t.water = t.isSoil ? 8f : 0f;
                t.maxMinerals = 60f;
                t.availableMinerals = 0f;
                grid[x][y] = t;
            }
        }
        return grid;
    }

    private static WorldSettings drySettings(int waterHeight) {
        WorldSettings settings = new WorldSettings();
        settings.currentWaterHeight = waterHeight;
        settings.rainIntensity = 0f;
        settings.oceanEvaporationRate = 0f;
        settings.oceanGeothermalRate = 0f;
        return settings;
    }

    @Test
    void recededMinerals_goToDissolvedReserve_andComeBackOnFlood() {
        EnvironmentTile[][] grid = flatWorld();
        // Вода выше почвы (y=61..62) с растворёнными минералами.
        for (int x = 0; x < W; x++) {
            for (int y = 61; y <= 62; y++) {
                grid[x][y].hasWater = true;
                grid[x][y].availableMinerals = 5f;
            }
        }

        WorldSettings settings = drySettings(62);
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));

        // Океан отступил на один тайл: y=62 осушен.
        settings.currentWaterHeight = 61;
        soil.update();

        assertThat(soil.dissolvedOceanMinerals())
            .as("минералы осушённой полосы ушли в растворённый запас")
            .isEqualTo(W * 5f);
        for (int x = 0; x < W; x++) {
            assertThat(grid[x][62].hasWater).isFalse();
            assertThat(grid[x][62].availableMinerals)
                .as("в воздушном тайле минералов не осталось")
                .isZero();
        }

        // Океан вернулся: минералы возвращаются в воду, запас пуст.
        settings.currentWaterHeight = 62;
        soil.update();

        assertThat(soil.dissolvedOceanMinerals()).isZero();
        float waterMinerals = 0f;
        for (int x = 0; x < W; x++) waterMinerals += grid[x][62].availableMinerals;
        assertThat(waterMinerals)
            .as("в воду вернулось ровно столько, сколько было растворено")
            .isEqualTo(W * 5f);
    }

    @Test
    void floodCost_countsWaterNeededToSoakNewSoilBand() {
        EnvironmentTile[][] grid = new EnvironmentTile[W][H];
        for (int x = 0; x < W; x++) {
            for (int y = 0; y < H; y++) {
                EnvironmentTile t = new EnvironmentTile();
                t.maxWater = 8f;
                t.water = 0f;
                grid[x][y] = t;
            }
        }
        // Единственная колонка с почвой в новой полосе.
        grid[100][61].isSoil = true;
        grid[100][61].water = 2f;
        grid[100][62].isSoil = true;
        grid[100][62].water = 0f;

        SoilSystem soil = new SoilSystem(grid, drySettings(60), new WaterCycle(0f));

        assertThat(soil.floodCost(60, 61)).isEqualTo(6f);
        assertThat(soil.floodCost(60, 62)).isEqualTo(14f);
        assertThat(soil.floodCost(62, 60)).isZero();
    }
}
