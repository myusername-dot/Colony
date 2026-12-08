package io.github.colony.organism.tree;

/**
 * Логирование состояния дерева (тик за тиком).
 *
 * Отделено от Tree, чтобы:
 *  - Tree не знал о формате лога;
 *  - включение/выключение отладки не требовало правок в Tree;
 *  - в будущем можно было перейти на SLF4J / structured logging.
 *
 * Формат лога (пример):
 *   d042 n= 12 s=N E=  50.0 W=  25.0 M=  22.0 fBa= 2 fBr= 1 dBa= 0 dBr= 0 a+1 r+0 L= 2 Le=0.85
 *
 * Где:
 *  dNNN       — возраст дерева;
 *  n=        — общее число узлов;
 *  s=        — тип стресса (N/E/W/M);
 *  E/W/M     — пул ресурсов;
 *  fBa/fBr   — F-BUD воздушные/корневые;
 *  dBa/dBr   — DORMANT_BUD воздушные/корневые;
 *  a±N r±N   — прирост воздушных/корневых узлов за тик;
 *  L=        — число листьев;
 *  Le=       — средняя эффективность листьев (0..1).
 */
public class TreeLogger {

    /**
     * Глобальный флаг: логировать ли тик каждого дерева.
     * Включается/выключается в одном месте; не final, чтобы тесты и отладка
     * могли переключать его в рантайме.
     */
    public static boolean DEBUG_TREE = false;

    private final Tree tree;

    // Счётчики за прошлый тик (для delta)
    private int lastAerialCount = 0;
    private int lastRootCount = 0;

    public TreeLogger(Tree tree) {
        this.tree = tree;
    }

    /**
     * Записать строку лога за текущий тик (если DEBUG_TREE).
     * Вызывается в конце Tree.update().
     */
    public void logTreeTick() {
        if (!DEBUG_TREE) return;

        int aerial = countAerialNodes();
        int root = countRootNodes();
        int deltaAerial = aerial - lastAerialCount;
        int deltaRoot = root - lastRootCount;
        lastAerialCount = aerial;
        lastRootCount = root;

        float avgStructural = 0f;
        float avgPhoto = 0f;
        if (!tree.leaves.isEmpty()) {
            for (Leaf l : tree.leaves) {
                avgStructural += l.structuralEfficiency;
                avgPhoto += l.photosyntheticEfficiency;
            }
            avgStructural /= tree.leaves.size();
            avgPhoto /= tree.leaves.size();
        }

        char stressChar = stressChar();

        // Подсчёт F-кандидатов и DORMANT_BUD
        int fBa = 0, fBr = 0, dBa = 0, dBr = 0;
        for (TreeNode n : tree.allNodes) {
            if (n.isDormantBud()) {
                if (n.isInSoilContext) dBr++; else dBa++;
                continue;
            }
            if (!n.isBud()) continue;
            if (!n.isGrowing()) continue;
            if (n.currentBudSymbol() != 'F') continue;
            if (n.isInSoilContext) fBr++; else fBa++;
        }

        System.out.printf(
            "d%03d n=%3d s=%c E=%6.1f W=%6.1f M=%6.1f fBa=%2d fBr=%2d dBa=%2d dBr=%2d a%+d r%+d L=%2d LeS=%.2f LeP=%.2f%n",
            tree.age, tree.allNodes.size(), stressChar,
            tree.pool.energy, tree.pool.water, tree.pool.minerals,
            fBa, fBr, dBa, dBr,
            deltaAerial, deltaRoot,
            tree.leaves.size(), avgStructural, avgPhoto
        );
    }

    // ================= ВСПОМОГАТЕЛЬНЫЕ =================

    /** Число воздушных узлов (без BUD и DORMANT_BUD? — нет, все без BUD). */
    private int countAerialNodes() {
        int c = 0;
        for (TreeNode n : tree.allNodes) {
            if (!n.isInSoilContext && !n.isBud()) c++;
        }
        return c;
    }

    /** Число корневых узлов (без BUD). */
    private int countRootNodes() {
        int c = 0;
        for (TreeNode n : tree.allNodes) {
            if (n.isInSoilContext && !n.isBud()) c++;
        }
        return c;
    }

    /** Символ стресса для лога: N/E/W/M. */
    private char stressChar() {
        switch (tree.metabolism.getCurrentStress()) {
            case NONE:     return 'N';
            case ENERGY:   return 'E';
            case WATER:    return 'W';
            case MINERALS: return 'M';
            default:       return ' ';
        }
    }
}
