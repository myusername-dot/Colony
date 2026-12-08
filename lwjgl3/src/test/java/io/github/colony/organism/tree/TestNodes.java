package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;

/**
 * Хелпер <b>только для тестов</b>: собирает узлы нужного типа через
 * package-private состояния ({@link WoodState}, {@link RootState},
 * {@link BudState}, {@link DormantBudState}).
 * <p>
 * Нужен тестам из других пакетов (например {@code simulationengine.systems}):
 * после рефакторинга «инварианты внутрь TreeNode» конструктор принимает
 * {@link NodeState}, а реализации состояний намеренно package-private —
 * снаружи пакета их не назвать. Расширять production-API ради тестов не нужно:
 * этот класс лежит в test-sources.
 * <p>
 * Все методы используют тот же конструктор {@link TreeNode}, поэтому
 * структурные инварианты (клон без tile/parent, null state, не-корень без
 * правила) остаются в силе.
 */
public final class TestNodes {

    private TestNodes() {}

    /** Создать узел заданного типа. {@code isInSoil} по умолчанию — свойство тайла. */
    public static TreeNode create(Tree tree, TreeNode parent, CellType type,
                                  EnvironmentTile tile, int x, int y, int direction,
                                  boolean isClone, boolean isInSoil, String rule) {
        NodeState state = stateOf(type);
        return new TreeNode(tree, tile, parent, state, x, y, direction,
            isClone, isInSoil, rule);
    }

    /** Создать узел, поставить его на тайл и добавить в {@code tree.allNodes}. */
    public static TreeNode attach(Tree tree, CellType type, int x, int y) {
        EnvironmentTile tile = tree.getWorld().getTile(x, y);
        boolean isInSoil = tile != null && tile.isSoil;
        TreeNode node = create(tree, tree.root, type, tile, x, y, Direction.up(),
            false, isInSoil, "F");
        if (tile != null && !tree.getWorld().authority().tryPlaceNode(x, y, node)) {
            throw new IllegalStateException(
                "TestNodes.attach: tile " + x + "," + y + " already occupied");
        }
        tree.allNodes.add(node);
        return node;
    }

    public static NodeState stateOf(CellType type) {
        switch (type) {
            case WOOD:        return WoodState.INSTANCE;
            case ROOT:        return RootState.INSTANCE;
            case BUD:         return new BudState(0);
            case DORMANT_BUD: return new DormantBudState(0, 0);
            default:
                throw new IllegalArgumentException("TestNodes: unsupported type " + type);
        }
    }
}
