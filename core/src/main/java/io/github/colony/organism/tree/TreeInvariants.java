package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;

import java.util.ArrayList;
import java.util.List;

/**
 * Единая точка проверки инвариантов дерева.
 *
 * Два режима:
 *  1. Полная проверка (check / verify) — O(n). В конце Tree.update() при
 *     DEBUG_VERIFY=true, либо явно из тестов.
 *  2. Точечные assert'ы (assertXxx) — O(1). Используются inline в коде роста
 *     там, где fail-fast важен и проверка дешёвая.
 */
public final class TreeInvariants {

    /** Включить полную проверку в конце каждого Tree.update(). */
    public static boolean DEBUG_VERIFY = false;

    private TreeInvariants() {}

    // ================= FULL CHECK =================

    /** Полная проверка — возвращает список нарушений, не бросает. */
    public static List<String> check(Tree tree) {
        List<String> v = new ArrayList<>();
        WorldGrid world = tree.getWorld();

        if (tree.root.parent != null) v.add("root has non-null parent");
        if (!tree.allNodes.contains(tree.root)) v.add("root not in allNodes");

        for (TreeNode node : tree.allNodes) {
            String at = at(node);

            // parent links (без изменений)
            if (node != tree.root) {
                if (node.parent == null) {
                    v.add(at + " non-root has null parent");
                } else {
                    if (!tree.allNodes.contains(node.parent))
                        v.add(at + " parent not in allNodes");
                    else if (!node.parent.children.contains(node))
                        v.add(at + " not in parent.children");
                }
            }

            // tile occupancy (без изменений)
            if (node.tile != null) {
                EnvironmentTile t = world.getTile(node.gridX, node.gridY);
                if (t == null) v.add(at + " has tile but world.getTile returns null");
                else if (t != node.tile) v.add(at + " node.tile != world.getTile(gridX, gridY)");
                else if (t.getOccupantNode() != node) v.add(at + " tile.occupantNode != node");
            }

            // state != null гарантировано конструктором TreeNode

            for (TreeNode child : node.children) {
                if (!tree.allNodes.contains(child)) {
                    v.add(at(child) + " in " + at(node) + ".children but not in allNodes");
                } else if (child.parent != node) {
                    v.add(at(child) + " in " + at(node) + ".children but child.parent != node");
                }
            }

            if (!node.pendingXDirections.isEmpty()) {
                if (node.isClone || node.tile == null)
                    v.add(at + " has pendingXDirections but is not physical");
            }
        }

        for (Leaf leaf : tree.leaves) {
            EnvironmentTile t = world.getTile(leaf.gridX, leaf.gridY);
            if (t == null) v.add("leaf@" + leaf.gridX + "," + leaf.gridY + " out of map");
            else if (t.getOccupantLeaf() != leaf)
                v.add("leaf@" + leaf.gridX + "," + leaf.gridY + " tile.occupantLeaf mismatch");
            if (!tree.allNodes.contains(leaf.attachedTo))
                v.add("leaf@" + leaf.gridX + "," + leaf.gridY + " attachedTo not in allNodes");
        }

        for (Fruit fruit : tree.fruits) {
            EnvironmentTile t = world.getTile(fruit.gridX, fruit.gridY);
            if (t == null) v.add("fruit@" + fruit.gridX + "," + fruit.gridY + " out of map");
            else if (t.getOccupantFruit() != fruit)
                v.add("fruit@" + fruit.gridX + "," + fruit.gridY + " tile.occupantFruit mismatch");
            if (!tree.allNodes.contains(fruit.attachedTo))
                v.add("fruit@" + fruit.gridX + "," + fruit.gridY + " attachedTo not in allNodes");
        }

        return v;
    }

    /** Полная проверка — бросает при первом нарушении (сообщение — все нарушения). */
    public static void verify(Tree tree) {
        List<String> violations = check(tree);
        if (violations.isEmpty()) return;
        StringBuilder sb = new StringBuilder("Tree invariant violations (age=" + tree.age + "):");
        for (String s : violations) sb.append("\n  - ").append(s);
        throw new TreeInvariantException(sb.toString());
    }

    // ================= GRANULAR ASSERTS =================

    /** Инвариант 6: если у node есть tile, то tile.occupantNode == node. */
    public static void assertTileOccupancy(TreeNode node) {
        if (node.tile == null) return;
        EnvironmentTile t = node.owner.getWorld().getTile(node.gridX, node.gridY);
        if (t == null)
            throw new TreeInvariantException(at(node) + " has tile but world.getTile returns null");
        if (t != node.tile)
            throw new TreeInvariantException(at(node) + " node.tile != world.getTile(gridX, gridY)");
        if (node.tile.getOccupantNode() != node)
            throw new TreeInvariantException(at(node) + " tile.occupantNode != node");
    }

    /** BUD должен стоять на 'F' — иначе пайплайн позвал его в growForward зря. */
    public static void assertIsForwardAt(TreeNode node) {
        if (!TreeGrowth.isForwardAt(node))
            throw new TreeInvariantException(at(node) + " expected F at ruleIndex");
    }

    // ================= HELPERS =================

    public static String at(TreeNode node) {
        return node.type() + "@" + node.gridX + "," + node.gridY + (node.isClone ? " clone" : "");
    }
}
