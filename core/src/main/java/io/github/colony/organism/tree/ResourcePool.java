package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;

/**
 * Общий пул ресурсов организма.
 * Узлы не хранят ресурсы — только пополняют пул и тратят из него.
 */
public class ResourcePool {

    public float energy;
    public float water;
    public float minerals;

    public ResourcePool(float energy, float water, float minerals) {
        this.energy = energy;
        this.water = water;
        this.minerals = minerals;
    }

    public static ResourcePool empty() {
        return new ResourcePool(0f, 0f, 0f);
    }

    public static ResourcePool seedStartingPool(Genome g) {
        // Семя несёт ровно столько, сколько стоит его создание
        return new ResourcePool(g.epigenetics.seedCostEnergy, g.epigenetics.seedCostWater, g.epigenetics.seedCostMinerals);
    }

    /**
     * Списать ресурсы, если хватает. Вернуть true, если списание удалось.
     */
    public boolean trySpend(float e, float w, float m) {
        if (energy < e || water < w || minerals < m) return false;
        energy -= e;
        water -= w;
        minerals -= m;
        return true;
    }

    public void add(float e, float w, float m) {
        energy += e;
        water += w;
        minerals += m;
    }

    public boolean isEmpty() {
        return energy <= 0f && water <= 0f && minerals <= 0f;
    }

    public ResourcePool copy() {
        return new ResourcePool(energy, water, minerals);
    }

    @Override
    public String toString() {
        return "ResourcePool{" +
            "energy=" + energy +
            ", water=" + water +
            ", minerals=" + minerals +
            '}';
    }
}
