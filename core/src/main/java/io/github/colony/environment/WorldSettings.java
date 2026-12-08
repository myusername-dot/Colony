package io.github.colony.environment;

// =========================================================================
// 1. КЛИМАТ И ГЛОБАЛЬНЫЕ НАСТРОЙКИ МИРА
// =========================================================================
public class WorldSettings {
    /**
     * Ширина мира. Подобрана так, чтобы:
     * <ul>
     *   <li>плоское самое глубокое дно осталось ~45 колонок (как при 200/110);</li>
     *   <li>зона подъёма + горизонтальное плато выросли в 1.5 раза
     *       (с ~152 до ~228 колонок);</li>
     *   <li>склон стал мягче: тот же перепад 35..80 идёт по ~123 колонкам
     *       вместо ~80, поэтому сдвиг береговой линии при изменении уровня
     *       воды заметнее.</li>
     * </ul>
     */
    public static final int WORLD_WIDTH = 277;
    public static final int WORLD_HEIGHT = 120;
    public static final int CELL_SIZE_PX = 8;

    public static final float SOIL_DEEP_Y = 0.5f;
    /** Нижняя граница рельефа (плоское дно океана). */
    public static final int SOIL_Y_MIN = 35;
    /**
     * Базовое плато: до этой высоты загибается линейный склон.
     * Холмы могут подниматься выше — до {@link #TERRAIN_MAX_Y}.
     */
    public static final int SOIL_Y_MAX = 80;
    /**
     * Абсолютный потолок рельефа. Базовое плато 80, амплитуда холмов
     * {@link #HILL_AMPLITUDE} — запас сверху оставлен специально, чтобы
     * холмам было куда расти, а не только копать вниз.
     */
    public static final int TERRAIN_MAX_Y = 92;
    /** Амплитуда мягких холмов на суше, тайлы. */
    public static final float HILL_AMPLITUDE = 4f;
    /** Длина, на которой холмы набирают полную амплитуду от берега. */
    public static final float HILL_RAMP = 24f;

    /**
     * Наклон берега: насколько тайлов «спуска» приходится на всю ширину.
     * 101.7 при ширине 277 сохраняет ширину плоского дна и растягивает
     * склон+плато в 1.5 раза относительно старого 200/110.
     * Это <b>базовый</b> профиль: поверх него {@code WorldTerrain} кладёт
     * мягкие холмы.
     */
    public static final float BEACH_SLOPE = 101.7f;

    public static final int OCEAN_LEVEL_MAX = 70;
    public static final int OCEAN_LEVEL_MIN = 55;

    public boolean isWetSeason = false;
    public boolean isDrought = false;
    public int currentWaterHeight = (int) (OCEAN_LEVEL_MIN + (OCEAN_LEVEL_MAX - OCEAN_LEVEL_MIN) / 2.0);

    /**
     * Насколько выше <b>самой глубокой точки дна</b> проходит граница активной
     * почвы. Ниже неё — водоносный горизонт: он всегда насыщен и в балансе
     * не участвует, поэтому корням туда нельзя.
     * <p>
     * Сама полоса от барьера до уровня воды — ещё под водой, но уже активна:
     * корни могут до неё дотянуться и пить оттуда, а вода приходит снизу
     * из водоносного горизонта (океана), то есть баланс остаётся замкнутым.
     */
    public int submergedSoilDepth = 2;

    /**
     * Нижняя граница активной почвы: тайлы на ней и ниже — граница вне
     * баланса. Стоит чуть выше дна океана, у капиллярной каймы.
     */
    public int soilFloorY() {
        return Math.max(0, SOIL_Y_MIN + submergedSoilDepth);
    }

    public float climateTimer = 0f;
    public float spawnInterval = 0.03f;

    public boolean paused = false;

    /** Показывать текстовый HUD (F1). */
    public boolean showHud = true;

    public long totalTicksPassed = 0;
    public int simulationSpeed = 1;

