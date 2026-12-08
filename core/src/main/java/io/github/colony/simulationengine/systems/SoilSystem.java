package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.SoilHorizon;
import io.github.colony.environment.WaterCycle;
import io.github.colony.environment.WorldSettings;

/**
 * Почва и вода: замкнутый цикл влаги (дождь + океан), выщелачивание минералов.
 * <p>
 * <b>Вода замкнута.</b> {@code Σ water(активная почва) + tank + ocean = const}.
 * Активная почва — та, что выше уровня воды; подводная часть карты считается
 * границей (всегда насыщена, в баланс не входит).
 * <p>
 * Потоки воды:
 * <ul>
 *   <li>испарение с поверхности почвы → бак;</li>
 *   <li>испарение океана → бак (поверхностно-ограниченное);</li>
 *   <li>дождь: бак → поверхностные тайлы (что не впиталось — сток в океан);</li>
 *   <li>дренаж вниз и капиллярный подъём внутри колонки;</li>
 *   <li>грунтовый сток с нижней границы активной зоны → океан.</li>
 * </ul>
 * <p>
 * Ёмкости послойные: {@link SoilHorizon#maxWater} — гумус держит мало,
 * иллювий (глина-водоупор) — много, порода — почти ничего. Все скорости
 * заданы в долях ёмкости, поэтому переносятся между горизонтами честно.
 * <p>
 * Минералы не регенерируют: почва — замкнутый резервуар, приток только
 * от разложения растений.
 */
public class SoilSystem {


    /**
     * Базовая скорость диффузии минералов вниз по градиенту насыщенности
     * (доля перепада за тик). Дальше ускоряется: см. {@link #diffuseMinerals(int)}.
     */
    public static final float MINERAL_DIFFUSION_RATE = 0.01f;

    /** Насыщенность, выше которой отток из тайла начинает ускоряться. */
    public static final float MINERAL_EXCESS_SATURATION = 0.7f;

    /** Насыщенность, ниже которой приток в тайл начинает ускоряться. */
    public static final float MINERAL_DEFICIT_SATURATION = 0.25f;

    /**
     * Доля перепада влажности, переносимая вбок за тик. Боковая
     * инфильтрация медленнее вертикальной (0.12–0.15), но именно она
     * пропитывает сухую почву рядом с водой, а не оставляет берег
     * сухой стеной.
     */
    public static final float HORIZONTAL_INFILTRATION_RATE = 0.05f;

    /** Горизонтальная диффузия слабее вертикальной. */
    /**
     * Горизонтальная диффузия быстрее вертикальной, но у неё есть предел
     * устойчивости. Перенос за тик ≈ {@code diff × 0.01 × FACTOR × boost},
     * где boost доходит до 5×; чтобы не проскакивать точку равновесия,
     * нужно {@code 0.01 × FACTOR × 5 ≤ 0.5}, то есть FACTOR ≤ 10.
     * При 3–10 профиль выравнивается за 2–3 тика без колебаний,
     * при 30+ начинается раскачка (значения перескакивают через среднее).
     */
    public static final float MINERAL_HORIZONTAL_FACTOR = 1.5f;

    /** Кратность ёмкости, выше которой излишек уравнивается с соседями за тик. */
    public static final float MINERAL_OVERFLOW_MULTIPLIER = 3f;

    private final EnvironmentTile[][] grid;
    private final WorldSettings settings;
    private final WaterCycle waterCycle;

    /** Чётность тика для двусторонней горизонтальной инфильтрации. */
    private long horizontalTick = 0L;

    /** Левая граница растительной зоны; задаётся движком каждый тик. */
    private int plantZoneMinX = 0;

    /**
     * Минералы, растворённые в океане вне тайлов. Сюда попадают осушённые
     * при отступлении воды тайлы и отсюда же они возвращаются при затоплении:
     * океанский минеральный запас не должен застревать в воздухе.
     */
    private double dissolvedOceanMinerals = 0d;

    public SoilSystem(EnvironmentTile[][] grid, WorldSettings settings) {
        this(grid, settings, new WaterCycle(0f, 0f, 1f));
    }

    public SoilSystem(EnvironmentTile[][] grid, WorldSettings settings, WaterCycle waterCycle) {
        this.grid = grid;
        this.settings = settings;
        this.waterCycle = waterCycle;
    }

