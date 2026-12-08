package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class TreeNode {

    // ================= СТРУКТУРА (установлено при создании) =================
    public TreeNode parent;
    public final List<TreeNode> children = new ArrayList<>();
    public final List<RegrowSlot> regrowSlots = new ArrayList<>();
    public EnvironmentTile tile;               // mutable: removeNode() обнуляет
    public final int gridX;
    public final int gridY;
    public final Tree owner;
    public final boolean isClone;
    public final boolean isInSoilContext;
    public final String ruleString;            // "" только у root; у остальных — не null
    public final Map<Integer, Integer> bracketPairs;   // null если ruleString == null

    // ================= MUTABLE RUNTIME =================
    public int age = 0;
    public boolean isFruiting = false;
    public float localLight = 1f;
    public float localHumidity = 0f;
    public float localMinerals = 0f;
    public int direction = Direction.up();
    public final List<Integer> pendingXDirections = new ArrayList<>();

    // ================= STATE =================
    private NodeState state;

    // ================= КОНСТРУКТОР =================
    public TreeNode(Tree owner, EnvironmentTile tile, TreeNode parent,
                    NodeState state, int gridX, int gridY, int direction,
                    boolean isClone, boolean isInSoil, String ruleString) {
        if (state == null) throw new TreeInvariantException("TreeNode: null state");
        if (isClone && tile != null)
            throw new TreeInvariantException("TreeNode: clone with tile @ " + gridX + "," + gridY);
        if (isClone && parent == null)
            throw new TreeInvariantException(
                "TreeNode: clone without parent @ " + gridX + "," + gridY);
        if (parent != null && ruleString == null)
            throw new TreeInvariantException(
                "TreeNode: non-root with null ruleString @ " + gridX + "," + gridY);

        this.owner = owner;
        this.tile = tile;
        this.parent = parent;
        this.state = state;
        this.gridX = gridX;
        this.gridY = gridY;
        this.direction = direction;
        this.isClone = isClone;
        this.isInSoilContext = isInSoil;
        this.ruleString = ruleString;
        this.bracketPairs = ruleString == null ? null : Tree.buildBracketPairs(ruleString);

        if (parent != null) parent.children.add(this);
    }

    // ================= STATE ACCESS =================
    public CellType type() { return state.type(); }

    NodeState state() { return state; }

    void setState(NodeState newState) {
        if (newState == null) throw new TreeInvariantException("setState(null)");
        this.state = newState;
    }

    public boolean isBud()         { return state instanceof BudState; }
    public boolean isDormantBud()  { return state instanceof DormantBudState; }
    public boolean isWood()        { return state instanceof WoodState; }
    public boolean isRoot()        { return state instanceof RootState; }

    /** BUD, у которого ещё не кончилось правило. */
    public boolean isGrowing() {
        return state instanceof BudState
            && ruleString != null
            && ((BudState) state).ruleIndex() < ruleString.length();
    }

    /** Вызывать только если isBud(); иначе — TreeInvariantException. */
    BudState budState() {
        if (!(state instanceof BudState))
            throw new TreeInvariantException(
                type() + "@" + gridX + "," + gridY + " expected BUD state, got " + type());
        return (BudState) state;
    }

    DormantBudState dormantState() {
        if (!(state instanceof DormantBudState))
            throw new TreeInvariantException(
                type() + "@" + gridX + "," + gridY + " expected DORMANT_BUD, got " + type());
        return (DormantBudState) state;
    }

    /** Текущий символ BUD. Безопасно только если isGrowing(). */
    public char currentBudSymbol() {
        if (!isGrowing())
            throw new TreeInvariantException(TreeInvariants.at(this) + " currentBudSymbol on non-growing BUD");
        return ruleString.charAt(budState().ruleIndex());
    }

    /**
     * Физический предок, которому принадлежит X-клон.
     * Для non-clone с tile — сам узел. Для clone — walk up по parent.
     */
    public TreeNode currentXHost() {
        TreeNode p = this;
        while (p != null && p.tile == null) p = p.parent;
        if (p == null)
            throw new TreeInvariantException(
                type() + "@" + gridX + "," + gridY + " has no physical ancestor");
        return p;
    }

    public int getWakeCooldown() {
        if (!(state instanceof DormantBudState))
            throw new TreeInvariantException(type() + " is not DORMANT_BUD");
        return ((DormantBudState) state).wakeCooldown();
    }

    // ================= REGROW SLOT =================
    public RegrowSlot getSlot(int direction) {
        for (RegrowSlot slot : regrowSlots) {
            if (slot.direction == direction) return slot;
        }
        throw new IllegalStateException(
            "getSlot: slot not found for direction " + direction +
                " at node " + gridX + "," + gridY + " type=" + type());
    }

    public RegrowSlot getOrCreateSlot(int direction) {
        for (RegrowSlot slot : regrowSlots) {
            if (slot.direction == direction) return slot;
        }
        RegrowSlot slot = new RegrowSlot(direction);
        regrowSlots.add(slot);
        return slot;
    }

    public RegrowSlot findRegrowableSlot() {
        for (RegrowSlot slot : regrowSlots) {
            if (!slot.isOccupied && slot.regrowCooldown <= 0) return slot;
        }
        return null;
    }

    /**
     * ruleIndex текущего состояния: для BUD/DORMANT_BUD — позиция в правиле,
     * иначе -1. Публичный API для рендера/отладки.
     */
    public int ruleIndex() {
        if (state instanceof BudState)        return ((BudState) state).ruleIndex();
        if (state instanceof DormantBudState) return ((DormantBudState) state).ruleIndex();
        return -1;
    }

    // ================= MISC =================
    public boolean isTerminal() { return children.isEmpty(); }

    public void detachFromParent() {
        if (parent != null) parent.children.remove(this);
    }

    // ================= FACTORY =================
    public static TreeNode createBud(Tree tree, TreeNode parent, EnvironmentTile tile,
                                     int gridX, int gridY, int direction,
                                     String ruleString, int ruleIndex,
                                     boolean isClone, boolean isInSoil) {
        BudState state = new BudState(ruleIndex);
        TreeNode bud = new TreeNode(tree, tile, parent, state, gridX, gridY,
            direction, isClone, isInSoil, ruleString);
        if (tile != null) {
            if (!tree.getWorld().authority().tryPlaceNode(gridX, gridY, bud)) {
                throw new TreeInvariantException(
                    "createBud: tile " + gridX + "," + gridY + " already occupied");
            }
        }
        return bud;
    }

    /** Слот для листа/фрукта. */
    public static class RegrowSlot {
        public final int direction;
        public boolean isOccupied = false;
        public int regrowCooldown = 0;

        public RegrowSlot(int direction) { this.direction = direction; }
    }
}
