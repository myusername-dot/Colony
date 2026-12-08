package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;

/**
 * Тропизм корней: правило L-системы задаёт структуру ветвления, а курс
 * в почве правится на один шаг к более богатому тайлу.
 * <p>
 * Сравниваются три варианта: текущее направление и повороты на ±1 шаг.
 * Оценка тайла — влажность и минералы (в долях ёмкости) плюс бонус за рост
 * вниз, чтобы корни не расползались горизонтально в верхнем слое.
 * <p>
 * <b>Детерминизм без дрейфа.</b> Порядок перебора кандидатов зависит от
 * чётности возраста дерева: на чётных тиках сначала поворот по часовой,
 * на нечётных — против. Фиксированный порядок заставил бы все корни
 * систематически заворачиваться в одну сторону, а рандом сломал бы
 * воспроизводимость golden-тестов.
 */
public final class RootForaging {

    /** Вес влажности тайла. */
    public static final float WATER_WEIGHT = 1.0f;
    /** Вес минералов тайла. */
    public static final float MINERAL_WEIGHT = 0.6f;
    /** Бонус за рост вниз: корни должны уходить вглубь, а не стелиться. */
    public static final float GRAVITY_BONUS = 0.1f;
    /** Насколько сосед должен быть лучше, чтобы корень повернул. */
    public static final float HYSTERESIS = 0.15f;

    private RootForaging() {
    }

    /**
     * Куда расти: базовое направление или поворот на шаг к лучшему тайлу.
     *
     * @return выбранное направление (индекс {@link Direction})
     */
    public static int choose(Tree tree, TreeNode node) {
        if (!node.isInSoilContext) return node.direction;

        int base = node.direction;
        int best = base;
        float bestScore = score(tree, node, base);

        // Чётность возраста задаёт порядок: без этого все корни заворачивались
        // бы в одну сторону (систематический дрейф), а рандом сломал бы golden
        boolean clockwiseFirst = (tree.age & 1) == 0;
        int[] turns = clockwiseFirst ? new int[]{1, -1} : new int[]{-1, 1};
        for (int turn : turns) {
            int dir = Direction.rotate(base, turn);
            float s = score(tree, node, dir);
            if (s > bestScore + HYSTERESIS) {
                best = dir;
                bestScore = s;
            }
        }
        return best;
    }

    /**
     * Оценка тайла в направлении {@code dir}. Отрицательная — идти нельзя
     * (не почва, занято, подводная граница или край карты).
     */
    public static float score(Tree tree, TreeNode node, int dir) {
        int nx = node.gridX + Direction.DX[dir];
        int ny = node.gridY + Direction.DY[dir];

        EnvironmentTile tile = tree.getWorld().getTile(nx, ny);
        if (tile == null || !tile.isSoil) return -1f;
        if (tile.getOccupantNode() != null) return -1f;
        // Подводная почва — граница вне баланса, корням туда нельзя
        if (ny <= tree.getWorld().soilFloor()) return -1f;
        // И левее первой суши (под океаном) — тоже нельзя
        if (nx < tree.getWorld().plantZoneMinX()) return -1f;

        float s = tile.humidity() * WATER_WEIGHT;
        float mineralSaturation = tile.maxMinerals > 0f
            ? tile.availableMinerals / tile.maxMinerals
            : 0f;
        s += mineralSaturation * MINERAL_WEIGHT;
        if (dir == Direction.down()) s += GRAVITY_BONUS;
        return s;
    }
}
