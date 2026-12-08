package io.github.colony.organism.tree;

import io.github.colony.organism.genome.EpigeneticChromosome;

/**
 * Стресс дерева: давление по каждому ресурсу, доминирующий тип и его сила.
 * <p>
 * Раньше проверки шли жёстким списком «энергия → вода → минералы», поэтому
 * дерево, голодающее по двум ресурсам сразу, сообщало только про первый, а
 * реакция была бинарной (стресс есть/нет). Здесь считается давление
 * {@code 0..1} по каждому ресурсу, берётся максимум, а сила стресса
 * сглаживается и управляет темпом роста (а для воды — ещё и фотосинтезом).
 * <p>
 * Порог каждого ресурса — {@code perNode × узлов}: он растёт вместе
 * с деревом, поэтому крупному организму нужен больший запас.
 * <p>
 * Давление {@code 0..1} — это доля «недобора» до порога: 0 — запас выше
 * порога, 1 — пул пуст. Мёртвая зона отсекает дребезг у самого порога,
 * но НЕ отключает стресс при критическом обеднении пула.
 */
public final class TreeStress {

    /** Ниже этого давления стресса нет (дребезг у порога, не «зона смерти»). */
    public static final float DEAD_ZONE = 0.1f;

    private final Tree tree;

    private Tree.StressType current = Tree.StressType.NONE;
    /** Сглаженная сила стресса: 0 — норма, 1 — предельное угнетение. */
    private float severity = 0f;
    /**
     * Сглаженная продуктивность. Сглаживаем не только {@link #severity}, но и
     * сам выход: при смене доминирующего стресса WATER→ENERGY условие
     * {@code current != WATER} даёт цель 1, но лист не должен распрямляться
     * за один тик — иначе визуально «мигает» свёрнутость.
     */
    private float vigor = 1f;

    TreeStress(Tree tree) {
        this.tree = tree;
    }

    public Tree.StressType current() { return current; }

    /** Сглаженная сила стресса: 0 — норма, 1 — предельное угнетение. */
    public float severity() { return severity; }

    /**
     * Коэффициент продуктивности: 1.0 в норме, при полном стрессе падает до
     * {@code genome.waterStressWiltFactor} (ген, а не константа — глубина
     * угнетения может эволюционировать).
     */
    public float vigor() {
        return vigor;
    }

    /**
     * Пересчитать стресс.
     */
    public void update() {
        int nodes = tree.allNodes.size();
        EpigeneticChromosome genes = tree.genome.epigenetics;

        float energyThreshold = genes.stressEnergyPerNode * nodes;
        float waterThreshold = genes.stressWaterPerNode * nodes;
        float mineralThreshold = genes.stressMineralPerNode * nodes;

        float energyPressure = pressure(tree.pool.energy, energyThreshold);
        float waterPressure = pressure(tree.pool.water, waterThreshold);
        float mineralPressure = pressure(tree.pool.minerals, mineralThreshold);

        // Давление растёт к 1 при опустошении пула, поэтому берём максимум.
        // DEAD_ZONE — нижняя отсечка: у самого порога стресс ещё не включаем.
        Tree.StressType type = Tree.StressType.NONE;
        float worst = DEAD_ZONE;
        if (energyPressure > worst) { worst = energyPressure; type = Tree.StressType.ENERGY; }
        if (waterPressure > worst) { worst = waterPressure; type = Tree.StressType.WATER; }
        if (mineralPressure > worst) { worst = mineralPressure; type = Tree.StressType.MINERALS; }

        current = type;
        float target = (type == Tree.StressType.NONE) ? 0f : worst;

        float transition = Math.max(1f, genes.wiltTransitionTicks);
        severity += (target - severity) / transition;
        if (severity < 0f) severity = 0f;
        if (severity > 1f) severity = 1f;

        // Минеральный голод не «душит» фотосинтез: он лишь перераспределяет
        // рост в корни (см. Tree.update). Хлороз — только для воды.
        // Условие оставляем, но сглаживаем САМ выход: смена доминанты не
        // должна распрямлять листья за один тик.
        float floor = genes.waterStressWiltFactor;
        // Цель берём от СЫРОГО водного давления, а не от уже сглаженной
        // severity: иначе получаем двойное сглаживание и вдвое более медленный
        // отклик. Так траектория та же, что была у severity, но при смене
        // доминанты WATER→ENERGY лист распрямляется плавно, а не за тик.
        float targetVigor = (current == Tree.StressType.WATER)
            ? 1f - (1f - floor) * waterPressure
            : 1f;
        vigor += (targetVigor - vigor) / transition;
        if (vigor < floor) vigor = floor;
        if (vigor > 1f) vigor = 1f;
    }

    /** Давление ресурса: 1.0 при пустом пуле, 0 при запасе выше порога. */
    private static float pressure(float value, float threshold) {
        if (threshold <= 0f) return 0f;
        return clamp01(1f - value / threshold);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(v, 1f));
    }
}
