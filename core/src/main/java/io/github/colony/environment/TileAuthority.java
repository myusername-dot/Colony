package io.github.colony.environment;

import io.github.colony.organism.tree.Fruit;
import io.github.colony.organism.tree.Leaf;
import io.github.colony.organism.tree.TreeNode;

/**
 * Единственный владелец мутаций occupant* и seedsCount.
 * Все мутации проходят через эти методы.
 */
public final class TileAuthority {

    private final TileLookup lookup;

    public TileAuthority(TileLookup lookup) {
        this.lookup = lookup;
    }

    // ================= NODE =================

    /** Занять тайл узлом. false, если уже занят или тайл вне карты. */
    public boolean tryPlaceNode(int x, int y, TreeNode node) {
        EnvironmentTile t = lookup.get(x, y);
        return t != null && t.placeNode(node);
    }

    /** Освободить тайл. Бросает, если там не expected. */
    public void releaseNode(int x, int y, TreeNode expected) {
        EnvironmentTile t = lookup.get(x, y);
        if (t != null) t.releaseNode(expected);
    }

    // ================= LEAF =================

    public boolean tryPlaceLeaf(int x, int y, Leaf leaf) {
        EnvironmentTile t = lookup.get(x, y);
        return t != null && t.placeLeaf(leaf);
    }

    public void releaseLeaf(int x, int y, Leaf expected) {
        EnvironmentTile t = lookup.get(x, y);
        if (t != null) t.releaseLeaf(expected);
    }

    // ================= FRUIT =================

    public boolean tryPlaceFruit(int x, int y, Fruit fruit) {
        EnvironmentTile t = lookup.get(x, y);
        return t != null && t.placeFruit(fruit);
    }

    public void releaseFruit(int x, int y, Fruit expected) {
        EnvironmentTile t = lookup.get(x, y);
        if (t != null) t.releaseFruit(expected);
    }

    // ================= SEED =================

    /** true, если лимит не превышен и счётчик увеличен. */
    public boolean tryAddSeed(int x, int y) {
        EnvironmentTile t = lookup.get(x, y);
        return t != null && t.tryAddSeed();
    }

    /** Бросает, если счётчик уже 0. */
    public void removeSeed(int x, int y) {
        EnvironmentTile t = lookup.get(x, y);
        if (t != null) t.removeSeed();
    }
}
