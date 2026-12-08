package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;

public class Fruit {
    public final TreeNode attachedTo;
    public final int gridX;
    public final int gridY;
    public final int direction;

    /** Сколько тиков ещё должно пройти с оплатой, чтобы плод созрел. */
    public int ripeTicksLeft;

    /** Сколько тиков подряд дерево не смогло оплатить кормление плода. */
    public int failedFeedTicks = 0;

    public final Genome genome;

    // Стоимость одной порции (за тик)
    public final float costPerTickEnergy;
    public final float costPerTickWater;
    public final float costPerTickMinerals;

    /** Накопленные ресурсы плода: перейдут в семя, а не возьмутся из воздуха. */
    public float storedEnergy = 0f;
    public float storedWater = 0f;
    public float storedMinerals = 0f;

    public Fruit(TreeNode attachedTo, int gridX, int gridY, int direction, Genome genome) {
        this.attachedTo = attachedTo;
        this.gridX = gridX;
        this.gridY = gridY;
        this.direction = direction;
        this.genome = genome;
        this.ripeTicksLeft = genome.epigenetics.fruitMaturityAge;
        this.costPerTickEnergy = genome.epigenetics.seedCostEnergy / genome.epigenetics.fruitMaturityAge;
        this.costPerTickWater = genome.epigenetics.seedCostWater / genome.epigenetics.fruitMaturityAge;
        this.costPerTickMinerals = genome.epigenetics.seedCostMinerals / genome.epigenetics.fruitMaturityAge;
    }

    public boolean isRipe() {
        return ripeTicksLeft <= 0;
    }
}
