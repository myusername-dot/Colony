package io.github.colony.organism.tree;

/**
 * 8 направлений роста (R3). Индекс 0 — вверх, далее по часовой.
 * DX/DY — смещение в тайлах.
 * Индексы:
 *   0: ↑  (0, +1)
 *   1: ↗  (+1, +1)
 *   2: →  (+1, 0)
 *   3: ↘  (+1, -1)
 *   4: ↓  (0, -1)
 *   5: ↙  (-1, -1)
 *   6: ←  (-1, 0)
 *   7: ↖  (-1, +1)
 */
public final class Direction {

    public static final int COUNT = 8;

    public static final int[] DX = { 0,  1,  1,  1,  0, -1, -1, -1 };
    public static final int[] DY = { 1,  1,  0, -1, -1, -1,  0,  1 };

    public static int rotate(int dir, int delta) {
        int d = (dir + delta) % COUNT;
        if (d < 0) d += COUNT;
        return d;
    }

    public static int up()    { return 0; }
    public static int down()  { return 4; }

    private Direction() {}
}
