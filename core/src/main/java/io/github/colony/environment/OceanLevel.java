package io.github.colony.environment;

/**
 * Связь массы океана с его уровнем: уровень — не константа, а следствие
 * количества воды в резервуаре.
 * <p>
 * Ёмкость бассейна зависит от рельефа: чтобы поднять воду на один тайл,
 * нужно заполнить все колонки, у которых дно ниже этого уровня. Поэтому
 * связь «масса ↔ уровень» нелинейная, и её считаем по профилю дна один раз
 * (рельеф не меняется).
 */
public final class OceanLevel {

    /** Сколько тайлов залито при данном уровне. */
    private final int[] tilesByLevel;
    private final float unitPerTile;
    private final int minLevel;
    private final int maxLevel;

    /**
     * @param beachPerColumn высота поверхности почвы в каждой колонке
     *                       (верхний почвенный тайл); выше неё — вода
     */
    public OceanLevel(int[] beachPerColumn, int height, float unitPerTile,
                      int minLevel, int maxLevel) {
        this.unitPerTile = Math.max(0.0001f, unitPerTile);
        this.minLevel = Math.max(0, minLevel);
        this.maxLevel = Math.min(maxLevel, height - 1);
        this.tilesByLevel = new int[height];
        for (int level = 0; level < height; level++) {
            int tiles = 0;
            for (int beach : beachPerColumn) {
                if (level > beach) tiles += level - beach;
            }
            tilesByLevel[level] = tiles;
        }
    }

    /** Масса воды, соответствующая уровню. */
    public float massFor(int level) {
        int l = Math.max(0, Math.min(level, tilesByLevel.length - 1));
        return tilesByLevel[l] * unitPerTile;
    }

    /**
     * Уровень для заданной массы. Ниже {@code minLevel} океан не опускается
     * (это его бассейн), выше {@code maxLevel} не поднимается (берега).
     */
    public int levelFor(float mass) {
        if (mass <= 0f) return minLevel;
        int level = minLevel;
        for (int l = minLevel; l <= maxLevel; l++) {
            if (tilesByLevel[l] * unitPerTile <= mass) level = l;
            else break;
        }
        return level;
    }

    public int minLevel() { return minLevel; }
    public int maxLevel() { return maxLevel; }
}
