package io.github.colony.organism.tree;

/**
 * Снимок состояния дерева для принятия решений о росте.
 * Собирается один раз в начале growFiltered, читается pure-функциями.
 * НЕ содержит ссылок на TreeNode — только скаляры.
 */
public final class TickSnapshot {

    private final int age;
    private final int totalNodesExcludingBuds;
    private final float energy;
    private final float water;
    private final float minerals;
    private final Tree.StressType stress;
    private final boolean isMature;
    private final float growCostWater;
    private final float growCostEnergy;
    private final float growCostMinerals;
    private final float growthSafetyFactor;
    private final int nodesPerMaxF;

    public TickSnapshot(int age, int totalNodesExcludingBuds,
                        float energy, float water, float minerals,
                        Tree.StressType stress, boolean isMature,
                        float growCostWater, float growCostEnergy, float growCostMinerals,
                        float growthSafetyFactor, int nodesPerMaxF) {
        this.age = age;
        this.totalNodesExcludingBuds = totalNodesExcludingBuds;
        this.energy = energy;
        this.water = water;
        this.minerals = minerals;
        this.stress = stress;
        this.isMature = isMature;
        this.growCostWater = growCostWater;
        this.growCostEnergy = growCostEnergy;
        this.growCostMinerals = growCostMinerals;
        this.growthSafetyFactor = growthSafetyFactor;
        this.nodesPerMaxF = nodesPerMaxF;
    }

    public static TickSnapshot of(Tree tree) {
        int count = 0;
        for (TreeNode node : tree.allNodes) {
            if (!node.isBud()) count++;
        }
        return new TickSnapshot(
            tree.age,
            count,
            tree.pool.energy,
            tree.pool.water,
            tree.pool.minerals,
            tree.metabolism.getCurrentStress(),
            tree.isMature,
            tree.genome.epigenetics.growCostWater,
            tree.genome.epigenetics.growCostEnergy,
            tree.genome.epigenetics.growCostMinerals,
            tree.genome.epigenetics.growthSafetyFactor,
            tree.genome.epigenetics.nodesPerMaxF
        );
    }

    public int getAge() { return age; }
    public int getTotalNodesExcludingBuds() { return totalNodesExcludingBuds; }
    public float getEnergy() { return energy; }
    public float getWater() { return water; }
    public float getMinerals() { return minerals; }
    public Tree.StressType getStress() { return stress; }
    public boolean isMature() { return isMature; }
    public float getGrowCostWater() { return growCostWater; }
    public float getGrowCostEnergy() { return growCostEnergy; }
    public float getGrowCostMinerals() { return growCostMinerals; }
    public float getGrowthSafetyFactor() { return growthSafetyFactor; }
    public int getNodesPerMaxF() { return nodesPerMaxF; }
}
