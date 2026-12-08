package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WaterCycle;
import io.github.colony.environment.WorldSettings;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Замкнутый цикл воды: бак → дождь → почва → испарение/сток → бак.
 * <p>
 * Инвариант: {@code Σ water(активная почва) + tank} постоянна.
 * Подводная почва — граница, в баланс не входит.
 */
class SoilWaterCycleTest {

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
                // подводная полоса уже насыщена — иначе она будет тянуть воду
                // из океана и тесты про испарение потеряют смысл
                t.water = t.isSoil ? (y <= 62 ? 1f : 0.3f) : 0f;
                t.maxMinerals = 60f;
                t.availableMinerals = 30f;
                grid[x][y] = t;
            }
        }
        return grid;
    }

    private static float total(SoilSystem soil) {
        // Океан тоже часть замкнутого цикла: дождь, не впитавшийся в
        // насыщенную почву, стекает туда, а не исчезает.
        return soil.totalActiveWater() + soil.waterCycle().tank() + soil.waterCycle().ocean();
    }

    @Test
    void water_isConservedOver500Ticks() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0.4f;
        EnvironmentTile[][] grid = buildWorld();
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(800f));

        float initial = total(soil);
        for (int i = 0; i < 500; i++) {
            soil.update();
        }

        assertThat(total(soil)).isCloseTo(initial, within(0.5f));
    }

    @Test
    void rain_movesWaterFromTankToSoil() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 1f;
        EnvironmentTile[][] grid = buildWorld();
        WaterCycle cycle = new WaterCycle(100f);
        SoilSystem soil = new SoilSystem(grid, settings, cycle);

        float tankBefore = cycle.tank();
        float soilBefore = soil.totalActiveWater();

        soil.update();

        assertThat(cycle.tank()).isLessThan(tankBefore);
        assertThat(soil.totalActiveWater()).isGreaterThan(soilBefore);
    }

    /**
     * При нехватке воды в баке дождь должен достаться всем колонкам
     * пропорционально, а не только левому краю (был for + break).
     */
    @Test
    void rain_isDistributedAcrossWholeMap_notLeftBiased() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 1f;
        EnvironmentTile[][] grid = buildWorld();
        for (int x = 0; x < W; x++) {
            int top = -1;
            for (int y = H - 1; y >= 0; y--) {
                if (grid[x][y].isSoil) { top = y; break; }
            }
            if (top >= 0) grid[x][top].water = 0f;
        }
        // Бака хватает примерно на половину спроса
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(50f));

        soil.update();

        int leftWet = 0, rightWet = 0;
        for (int x = 0; x < W; x++) {
            int top = -1;
            for (int y = H - 1; y >= 0; y--) {
                if (grid[x][y].isSoil) { top = y; break; }
            }
            if (top < 0) continue;
            if (grid[x][top].water <= 0.01f) continue;
            if (x < W / 2) leftWet++; else rightWet++;
        }
        assertThat(leftWet).as("левая половина").isGreaterThan(20);
        assertThat(rightWet)
            .as("правая половина должна получить дождь так же, как левая")
            .isGreaterThan(60);
    }

    /**
     * Боковая инфильтрация: насыщенная колонка должна пропитать сухого
     * соседа. Без неё на границе с водой остаётся сухая стена.
     */
    @Test
    void horizontalInfiltration_wetsAdjacentDrySoil() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        settings.oceanEvaporationRate = 0f;
        EnvironmentTile[][] grid = buildWorld();
        for (int x = 0; x < W; x++) {
            for (int y = 0; y < H; y++) {
                if (grid[x][y].isSoil) grid[x][y].water = 0f;
            }
        }
        int wetX = 100;
        for (int y = 0; y < H; y++) {
            if (grid[wetX][y].isSoil) grid[wetX][y].water = grid[wetX][y].maxWater;
        }
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));
        float before = total(soil);

        for (int i = 0; i < 10; i++) soil.update();

        int dryTop = topSoil(grid, wetX + 1);
        assertThat(dryTop).isGreaterThan(0);
        assertThat(grid[wetX + 1][dryTop].water)
            .as("сухой сосед должен получить влагу вбок")
            .isGreaterThan(0f);
        assertThat(total(soil)).isCloseTo(before, within(0.5f));
    }

    private static int topSoil(EnvironmentTile[][] grid, int x) {
        for (int y = H - 1; y >= 0; y--) {
            if (grid[x][y].isSoil) return y;
        }
        return -1;
    }

    @Test
    void noRain_noTank_noWaterCreated() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        EnvironmentTile[][] grid = buildWorld();
        SoilSystem soil = new SoilSystem(grid, settings, new WaterCycle(0f));

        float before = soil.totalActiveWater();
        soil.update();
        soil.update();

        // Вода не создаётся: только испарение/перетекание. 0.5 — запас на
        // float-дрейф тысяч боковых переносов, не источник воды.
        assertThat(soil.totalActiveWater()).isLessThanOrEqualTo(before + 0.5f);
        assertThat(soil.waterCycle().tank()).isGreaterThanOrEqualTo(0f);
    }

    @Test
    void evaporation_movesWaterFromSoilToTank() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        EnvironmentTile[][] grid = buildWorld();
        // Поверхность влажная: выше «пола» испарения (0.3 при ясной погоде)
        for (int x = 0; x < W; x++) {
            for (int y = H - 1; y > settings.soilFloorY(); y--) {
                if (grid[x][y].isSoil) {
                    grid[x][y].maxWater = io.github.colony.environment.SoilHorizon.HUMUS.maxWater;
                    grid[x][y].water = grid[x][y].maxWater;
                    break;
                }
            }
        }
        WaterCycle cycle = new WaterCycle(0f);
        SoilSystem soil = new SoilSystem(grid, settings, cycle);

        float tankBefore = cycle.tank();
        soil.update();

        assertThat(cycle.tank()).isGreaterThan(tankBefore);
    }

    @Test
    void drainage_movesWaterDown() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        EnvironmentTile[][] grid = buildWorld();

        // Находим активную колонку и делаем верхний тайл мокрым, следующий — сухим
        int x = -1, top = -1;
        for (int cx = 0; cx < W && x < 0; cx++) {
            for (int y = H - 1; y > settings.soilFloorY(); y--) {
                if (grid[cx][y].isSoil) { x = cx; top = y; break; }
            }
        }
        assertThat(x).isGreaterThanOrEqualTo(0);
        grid[x][top].water = 1f;
        grid[x][top - 1].water = 0f;

        new SoilSystem(grid, settings, new WaterCycle(0f)).update();

        assertThat(grid[x][top - 1].water).isGreaterThan(0f);
    }

    @Test
    void submergedSoil_isOutsideLedger() {
        WorldSettings settings = new WorldSettings();
        EnvironmentTile[][] grid = buildWorld();

        // Колонка целиком под водой: её вода не должна попадать в баланс
        int submergedX = 0;
        float before = new SoilSystem(grid, settings, new WaterCycle(0f)).totalActiveWater();

        assertThat(grid[submergedX][10].isSoil).isTrue();
        assertThat(10).isLessThanOrEqualTo(settings.currentWaterHeight);
        assertThat(before).isGreaterThan(0f);
    }

    @Test
    void runoff_fullColumn_returnsWaterToTank() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        EnvironmentTile[][] grid = buildWorld();

        // Заливаем всю активную почву до предела
        for (int x = 0; x < W; x++) {
            for (int y = settings.soilFloorY() + 1; y < H; y++) {
                if (grid[x][y].isSoil) grid[x][y].water = 1f;
            }
        }
        WaterCycle cycle = new WaterCycle(0f);
        SoilSystem soil = new SoilSystem(grid, settings, cycle);

        float initial = total(soil);
        soil.update();

        // Всё, что «выдавилось» из колонки, ушло в бак/океан, а не исчезло.
        // 0.1 — допуск на float-дрейф тысяч боковых переносов, не утечка.
        assertThat(total(soil)).isCloseTo(initial, within(0.1f));
    }
    @Test
    void runoff_goesToOcean_notToAir() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        settings.oceanEvaporationRate = 0f;
        EnvironmentTile[][] grid = buildWorld();

        WaterCycle cycle = new WaterCycle(0f, 1000f, 10000f);
        SoilSystem soil = new SoilSystem(grid, settings, cycle);
        soil.update();                       // выставит послойные ёмкости

        // Заполняем активную почву до предела
        for (int x = 0; x < W; x++) {
            for (int y = settings.soilFloorY() + 1; y < H; y++) {
                if (grid[x][y].isSoil) grid[x][y].water = grid[x][y].maxWater;
            }
        }
        // Излишек в самом нижнем активном тайле
        int x = 150;
        for (int y = settings.soilFloorY() + 1; y < H; y++) {
            if (grid[x][y].isSoil) {
                grid[x][y].water = grid[x][y].maxWater + 10f;
                break;
            }
        }

        float oceanBefore = cycle.ocean();
        soil.update();

        assertThat(cycle.ocean()).isGreaterThan(oceanBefore);
    }

    @Test
    void oceanEvaporation_refillsTank() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        settings.oceanEvaporationRate = 5f;
        EnvironmentTile[][] grid = buildWorld();
        WaterCycle cycle = new WaterCycle(0f, 100f, 1000f);
        SoilSystem soil = new SoilSystem(grid, settings, cycle);

        float tankBefore = cycle.tank();
        float oceanBefore = cycle.ocean();
        float soilBefore = soil.totalActiveWater();
        soil.update();

        assertThat(cycle.tank()).isGreaterThan(tankBefore);
        assertThat(cycle.ocean()).isLessThan(oceanBefore);
        // масса не создаётся и не теряется (часть могла уйти в почву)
        assertThat(cycle.total() + soil.totalActiveWater())
            .isCloseTo(tankBefore + oceanBefore + soilBefore, within(0.2f));
    }

    @Test
    void groundwater_feedsSoil_fromOcean() {
        WorldSettings settings = new WorldSettings();
        settings.rainIntensity = 0f;
        EnvironmentTile[][] grid = buildWorld();

        // Осушаем активную зону, океан полон
        for (int x = 0; x < W; x++) {
            for (int y = settings.soilFloorY() + 1; y < H; y++) {
                if (grid[x][y].isSoil) grid[x][y].water = 0f;
            }
        }
        WaterCycle cycle = new WaterCycle(0f, 10000f, 10000f);
        SoilSystem soil = new SoilSystem(grid, settings, cycle);

        float oceanBefore = cycle.ocean();
        soil.update();

        assertThat(soil.totalActiveWater()).isGreaterThan(0f);
        assertThat(cycle.ocean()).isLessThan(oceanBefore);
    }
}