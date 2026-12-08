package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WaterCycle;
import io.github.colony.environment.WorldSettings;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Минералы почвы — замкнутый резервуар: нет регенерации, нет потерь.
 * Перемещение — только выщелачивание вниз с водой и мягкая ёмкость
 * (излишек расходится по соседям).
 */
class SoilMineralsTest {

    private static final int W = WorldSettings.WORLD_WIDTH;
    private static final int H = WorldSettings.WORLD_HEIGHT;

    private static EnvironmentTile[][] buildWorld() {
        EnvironmentTile[][] grid = new EnvironmentTile[W][H];
        for (int x = 0; x < W; x++) {
            float slope = (float) (W - x) / W * WorldSettings.BEACH_SLOPE;
            int beach = Math.max(WorldSettings.SOIL_Y_MIN,
                Math.min(WorldSettings.SOIL_Y_MAX, (int) (H - slope)));
            for (int y = 0; y < H; y++) {
                EnvironmentTile t = new EnvironmentTile();
                t.isSoil = y <= beach;
                t.maxWater = 1f;
                t.water = t.isSoil ? 0.3f : 0f;
                t.maxMinerals = 60f;
                t.availableMinerals = t.isSoil ? 30f : 0f;
                grid[x][y] = t;
            }
        }
        return grid;
    }

    private static int beachAt(int x) {
        float slope = (float) (W - x) / W * WorldSettings.BEACH_SLOPE;
        return Math.max(WorldSettings.SOIL_Y_MIN,
            Math.min(WorldSettings.SOIL_Y_MAX, (int) (H - slope)));
    }

    /**
     * Мёртвая левая зона (левее растительной границы, выше нижнего барьера)
     * не должна копить избыток: он выталкивается вправо, в первую живую
     * почву на том же уровне.
     */
    @Test
    void leftDeadZone_excessPushedRight() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        settings.oceanEvaporationRate = 0f;
        EnvironmentTile[][] grid = buildWorld();

        int level = settings.currentWaterHeight;
        int minX = W;
        for (int x = 0; x < W; x++) {
            if (beachAt(x) >= level) { minX = x; break; }
        }
        assertThat(minX).isBetween(1, W - 2);

        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        soil.setPlantZoneMinX(minX);

        int srcX = minX - 3;
        int srcY = beachAt(srcX) - 1;
        EnvironmentTile source = grid[srcX][srcY];
        assertThat(source.isSoil).isTrue();
        source.availableMinerals = 180f;

        int tgtX = -1;
        for (int x = minX; x < W; x++) {
            if (grid[x][srcY].isSoil) { tgtX = x; break; }
        }
        assertThat(tgtX).isGreaterThanOrEqualTo(0);
        float targetBefore = grid[tgtX][srcY].availableMinerals;
        float totalBefore = soil.totalActiveMinerals();

        soil.update();