    /** Левая граница растительной зоны нужна для стока из мёртвой зоны. */
    public void setPlantZoneMinX(int plantZoneMinX) {
        this.plantZoneMinX = Math.max(0, plantZoneMinX);
    }

    public WaterCycle waterCycle() { return waterCycle; }

    // ================= ТИК =================

    public void update() {
        int width = WorldSettings.WORLD_WIDTH;
        // Барьер — не уровень воды, а его низ: подводная почва на несколько
        // тайлов тоже участвует в балансе, чтобы корни могли до неё достать
        int waterHeight = settings.soilFloorY();

        updateBoundaries(waterHeight);

        // Океан испаряется в бак (поверхностно-ограниченно)
        if (settings.oceanEvaporationRate > 0f) {
            waterCycle.evaporateOcean(settings.oceanEvaporationRate);
        }

        if (settings.rainIntensity > 0f) {
            distributeRain(waterHeight);
        }

        for (int x = 0; x < width; x++) {
            processActiveColumn(x, waterHeight);
        }

        // Боковая инфильтрация: вода пропитывает соседние сухие тайлы,
        // а не стоит стеной на границе с океаном/дождливой зоной.
        infiltrateHorizontally(waterHeight);

        // Минералы сами выравниваются по насыщенности: вертикально (сильно)
        // и горизонтально (слабо), чтобы профиль восстанавливался и без растений
        diffuseMinerals(waterHeight);

        equalizeOverflow(waterHeight);
        diffuseMineralExcess(waterHeight);
        processOceanMinerals();

        // Подводная почва — граница: дрейфа там нет, поэтому всё, что упало
        // на дно (семена, корни), выталкиваем обратно в активную почву
        reclaimSubmergedMinerals(waterHeight);

        // Левее растительной зоны (под океаном) растения не живут: чтобы
        // мёртвая почва не копила питание, избыток над стартовым уровнем
        // выталкиваем вправо, в первую живую почву на этом же уровне.
        reclaimLeftDeadZoneMinerals();
    }

    /**
     * Держим подводную почву на стартовом уровне: всё, что выше него,
     * переносим в ближайшую активную (надводную) почву. Если в колонке
     * активной почвы нет — ищем соседнюю колонку, сначала вправо.
     */
    private void reclaimSubmergedMinerals(int waterHeight) {
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y <= waterHeight; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) continue;

                float cap = tile.horizon.startFraction * tile.maxMinerals;
                float excess = tile.availableMinerals - cap;
                if (excess <= 0.001f) continue;

                int[] target = nearestActiveSoil(x, waterHeight);
                if (target == null) return;   // активной почвы нет вообще

