package io.github.colony.environment;

import io.github.colony.organism.tree.Fruit;
import io.github.colony.organism.tree.Leaf;
import io.github.colony.organism.tree.TreeNode;

/**
 * Тайл мира: почва или воздух/вода, ресурсы, освещение и занятость.
 * <p>
 * Почвенные поля ({@link #water}, {@link #availableMinerals}, {@link #horizon})
 * меняет {@code SoilSystem}; занятость узлами/листьями/плодами — только через
 * {@link TileAuthority}, чтобы не было двух владельцев состояния.
 */
public class EnvironmentTile {

    // ---- публичное состояние: читается системами и рендером ----
    public boolean isSoil = false;

    public float availableLight = 1f;
    public float biologicalShade = 0f;

    public float availableMinerals = 0f;
    public float maxMinerals = 0f;

    /**
     * Вода в тайле — масса, а не доля. Ёмкость {@link #maxWater} (в MVP = 1.0
     * у всех тайлов; разница горизонтов — в скоростях переноса).
     * Инвариант: сумма воды активной почвы + {@link WaterCycle#tank()} постоянна.
     */
    public float water = 0f;
    public float maxWater = 1f;

    public boolean hasWater = false;
    public int baseDepth = 0;

    public SoilHorizon horizon = SoilHorizon.HUMUS;

    /** Влажность 0..1 — производная от массы, для отображения и старых проверок. */
    public float humidity() {
        return maxWater > 0f ? Math.min(1f, water / maxWater) : 0f;
    }

    /**
     * Положить минералы на тайл. Ёмкость мягкая: излишек не отбрасывается
     * (иначе ресурс теряется), а расходится по соседям в SoilSystem.
     */
    public void addMinerals(float amount) {
        if (amount <= 0f) return;
        availableMinerals += amount;
    }

    // ---- приватное состояние: только через TileAuthority ----
    private TreeNode occupantNode = null;
    private Leaf occupantLeaf = null;
    private Fruit occupantFruit = null;
    private int seedsCount = 0;

    public static final int MAX_SEEDS_PER_TILE = 3;

    // ================= READ (public) =================

    public TreeNode getOccupantNode() { return occupantNode; }
    public Leaf getOccupantLeaf() { return occupantLeaf; }
    public Fruit getOccupantFruit() { return occupantFruit; }
    public int getSeedsCount() { return seedsCount; }
    @Deprecated
    public boolean canAddSeed() { return seedsCount < MAX_SEEDS_PER_TILE; }

    // ================= MUTATORS (package-private, TileAuthority only) =================

    boolean placeNode(TreeNode node) {
        if (occupantNode != null) return false;
        occupantNode = node;
        return true;
    }

    void releaseNode(TreeNode expected) {
        if (occupantNode != expected) {
            throw new IllegalStateException(
                "releaseNode: occupant mismatch (expected=" + expected +
                    ", actual=" + occupantNode + ")");
        }
        occupantNode = null;
    }

    boolean placeLeaf(Leaf leaf) {
        if (occupantLeaf != null) return false;
        occupantLeaf = leaf;
        return true;
    }

    void releaseLeaf(Leaf expected) {
        if (occupantLeaf != expected) {
            throw new IllegalStateException("releaseLeaf: occupant mismatch");
        }
        occupantLeaf = null;
    }

    boolean placeFruit(Fruit fruit) {
        if (occupantFruit != null) return false;
        occupantFruit = fruit;
        return true;
    }

    void releaseFruit(Fruit expected) {
        if (occupantFruit != expected) {
            throw new IllegalStateException("releaseFruit: occupant mismatch");
        }
        occupantFruit = null;
    }

    boolean tryAddSeed() {
        if (seedsCount >= MAX_SEEDS_PER_TILE) return false;
        seedsCount++;
        return true;
    }

    void removeSeed() {
        if (seedsCount <= 0) {
            throw new IllegalStateException("removeSeed: seedsCount is already 0");
        }
        seedsCount--;
    }
}