        assertThat(source.availableMinerals)
            .as("избыток должен уйти из мёртвой зоны")
            .isLessThan(180f);
        assertThat(grid[tgtX][srcY].availableMinerals)
            .as("и появиться в первой живой почве справа")
            .isGreaterThan(targetBefore);
        assertThat(soil.totalActiveMinerals()).isCloseTo(totalBefore, within(5f));
    }

    @Test
    void noRegenerationOverManyTicks() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));

        float initial = soil.totalActiveMinerals();
        for (int i = 0; i < 300; i++) {
            soil.update();
        }

        // Допуск на float-дрейф: сумма ~213k по 300 тиков
        assertThat(soil.totalActiveMinerals()).isCloseTo(initial, within(5f));
    }

    @Test
    void softCapacity_spreadsExcess_toNeighbours_withoutLoss() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();

        // Находим колонку с достаточно толстой активной зоной
        int x = -1, top = -1;
        for (int cx = 0; cx < W && x < 0; cx++) {
            for (int y = H - 1; y > settings.soilFloorY() + 3; y--) {
                if (grid[cx][y].isSoil) { x = cx; top = y; break; }
            }
        }
        assertThat(x).isGreaterThanOrEqualTo(0);

        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        soil.update();                                   // выставит maxMinerals по горизонту

        EnvironmentTile overloaded = grid[x][top - 1];
        float max = overloaded.maxMinerals;
        overloaded.availableMinerals = max * 3f;

        float neighboursBefore = neighbours(grid, x, top - 1);
        float initial = soil.totalActiveMinerals();

        soil.update();
        soil.update();

        // допуск на float-дрейф при многократных переносах (~213k)
        assertThat(soil.totalActiveMinerals()).isCloseTo(initial, within(5f));
        assertThat(overloaded.availableMinerals).isLessThan(max * 3f);
        assertThat(neighbours(grid, x, top - 1)).isGreaterThan(neighboursBefore);
    }

    private static float neighbours(EnvironmentTile[][] grid, int x, int y) {
        float sum = 0f;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            int nx = x + d[0], ny = y + d[1];
            if (nx < 0 || nx >= W || ny < 0 || ny >= H) continue;
            if (grid[nx][ny].isSoil) sum += grid[nx][ny].availableMinerals;
        }
        return sum;
    }

    @Test
    void leaching_movesMineralsDownWithWater() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        settings.soilLeachingFactor = 3f;
        EnvironmentTile[][] grid = buildWorld();

        int x = -1, top = -1;
        for (int cx = 0; cx < W && x < 0; cx++) {
            for (int y = H - 1; y > settings.soilFloorY() + 1; y--) {
                if (grid[cx][y].isSoil && grid[cx][y - 1].isSoil) { x = cx; top = y; break; }
            }
        }
        assertThat(x).isGreaterThanOrEqualTo(0);

        // Верхний тайл мокрый и богат минералами, нижний — сухой и пустой
        grid[x][top].water = 1f;
        grid[x][top].availableMinerals = 50f;
        grid[x][top].horizon = io.github.colony.environment.SoilHorizon.HUMUS;
        grid[x][top - 1].water = 0f;
        grid[x][top - 1].availableMinerals = 0f;

        new SoilSystem(grid, settings, new WaterCycle(0f)).update();

        assertThat(grid[x][top - 1].availableMinerals).isGreaterThan(0f);
        assertThat(grid[x][top].availableMinerals).isLessThan(50f);
    }

    @Test
    void noLoss_whenAllTilesFull() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();

        // Всё забито под завязку
        for (int x = 0; x < W; x++) {
            for (int y = settings.soilFloorY() + 1; y < H; y++) {
                EnvironmentTile t = grid[x][y];
                if (t.isSoil) t.availableMinerals = t.maxMinerals;
            }
        }
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        float initial = soil.totalActiveMinerals();

        // Досыпаем сверху ещё
        int x = 150;
        for (int y = H - 1; y > settings.soilFloorY(); y--) {
            if (grid[x][y].isSoil) { grid[x][y].availableMinerals += 100f; break; }
        }
        float added = initial + 100f;

        soil.update();

        // допуск на float-дрейф при переносах
        assertThat(soil.totalActiveMinerals()).isCloseTo(added, within(2f));
    }
    /**
     * Самовосстановление профиля: если разбросать минералы случайно, за много
     * тиков без растений они сами выравниваются по насыщенности — почва
     * «лечится» диффузией, без всяких источников.
     */
    @Test
    void randomDistribution_restoresEvenProfile_withoutPlants() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();

        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        soil.update();                                   // выставит ёмкости

        // Случайно разбрасываем минералы по всей активной зоне
        java.util.Random rnd = new java.util.Random(42);
        for (int x = 0; x < W; x++) {
            for (int y = settings.soilFloorY() + 1; y < H; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) continue;
                tile.availableMinerals = rnd.nextFloat() * (tile.maxMinerals * 2f);
            }
        }

        float initial = soil.totalActiveMinerals();
        float spreadBefore = saturationStdDev(grid, settings);

        for (int i = 0; i < 3000; i++) {
            soil.update();
        }

        float spreadAfter = saturationStdDev(grid, settings);

        // Ничего не создано и не потеряно
        assertThat(soil.totalActiveMinerals()).isCloseTo(initial, within(5f));
        // Профиль стал заметно ровнее
        assertThat(spreadAfter).isLessThan(spreadBefore / 3f);
        assertThat(spreadAfter).isLessThan(0.25f);
    }

    /**
     * Большой излишек (≥ 3× ёмкости) выравнивается с соседями за один тик,
     * а не растекается десятками тиков.
     */
    @Test
    void bigExcess_equalizesWithNeighboursInOneTick() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        soil.update();

        // Ищем тайл, у которого есть соседи слева/справа в активной зоне
        int x = -1, y = -1;
        for (int cx = 1; cx < W - 1 && x < 0; cx++) {
            for (int cy = settings.soilFloorY() + 2; cy < H - 1; cy++) {
                if (grid[cx][cy].isSoil && grid[cx - 1][cy].isSoil && grid[cx + 1][cy].isSoil) {
                    x = cx;
                    y = cy;
                    break;
                }
            }
        }
        assertThat(x).isGreaterThan(0);

        grid[x][y].availableMinerals = 500f;
        grid[x - 1][y].availableMinerals = 0f;
        grid[x + 1][y].availableMinerals = 0f;

        soil.update();

        // Излишек разошёлся по соседям, а не остался в одном тайле
        assertThat(grid[x][y].availableMinerals).isLessThan(200f);
        assertThat(grid[x - 1][y].availableMinerals).isGreaterThan(10f);
        assertThat(grid[x + 1][y].availableMinerals).isGreaterThan(10f);
    }

    /**
     * Подводная почва — граница: излишек минералов из неё выталкивается
     * в активную почву, а не копится на уровне воды.
     */
    @Test
    void submergedSoil_pushesExcessToActiveSoil() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        soil.update();                                    // горизонты и ёмкости

        int x = 10;
        int y = settings.soilFloorY();
        grid[x][y].isSoil = true;
        grid[x][y].horizon = io.github.colony.environment.SoilHorizon.HUMUS;
        soil.updateSoilCapacity(grid[x][y]);
        soil.updateSoilMaxMinerals(grid[x][y]);
        grid[x][y].availableMinerals = 500f;

        float activeBefore = soil.totalActiveMinerals();
        soil.update();

        float cap = grid[x][y].horizon.startFraction * grid[x][y].maxMinerals;
        assertThat(grid[x][y].availableMinerals).isLessThanOrEqualTo(cap + 0.01f);
        assertThat(soil.totalActiveMinerals()).isGreaterThan(activeBefore);
    }

    /** Стандартное отклонение насыщенности по всем тайлам активной зоны. */
    private static float saturationStdDev(EnvironmentTile[][] grid, WorldSettings settings) {
        double sum = 0, sumSq = 0;
        int n = 0;
        for (int x = 0; x < W; x++) {
            for (int y = settings.soilFloorY() + 1; y < H; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil || tile.maxMinerals <= 0f) continue;
                double sat = tile.availableMinerals / tile.maxMinerals;
                sum += sat;
                sumSq += sat * sat;
                n++;
            }
        }
        if (n == 0) return 0f;
        double mean = sum / n;
        return (float) Math.sqrt(Math.max(0, sumSq / n - mean * mean));
    }
}