                tile.availableMinerals -= excess;
                grid[target[0]][target[1]].addMinerals(excess);
            }
        }
    }

    /**
     * Мёртвая левая зона: {@code x < plantZoneMinX, y > soilFloor}. Растения
     * сюда не дотягиваются, поэтому всё выше стартового распределения
     * уходит вправо — в первый живой почвенный тайл на том же уровне.
     * Баланс не меняется: сколько у источника сняли, столько добавили цели.
     */
    private void reclaimLeftDeadZoneMinerals() {
        if (plantZoneMinX <= 0) return;
        int width = WorldSettings.WORLD_WIDTH;
        int maxX = Math.min(plantZoneMinX, width);
        for (int x = 0; x < maxX; x++) {
            for (int y = settings.soilFloorY() + 1; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil || tile.horizon == null) continue;

                float cap = tile.horizon.startFraction * tile.maxMinerals;
                float excess = tile.availableMinerals - cap;
                if (excess <= 0.001f) continue;

                int targetX = -1;
                for (int tx = maxX; tx < width; tx++) {
                    if (grid[tx][y].isSoil) { targetX = tx; break; }
                }
                if (targetX < 0) continue;

                tile.availableMinerals -= excess;
                grid[targetX][y].addMinerals(excess);
            }
        }
    }

    /** Ближайший активный почвенный тайл: своя колонка, затем соседние. */
    private int[] nearestActiveSoil(int x, int waterHeight) {
        int top = activeTop(x, waterHeight);
        if (top >= 0) return new int[]{x, top};

        int width = WorldSettings.WORLD_WIDTH;
        for (int d = 1; d < width; d++) {
            int right = x + d;
            if (right < width) {
                int t = activeTop(right, waterHeight);
                if (t >= 0) return new int[]{right, t};
            }
            int left = x - d;
            if (left >= 0) {
                int t = activeTop(left, waterHeight);
                if (t >= 0) return new int[]{left, t};
            }
        }
        return null;
    }

    /**
     * Диффузия минералов вниз: «подстилка со временем перетекает ниже,
     * но удерживается в плодородном слое».
     * <p>
     * Движущая сила — разница насыщенности (минералы / ёмкость), а не массы:
     * иначе богатый гумус вымывался бы в бедный иллювий мгновенно.
     * Скорость растёт в двух случаях:
     * <ul>
     *   <li>верхний слой переполнен ({@code > 85 %}) — отток ускоряется,
     *       поэтому излишек не задерживается в гумусе;</li>
     *   <li>нижний слой голодает ({@code < 25 %}) — приток ускоряется,
     *       поэтому корневая зона восстанавливается после выноса.</li>
     * </ul>
     * До 85 % гумус держит минералы почти без потерь — это и есть
     * «удержание в плодородном слое».
     */
    private void diffuseMinerals(int waterHeight) {
        int width = WorldSettings.WORLD_WIDTH;

        // Вертикальная диффузия: между соседними по глубине тайлами
        for (int x = 0; x < width; x++) {
            int top = activeTop(x, waterHeight);
            if (top < 0) continue;
            for (int y = top; y > waterHeight + 1; y--) {
                EnvironmentTile upper = grid[x][y];
                EnvironmentTile lower = grid[x][y - 1];
                if (!upper.isSoil || !lower.isSoil) continue;
                diffusePair(upper, lower, MINERAL_DIFFUSION_RATE);
            }
        }

        // Горизонтальная диффузия: слабее вертикальной, сглаживает «кучи»
        // под упавшими деревьями
        float horizontal = MINERAL_DIFFUSION_RATE * MINERAL_HORIZONTAL_FACTOR;
        for (int x = 0; x < width - 1; x++) {
            int topLeft = activeTop(x, waterHeight);
            int topRight = activeTop(x + 1, waterHeight);
            if (topLeft < 0 || topRight < 0) continue;
            // Идём по всей общей высоте колонок, а не только по верхней строке
            // (иначе горизонтальный перенос работал лишь в одном тайле)
            int limit = Math.min(topLeft, topRight);
            for (int y = waterHeight + 1; y <= limit; y++) {
                EnvironmentTile left = grid[x][y];
                EnvironmentTile right = grid[x + 1][y];
                if (!left.isSoil || !right.isSoil) continue;
                diffusePair(left, right, horizontal);
            }
        }
    }

    /**
     * Один перенос минералов между двумя тайлами по разнице насыщенности.
     * Направление любое: если сосед беднее — отдаём, если богаче — забираем.
     * Поэтому богатый слой питает бедный и снизу вверх тоже.
     */
    /**
     * Большой излишек (≥ 3× ёмкости) уравнивается с соседями за один тик.
     * <p>
     * Обычная диффузия в такой ситуации слишком медленная: тайл с 500
     * минералами при ёмкости 60 растекался бы десятки тиков и всё это время
     * светился на карте. Здесь излишек делится поровну с соседями в активной
     * зоне — распределение выравнивается сразу.
     */
    private void equalizeOverflow(int waterHeight) {
        int width = WorldSettings.WORLD_WIDTH;
        for (int x = 0; x < width; x++) {
            int top = activeTop(x, waterHeight);
            if (top < 0) continue;
            for (int y = waterHeight + 1; y <= top; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) continue;
                if (tile.availableMinerals < tile.maxMinerals * MINERAL_OVERFLOW_MULTIPLIER) continue;

                EnvironmentTile[] group = new EnvironmentTile[5];
                int n = 0;
                group[n++] = tile;
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] d : dirs) {
                    int nx = x + d[0];
                    int ny = y + d[1];
                    if (nx < 0 || nx >= width) continue;
                    if (ny <= waterHeight || ny >= WorldSettings.WORLD_HEIGHT) continue;
                    EnvironmentTile neighbour = grid[nx][ny];
                    if (neighbour.isSoil) group[n++] = neighbour;
                }

                float sum = 0f;
                for (int i = 0; i < n; i++) sum += group[i].availableMinerals;
                float avg = sum / n;
                for (int i = 0; i < n; i++) group[i].availableMinerals = avg;
            }
        }
    }

    private void diffusePair(EnvironmentTile a, EnvironmentTile b, float baseRate) {
        float capA = Math.max(a.maxMinerals, 0.001f);
        float capB = Math.max(b.maxMinerals, 0.001f);
        float satA = a.availableMinerals / capA;
        float satB = b.availableMinerals / capB;
        float diff = satA - satB;
        if (Math.abs(diff) < 1e-4f) return;

        EnvironmentTile from = diff > 0 ? a : b;
        EnvironmentTile to = diff > 0 ? b : a;
        float satFrom = Math.max(satA, satB);
        float satTo = Math.min(satA, satB);

        // Буст ограничен сверху: иначе при насыщенности 50 поток выносит
        // весь тайл за тик, и куча минералов «прыгает» по карте лучом
        float satFromBoost = Math.min(satFrom, 1.5f);
        float rate = baseRate;
        if (satFromBoost > MINERAL_EXCESS_SATURATION) {
            rate *= 1f + 4f * (satFromBoost - MINERAL_EXCESS_SATURATION)
                / (1f - MINERAL_EXCESS_SATURATION);
        }
        if (satTo < MINERAL_DEFICIT_SATURATION) {
            rate *= 1f + 2f * (MINERAL_DEFICIT_SATURATION - satTo)
                / MINERAL_DEFICIT_SATURATION;
        }
        float amount = Math.abs(diff) * rate * Math.min(capA, capB);
        // Один перенос не может утащить больше половины тайла — иначе
        // переполненный тайл телепортируется целиком, а не растекается
        amount = Math.min(amount, from.availableMinerals * 0.25f);
        // Приёмник может уйти выше max — ёмкость мягкая, поток гасится
        // градиентом насыщенности, а не жёсткой стенкой
        if (amount <= 0f) return;

        from.availableMinerals -= amount;
        to.availableMinerals += amount;
    }

    /**
     * Границы: подводная почва насыщена (вне баланса), у воздуха воды нет,
     * у затопленных тайлов выставлен hasWater.
     */
    private void updateBoundaries(int waterHeight) {
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            EnvironmentTile[] column = grid[x];
            for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = column[y];
                if (tile.isSoil) {
                    if (y <= waterHeight) {
                        tile.water = tile.maxWater;   // граница: всегда насыщено
                    } else if (y <= settings.currentWaterHeight) {
                        // Подводная полоса: океан держит её насыщенной и платит массой
                        float need = tile.maxWater - tile.water;
                        if (need > 0f) tile.water += waterCycle.takeOcean(need);
                    } else if (tile.water > tile.maxWater) {
                        // Переполнение — грунтовый сток в океан (не теряем)
                        waterCycle.runoff(tile.water - tile.maxWater);
                        tile.water = tile.maxWater;
                    }
                    tile.hasWater = false;
                } else {
                    // Вода рисуется по настоящему уровню, а не по барьеру почвы
                    boolean nowWater = y <= settings.currentWaterHeight;
                    // Отступивший океан оставляет в осушённом тайле растворённые
                    // минералы. В воздухе они никому не доступны: корни работают
                    // только по isSoil, а океанская диффузия — только по hasWater.
                    // Поэтому они уходят в растворённый запас океана, а при
                    // затоплении возвращаются в воду — без потерь и без «мусора».
                    if (tile.hasWater && !nowWater) {
                        dissolveRecededMinerals(tile);
                    } else if (!tile.hasWater && nowWater) {
                        restoreFloodedMinerals(tile);
                    }
                    tile.hasWater = nowWater;
                    tile.water = 0f;
                }
            }
        }
    }

    /**
     * Минералы осушённого океанского тайла уходят в растворённый запас
     * океана. Так они не остаются в воздушном тайле, где корни их не
     * достанут, и не попадают в почвенный баланс, которому не принадлежат.
     */
    private void dissolveRecededMinerals(EnvironmentTile tile) {
        if (tile.availableMinerals <= 0f) return;
        dissolvedOceanMinerals += tile.availableMinerals;
        tile.availableMinerals = 0f;
    }

    /**
     * Затопленный тайл забирает из растворённого запаса не больше своей
     * ёмкости: минералы возвращаются в воду, а не создаются из воздуха.
     */
    private void restoreFloodedMinerals(EnvironmentTile tile) {
        if (dissolvedOceanMinerals <= 0d) return;
        float room = Math.max(0f, settings.maxOceanMinerals - tile.availableMinerals);
        if (room <= 0f) return;
        float add = (float) Math.min(dissolvedOceanMinerals, room);
        tile.availableMinerals += add;
        dissolvedOceanMinerals -= add;
    }

    /** Минералы, растворённые в океане вне тайлов (осушенная полоса). */
    public float dissolvedOceanMinerals() { return (float) dissolvedOceanMinerals; }

    /**
     * Сколько воды нужно, чтобы поднять уровень океана с {@code fromLevel}
     * до {@code toLevel}: долить поры почвы в полосе, которая окажется под
     * водой. Движку это нужно, чтобы не поднимать уровень на воду, которую
     * следующий тик тут же заберёт обратно (дребезг береговой линии).
     */
    public float floodCost(int fromLevel, int toLevel) {
        if (toLevel <= fromLevel) return 0f;
        float cost = 0f;
        int first = Math.max(0, fromLevel + 1);
        int last = Math.min(toLevel, WorldSettings.WORLD_HEIGHT - 1);
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = first; y <= last; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) continue;
                float need = tile.maxWater - tile.water;
                if (need > 0f) cost += need;
            }
        }
        return cost;
    }

    /** Дождь: сколько бак может отдать — столько и льём, по свободной ёмкости. */
    private void distributeRain(int waterHeight) {
        float rainPerTile = Math.max(0f, settings.rainPerTile);
        float requested = 0f;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            int top = activeTop(x, waterHeight);
            if (top < 0) continue;
            EnvironmentTile tile = grid[x][top];
            float free = Math.max(0f, tile.maxWater - tile.water);
            if (free > 0f) {
                float want = rainPerTile * tile.maxWater * settings.rainIntensity;
                requested += Math.min(want, free);
            }
        }
        if (requested <= 0f) return;

        float rain = waterCycle.take(requested);
        if (rain <= 0f) return;

        // Часть осадков падает обратно на океан — иначе океан высыхает
        float toOcean = rain * settings.rainOceanShare;
        if (toOcean > 0f) {
            waterCycle.runoff(toOcean);
            rain -= toOcean;
        }
        if (rain <= 0f) return;

        // Раздаём дождь ПРОПОРЦИОНАЛЬНО спросу, а не «первым колонкам».
        // Раньше при нехватке воды в баке весь дождь забирал левый край
        // карты (for + break), и возникал устойчивый градиент влаги.
        //
        // Два прохода: первый считает, сколько реально влезет (free может
        // быть меньше доли), второй — раздаёт. Без этого «хвост» у
        // заполненных тайлов мог выдать больше, чем взято из бака, и вода
        // появлялась из воздуха.
        float share = rain / requested;
        float distributable = 0f;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            int top = activeTop(x, waterHeight);
            if (top < 0) continue;
            EnvironmentTile tile = grid[x][top];
            float free = Math.max(0f, tile.maxWater - tile.water);
            if (free <= 0f) continue;
            float want = rainPerTile * tile.maxWater * settings.rainIntensity;
            distributable += Math.min(want * share, free);
        }
        float scale = distributable > rain ? rain / distributable : 1f;

        float used = 0f;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            int top = activeTop(x, waterHeight);
            if (top < 0) continue;
            EnvironmentTile tile = grid[x][top];
            float free = Math.max(0f, tile.maxWater - tile.water);
            if (free <= 0f) continue;
            float want = rainPerTile * tile.maxWater * settings.rainIntensity;
            float add = Math.min(want * share, free) * scale;
            if (add > 0f) {
                tile.water += add;
                used += add;
            }
        }
        // Что не влезло (поверхность насыщена) — стекает в океан, а не
        // возвращается в атмосферу: иначе бак растёт, океан высыхает,
        // а дождь не может впитаться в уже мокрую почву.
        if (used < rain) waterCycle.runoff(rain - used);
    }

    /**
     * Горизонтальный перенос влаги между соседними почвенными тайлами.
     * <p>
     * Направление прохода чередуется каждый тик: одиночный проход слева
     * направо давал бы систематический снос влаги вправо (та же болезнь,
     * что была у дождя). Перенос идёт по разнице насыщенности, ограничен
     * свободной ёмкостью и запасом отдающего, поэтому баланс замкнут.
     */
    private void infiltrateHorizontally(int waterHeight) {
        boolean leftToRight = (horizontalTick++ & 1L) == 0L;
        int width = WorldSettings.WORLD_WIDTH;
        for (int y = waterHeight + 1; y < WorldSettings.WORLD_HEIGHT; y++) {
            for (int i = 0; i < width - 1; i++) {
                int x = leftToRight ? i : width - 2 - i;
                transferWaterHorizontally(grid[x][y], grid[x + 1][y]);
            }
        }
    }

    private void transferWaterHorizontally(EnvironmentTile a, EnvironmentTile b) {
        if (!a.isSoil || !b.isSoil) return;
        float capA = a.maxWater;
        float capB = b.maxWater;
        if (capA <= 0f || capB <= 0f) return;

        float hA = a.water / capA;
        float hB = b.water / capB;
        float diff = hA - hB;
        if (Math.abs(diff) < 1e-4f) return;

        EnvironmentTile from = diff > 0f ? a : b;
        EnvironmentTile to = diff > 0f ? b : a;
        float capacity = Math.min(capA, capB);
        float amount = Math.abs(diff) * HORIZONTAL_INFILTRATION_RATE * capacity;
        amount = Math.min(amount, Math.min(from.water,
            Math.max(0f, to.maxWater - to.water)));
        if (amount <= 0f) return;

        from.water -= amount;
        to.water += amount;
    }

    private void processActiveColumn(int x, int waterHeight) {
        EnvironmentTile[] column = grid[x];
        int top = activeTop(x, waterHeight);
        if (top < 0) return;
        int bottom = waterHeight + 1;

        // Горизонты и ёмкости — от глубины поверхности
        for (int y = bottom; y <= top; y++) {
            EnvironmentTile tile = column[y];
            if (!tile.isSoil) continue;
            tile.horizon = SoilHorizon.fromDepth(top - y);
            updateSoilCapacity(tile);
            updateSoilMaxMinerals(tile);
        }

        // 1. Испарение с поверхности (в долях ёмкости)
        EnvironmentTile surface = column[top];
        float evapRate = settings.isDrought
            ? settings.soilEvaporationRateDrought
            : settings.soilEvaporationRate;
        evapRate = Math.max(0f, evapRate);
        float floor = targetAirHumidity() * surface.maxWater;
        if (surface.water > floor) {
            float evap = Math.min(surface.water - floor, evapRate * surface.maxWater);
            surface.water -= evap;
            waterCycle.evaporate(evap);
        }

        // 2. Дренаж вниз (и выщелачивание минералов)
        for (int y = top; y > bottom; y--) {
            EnvironmentTile from = column[y];
            EnvironmentTile to = column[y - 1];
            if (!from.isSoil || !to.isSoil) continue;
            drain(from, to);
        }

        // 3. Нижняя граница: излишек уходит в океан (грунтовый сток)
        EnvironmentTile deepest = column[bottom];
        if (deepest.isSoil && deepest.water > deepest.maxWater) {
            waterCycle.runoff(deepest.water - deepest.maxWater);
            deepest.water = deepest.maxWater;
        }

        // 3b. Питание снизу: водоносный горизонт (насыщенный слой под активной
        // зоной) поднимает воду капиллярами. Вода берётся из океана, поэтому
        // баланс замкнут: океан → почва → транспирация → бак → дождь → океан.
        EnvironmentTile aquifer = column[waterHeight];
        if (deepest.isSoil && aquifer != null && aquifer.isSoil) {
            float hBelow = 1.0f;                 // водоносный горизонт насыщен
            float hAbove = deepest.humidity();
            if (hBelow > hAbove) {
                float cap = Math.min(deepest.maxWater, aquifer.maxWater);
                float free = Math.max(0f, deepest.maxWater - deepest.water);
                float want = Math.min((hBelow - hAbove) * deepest.horizon.capillaryRate * cap, free);
                float supplied = waterCycle.takeOcean(want);
                deepest.water += supplied;
            }
        }

        // 4. Капиллярный подъём (снизу вверх)
        for (int y = bottom + 1; y <= top; y++) {
            EnvironmentTile lower = column[y - 1];
            EnvironmentTile upper = column[y];
            if (lower.isSoil && upper.isSoil) capillary(lower, upper);
        }
    }

    /** Перелив воды вниз + вынос растворённых минералов (в долях ёмкости). */
    private void drain(EnvironmentTile from, EnvironmentTile to) {
        float h1 = from.humidity();
        float h2 = to.humidity();
        if (h1 <= h2) return;

        float capacity = Math.min(from.maxWater, to.maxWater);
        float free = Math.max(0f, to.maxWater - to.water);
        float amount = Math.min(
            Math.min((h1 - h2) * from.horizon.drainageRate * capacity, from.water),
            free);
        if (amount <= 0f) return;

        from.water -= amount;
        to.water += amount;

        if (amount > 0.0005f && from.availableMinerals > 0f && from.horizon.leachingRate > 0f) {
            float leached = from.availableMinerals * (amount / Math.max(from.maxWater, 0.001f))
                * from.horizon.leachingRate * settings.soilLeachingFactor;
            float freeSpaceBelow = Math.max(0f, to.maxMinerals - to.availableMinerals);
            float actual = Math.min(leached, freeSpaceBelow);
            from.availableMinerals -= actual;
            to.availableMinerals += actual;
        }
    }

    /** Капиллярный подъём: снизу (влажнее) вверх (суше). */
    private void capillary(EnvironmentTile lower, EnvironmentTile upper) {
        float h1 = lower.humidity();
        float h2 = upper.humidity();
        if (h1 <= h2) return;

        float capacity = Math.min(lower.maxWater, upper.maxWater);
        float free = Math.max(0f, upper.maxWater - upper.water);
        float amount = Math.min(
            Math.min((h1 - h2) * lower.horizon.capillaryRate * capacity, lower.water),
            free);
        if (amount <= 0f) return;

        lower.water -= amount;
        upper.water += amount;
    }

    // ================= ГЕОМЕТРИЯ / СЕРВИСНОЕ =================

    private int activeTop(int x, int waterHeight) {
        EnvironmentTile[] column = grid[x];
        for (int y = WorldSettings.WORLD_HEIGHT - 1; y > waterHeight; y--) {
            if (column[y].isSoil) return y;
        }
        return -1;
    }

    private float targetAirHumidity() {
        return settings.rainIntensity > 0.5f ? 0.9f
            : settings.isDrought ? 0.05f
            : 0.3f;
    }

    public float totalActiveWater() {
        float sum = 0f;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = settings.soilFloorY() + 1; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = grid[x][y];
                if (tile.isSoil) sum += tile.water;
            }
        }
        return sum;
    }

    public float totalActiveMinerals() {
        float sum = 0f;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = settings.soilFloorY() + 1; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = grid[x][y];
                if (tile.isSoil) sum += tile.availableMinerals;
            }
        }
        return sum;
    }

    // ================= ЁМКОСТИ =================

    /** Ёмкость воды зависит от горизонта: иллювий — водоупор, порода пустая. */
    public void updateSoilCapacity(EnvironmentTile tile) {
        if (tile.isSoil) tile.maxWater = tile.horizon.maxWater;
    }

    /** Ёмкость минералов: горизонт + небольшой бонус от глубины рельефа. */
    public void updateSoilMaxMinerals(EnvironmentTile tile) {
        float base = settings.maxSoilMinerals * tile.horizon.maxMineralsMultiplier;
        float depthBonus = Math.min(tile.baseDepth * 1.2f, base * 0.35f);
        tile.maxMinerals = base + depthBonus;
    }

    // ================= МИНЕРАЛЫ: МЯГКАЯ ЁМКОСТЬ =================

    private void diffuseMineralExcess(int waterHeight) {
        int width = WorldSettings.WORLD_WIDTH;
        int height = WorldSettings.WORLD_HEIGHT;
        for (int x = 0; x < width; x++) {
            for (int y = waterHeight + 1; y < height; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) continue;
                float excess = tile.availableMinerals - tile.maxMinerals;
                if (excess <= 0f) continue;

                float budget = excess * 0.2f;
                budget = spreadMinerals(tile, x, y + 1, budget);
                budget = spreadMinerals(tile, x, y - 1, budget);
                budget = spreadMinerals(tile, x - 1, y, budget);
                spreadMinerals(tile, x + 1, y, budget);
            }
        }
    }

    private float spreadMinerals(EnvironmentTile from, int nx, int ny, float budget) {
        if (budget <= 0f) return 0f;
        if (nx < 0 || nx >= WorldSettings.WORLD_WIDTH) return budget;
        if (ny < 0 || ny >= WorldSettings.WORLD_HEIGHT) return budget;
        if (ny <= settings.soilFloorY()) return budget;

        EnvironmentTile to = grid[nx][ny];
        if (!to.isSoil) return budget;

        // Ёмкость мягкая: сосед может принять сверх max, иначе излишек
        // замерзает в одном тайле и «мягкость» превращается в жёсткость
        float moved = Math.min(budget, from.availableMinerals);
        if (moved <= 0f) return budget;

        from.availableMinerals -= moved;
        to.availableMinerals += moved;
        return budget - moved;
    }

    // ================= ОКЕАН (вне водного баланса) =================

    private void processOceanMinerals() {
        float oceanSatiety = calculateOceanSatiety();
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y < WorldSettings.WORLD_HEIGHT; y++) {
                EnvironmentTile tile = grid[x][y];
                if (tile.isSoil || !tile.hasWater) continue;
                tile.maxMinerals = settings.maxOceanMinerals;
                // Ёмкость океанских минералов мягкая, как и у почвы: излишек не
                // уничтожаем. Иначе минералы, слитые из осушённых тайлов в
                // оставшуюся воду, тихо испарялись бы при первом же ограничении.
                // Течения и диффузия сами разнесут концентрацию по соседям.
                processOceanTileMinerals(tile, x, y);
            }
        }
    }

    private void processOceanTileMinerals(EnvironmentTile tile, int x, int y) {
        int width = WorldSettings.WORLD_WIDTH;

        if (x < 40 && tile.availableMinerals < settings.maxOceanMinerals) {
            tile.availableMinerals += settings.oceanGeothermalRate;
            if (tile.availableMinerals > settings.maxOceanMinerals) {
                tile.availableMinerals = settings.maxOceanMinerals;
            }
        }

        if (x > 0 && x < width - 1) {
            EnvironmentTile left = grid[x - 1][y];
            EnvironmentTile right = grid[x + 1][y];
            if (!left.isSoil && left.hasWater && left.availableMinerals > tile.availableMinerals) {
                float transport = (left.availableMinerals - tile.availableMinerals)
                    * settings.oceanCurrentSpeed;
                left.availableMinerals -= transport;
                tile.availableMinerals += transport;
            }
            if (!right.isSoil && right.hasWater && tile.availableMinerals > right.availableMinerals) {
                float transport = (tile.availableMinerals - right.availableMinerals)
                    * settings.oceanCurrentSpeed;
                tile.availableMinerals -= transport;
                right.availableMinerals += transport;
            }
        }

        if (x < width - 1 && grid[x + 1][y].isSoil && x > 0 && !grid[x - 1][y].isSoil
            && grid[x - 1][y].availableMinerals > tile.availableMinerals) {
            float surfDelta = (grid[x - 1][y].availableMinerals - tile.availableMinerals)
                * settings.oceanCurrentSpeed * 3f;
            grid[x - 1][y].availableMinerals -= surfDelta;
            tile.availableMinerals += surfDelta;
        }
    }

    private float calculateOceanSatiety() {
        float totalOceanMinerals = 0f;
        int oceanTilesCount = 0;
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            for (int y = 0; y <= WorldSettings.OCEAN_LEVEL_MIN; y++) {
                EnvironmentTile tile = grid[x][y];
                if (!tile.isSoil) {
                    totalOceanMinerals += tile.availableMinerals;
                    oceanTilesCount++;
                }
            }
        }
        if (oceanTilesCount == 0) return settings.maxOceanMinerals;
        return Math.min(settings.maxOceanMinerals, totalOceanMinerals / oceanTilesCount);
    }
}
