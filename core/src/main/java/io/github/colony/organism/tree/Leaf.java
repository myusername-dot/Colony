package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;

/**
 * Лист — отдельная сущность, привязанная к узлу дерева.
 * Не занимает тайл как TreeNode — висит «рядом» с узлом.
 * Фотосинтезирует, стареет, отпадает.
 */
public class Leaf {

    /**
     * Узел, к которому прикреплён лист.
     */
    public final TreeNode attachedTo;

    /**
     * Тайл, где висит лист.
     */
    public final int gridX;
    public final int gridY;

    /**
     * Возраст листа.
     */
    public int age = 0;

    /**
     * Максимальный возраст (из генома).
     */
    public final int maxAge;

    /**
     * Накопленные минералы (для возврата при отпадении).
     */
    public float mineralContent;

    /**
     * Коэффициент фотосинтеза (из генома на момент создания листа).
     * НЕ обновляется при мутации родителя — старые листья сохраняют старое значение.
     */
    public final float photosynthesisRate;

    /**
     * Коэффициент затенения (из генома).
     */
    public final float shadingStrength;

    /**
     * Кривая эффективности: 0 — только что вырос, 1 — максимальная эффективность.
     */
    public float efficiency = 0f;
    /**
     * Эффективность с учётом стресса: возрастная efficiency × водный стресс.
     * Обновляется в Tree.collectResources().
     * Используется для фотосинтеза и транспирации.
     */
    public float structuralEfficiency = 0f;
    public float photosyntheticEfficiency = 0f;

    public final int direction;

    public Leaf(TreeNode attachedTo, int gridX, int gridY, int direction, Genome genome) {
        this.attachedTo = attachedTo;
        this.gridX = gridX;
        this.gridY = gridY;
        this.direction = direction;
        this.maxAge = genome.epigenetics.leafMaxAge;
        this.photosynthesisRate = genome.epigenetics.leafPhotosynthesisRate;
        this.shadingStrength = genome.epigenetics.leafShadingStrength;
        this.mineralContent = genome.epigenetics.leafMineralContent;
    }

    /**
     * Обновить эффективность по возрасту (0..1).
     */
    public void updateEfficiency(Genome genome) {
        if (age < genome.epigenetics.leafMaturityAge()) {
            // Молодой лист: линейный рост эффективности
            efficiency = (float) age / genome.epigenetics.leafMaturityAge();
        } else if (age < genome.epigenetics.leafPeakEndAge()) {
            // Пик эффективности
            efficiency = 1f;
        } else {
            // Старение: линейное падение до 0
            int peakEnd = genome.epigenetics.leafPeakEndAge();
            float decline = (float) (age - peakEnd) / Math.max(1, maxAge - peakEnd);
            efficiency = Math.max(0f, 1f - decline);
        }
    }

    public boolean isDead() {
        return age >= maxAge;
    }
}
