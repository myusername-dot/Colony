package io.github.colony.environment;

import java.util.Random;

/**
 * Профиль рельефа: высота поверхности почвы для каждой колонки.
 * <p>
 * Рельеф остаётся одномерным (высота на колонку), поэтому все системы,
 * которые уже работают по колонкам — почвенные горизонты, свет, корни,
 * уровень океана — переживают его без переделки.
 * <p>
 * Схема:
 * <ul>
 *   <li>базовый склон — тот же линейный профиль, что был раньше
 *       ({@link WorldSettings#BEACH_SLOPE}, 35..80);</li>
 *   <li>на суше поверх него лежат мягкие холмы: сумма трёх синусов с
 *       амплитудой {@link WorldSettings#HILL_AMPLITUDE}, плавно
 *       набирающих силу от берега на {@link WorldSettings#HILL_RAMP};</li>
 *   <li>на дне океана — слабая рябь, чтобы дно не было линейкой;</li>
 *   <li>суша и вода разделены одной границей: слева от {@link #shoreX()}
 *       высота строго ниже уровня воды, справа — строго выше. Это важно:
 *       внутренние водоёмы сломали бы единый барьер растительной зоны.</li>
 * </ul>
 * Генерация детерминирована для одного seed: фазы синусов берутся из
 * отдельного потока {@code RandomSource.terrain}.
 */
public final class WorldTerrain {

    private static final float TAU = (float) (Math.PI * 2.0);

    /** Высота верхнего почвенного тайла по колонкам. */
    private final int[] surface;

    /** Первая колонка суши: слева — океан, справа — суша. */
    private final int shoreX;

    public WorldTerrain(WorldSettings settings, Random rnd) {
        int width = WorldSettings.WORLD_WIDTH;
        int water = settings.currentWaterHeight;
        this.surface = new int[width];
        this.shoreX = findShore(water);

        // Фазы — из потока рельефа, чтобы seed менял рисунок холмов.
        float p1 = rnd.nextFloat() * TAU;
        float p2 = rnd.nextFloat() * TAU;
        float p3 = rnd.nextFloat() * TAU;

        for (int x = 0; x < width; x++) {
            float base = baseHeight(x);
            float height;

            if (x >= shoreX) {
                float ramp = clamp01((x - shoreX) / WorldSettings.HILL_RAMP);
                float hills = (float) (
                    StrictMath.sin(x * 0.145f + p1) * 0.60
                        + StrictMath.sin(x * 0.330f + p2) * 0.30
                        + StrictMath.sin(x * 0.710f + p3) * 0.10);
                height = base + ramp * hills * WorldSettings.HILL_AMPLITUDE;
            } else {
                float sea = (float) (
                    StrictMath.sin(x * 0.230f + p1) * 0.70
                        + StrictMath.sin(x * 0.510f + p2) * 0.30);
                height = base + sea * 1.2f;
            }

            int y = Math.round(height);
            if (x < shoreX) {
                // Вода: верхний тайл строго ниже уровня, иначе это уже суша.
                y = Math.min(y, water - 1);
            } else {
                // Суша: строго выше уровня, чтобы не было луж в низинах.
                y = Math.max(y, water + 1);
            }
            surface[x] = Math.max(WorldSettings.SOIL_Y_MIN,
                Math.min(y, WorldSettings.TERRAIN_MAX_Y));
        }
    }

    /** Высота поверхности в колонке (с зажимом в границы мира). */
    public int heightAt(int x) {
        int cx = Math.max(0, Math.min(x, surface.length - 1));
        return surface[cx];
    }

    /** Копия профиля: наружу не отдаём изменяемый массив. */
    public int[] heights() {
        return surface.clone();
    }

    /** Первая колонка суши (слева от неё — океан). */
    public int shoreX() {
        return shoreX;
    }

    /**
     * Линейный базовый профиль: глубокое дно слева, подъём, плато справа.
     * Возвращает высоту до наложения холмов.
     */
    public static float baseHeight(int x) {
        float slope = (float) (WorldSettings.WORLD_WIDTH - x)
            / WorldSettings.WORLD_WIDTH * WorldSettings.BEACH_SLOPE;
        float raw = WorldSettings.WORLD_HEIGHT - slope;
        return Math.max(WorldSettings.SOIL_Y_MIN,
            Math.min(raw, WorldSettings.SOIL_Y_MAX));
    }

    private static int findShore(int water) {
        for (int x = 0; x < WorldSettings.WORLD_WIDTH; x++) {
            if (baseHeight(x) >= water + 1) return x;
        }
        return WorldSettings.WORLD_WIDTH;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