    // --- ДИНАМИЧЕСКИЕ НАСТРОЙКИ СРЕДЫ ---
    /** Максимальная ёмкость минералов почвы (базовая, до множителя горизонта). */
    public float maxSoilMinerals = 100f;
    /** Максимальная концентрация минералов в океанском тайле. */
    public float maxOceanMinerals = 5.0f;
    /** Геотермальный приток минералов в океан за тик (левый край карты). */
    public float oceanGeothermalRate = 0.012f;
    /** Скорость горизонтального переноса минералов течениями (доля перепада). */
    public float oceanCurrentSpeed = 0.08f;

    /** Множитель вымывания минералов водой (0..3). */
    public float soilLeachingFactor = 1.0f;
    /** Испарение с поверхности почвы, доля ёмкости за тик. */
    public float soilEvaporationRate = 0.006f;
    /** То же в засуху: суше — сильнее. */
    public float soilEvaporationRateDrought = 0.02f;

    /** Максимум осадков за тик на поверхностный тайл, доля ёмкости. */
    public float rainPerTile = 0.5f;

    /** Шанс дождя за тик в обычную погоду. */
    public float rainChanceNormal = 0.2f;
    /** Шанс дождя за тик в сезон дождей. */
    public float rainChanceWet = 0.6f;
    /** Шанс дождя за тик в засуху. */
    public float rainChanceDrought = 0.08f;

    /** Длительность одной фазы сезона, тиков (обычная / дожди / засуха). */
    public int seasonDurationTicks = 150;

    /** Насколько вода поглощает свет в своём тайле (0..1). */
    public float lightWaterAbsorption = 0.04f;

    /** Стартовый объём воды в дождевом баке (замкнутый резервуар над почвой). */
    public float initialRainTank = 800f;

    /** Масса воды на один затопленный тайл (задаёт ёмкость океана). */
    public float oceanUnitPerTile = 50f;

    /** Испарение океана в бак за тик (масса; поверхностно-ограниченное). */
    public float oceanEvaporationRate = 0.6f;

    /**
     * Доля осадков, возвращающаяся прямо в океан. Без неё океан медленно
     * высыхает: испаряется всегда, а дождь падает только на сушу.
     */
    public float rainOceanShare = 0.3f;

    /**
     * Косметическое мерцание листьев в рендерере. На симуляцию,
     * детерминизм и эволюцию не влияет.
     */
    public boolean enhancedShadows = true;

    // Дождь как событие
    public float rainIntensity = 0f;       // 0..1 меняется автоматически
    public int rainRemainingTicks = 0;     // сколько тиков ещё идёт

    // Шанс дождя за тик в зависимости от сезона
    public float getRainChance() {
        float chance;
        if (isDrought) chance = rainChanceDrought;
        else if (isWetSeason) chance = rainChanceWet;
        else chance = rainChanceNormal;
        return Math.max(0f, Math.min(1f, chance));
    }

    // WorldSettings.java
    public enum TreeColorMode {
        LEGACY,
        SEMANTIC,       // 3 семантические группы → RGB (ствол), генетическая база (лист)
        ALL_PARAMS,     // хеш всех мутируемых параметров → HSV
        AGE,            // ствол/лист от чёрного (молодой) к яркому (старый)
        LINEAGE         // хеш uuid → HSV (видны родственные связи)
    }
    public TreeColorMode treeColorMode = TreeColorMode.AGE;

    /**
     * Как рисовать организмы:
     * <ul>
     *   <li>{@link #BRANCHES} — связные сегменты (ветки, листья-эллипсы);</li>
     *   <li>{@link #CELLS} — старые квадратики по клеткам: удобнее для
     *       наблюдения за эволюцией формы.</li>
     * </ul>
     */
    public enum OrganismRenderMode {
        BRANCHES,
        CELLS
    }

    public OrganismRenderMode organismRenderMode = OrganismRenderMode.CELLS;

    /** Отладочный оверлей поверх почвы: где вода и где минералы. */
    public enum OverlayMode {
        OFF,
        WATER,
        MINERALS
    }

    public OverlayMode overlayMode = OverlayMode.MINERALS;

    public enum ShadersMode {
        DISABLE,
        ENABLE
    }

    public ShadersMode shadersMode = ShadersMode.ENABLE;
}
