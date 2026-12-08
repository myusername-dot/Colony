package io.github.colony.organism.tree;

/**
 * Состояние узла. Заменяет поля type + ruleIndex + wakeCooldown.
 *
 * Инварианты, ставшие структурными:
 *  - wakeCooldown существует только у DormantBudState;
 *  - ruleIndex допустим только у BudState/DormantBudState;
 *  - "BUD с wakeCooldown" невозможно представить.
 *
 * Java 8: вместо sealed-interface используем package-private реализации
 * с package-private конструкторами. Внешний код не может создать
 * собственную реализацию и не может перевести узел в невалидное состояние.
 */
public interface NodeState {
    CellType type();
}

// ============================================================

/** BUD: активно растёт по правилу. ruleIndex mutable-guarded. */
final class BudState implements NodeState {
    private int ruleIndex;

    BudState(int ruleIndex) {
        if (ruleIndex < 0)
            throw new TreeInvariantException("BudState: ruleIndex < 0: " + ruleIndex);
        this.ruleIndex = ruleIndex;
    }

    @Override public CellType type() { return CellType.BUD; }

    int ruleIndex() { return ruleIndex; }

    /** Продвинуть на один символ. Верхнюю границу проверяет TreeNode.isGrowing(). */
    void advance() { ruleIndex++; }

    /** Переход на closeIdx+1 из branch(). */
    void setRuleIndex(int idx) {
        if (idx < 0) throw new TreeInvariantException("BudState.setRuleIndex < 0");
        this.ruleIndex = idx;
    }

    /** BUD → DORMANT_BUD (столкновение с чужим деревом). */
    DormantBudState toDormant(int cooldown) {
        return new DormantBudState(ruleIndex, cooldown);
    }
}

// ============================================================

/** DORMANT_BUD: ждёт освобождения тайла. ruleIndex заморожен. */
final class DormantBudState implements NodeState {
    private final int ruleIndex;
    private int wakeCooldown;

    DormantBudState(int ruleIndex, int cooldown) {
        if (ruleIndex < 0)
            throw new TreeInvariantException("DormantBudState: ruleIndex < 0: " + ruleIndex);
        if (cooldown < 0)
            throw new TreeInvariantException("DormantBudState: cooldown < 0: " + cooldown);
        this.ruleIndex = ruleIndex;
        this.wakeCooldown = cooldown;
    }

    @Override public CellType type() { return CellType.DORMANT_BUD; }

    int ruleIndex() { return ruleIndex; }
    int wakeCooldown() { return wakeCooldown; }
    boolean isReady() { return wakeCooldown <= 0; }

    void decrementCooldown() { if (wakeCooldown > 0) wakeCooldown--; }

    void resetCooldown(int c) {
        if (c < 0) throw new TreeInvariantException("resetCooldown < 0");
        this.wakeCooldown = c;
    }

    /** DORMANT_BUD → BUD (пробуждение). */
    BudState toBud() { return new BudState(ruleIndex); }
}

// ============================================================

final class WoodState implements NodeState {
    static final WoodState INSTANCE = new WoodState();
    private WoodState() {}
    @Override public CellType type() { return CellType.WOOD; }
}

// ============================================================

final class RootState implements NodeState {
    static final RootState INSTANCE = new RootState();
    private RootState() {}
    @Override public CellType type() { return CellType.ROOT; }
}
