// src/test/java/io/github/colony/organism/TreeNodeTest.java
package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.organism.genome.Genome;
import io.github.colony.random.RandomSource;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TreeNodeTest {

    private Tree newTree() {
        MockWorldGrid world = new io.github.colony.environment.MockWorldGrid(10, 10);
        return new Tree(Genome.defaultGenome(), 0, 0, world.getTile(0, 0), world,
            new ResourcePool(0, 0, 0), new RandomSource(42L));
    }

    // ================= hasPhysicalChildren =================

    @Test
    void hasPhysicalChildren_emptyNode_returnsFalse() {
        Tree tree = newTree();
        TreeNode node = new TreeNode(tree, null, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        Assertions.assertThat(LSystemInterpreter.hasPhysicalChildren(node)).isFalse();
    }

    @Test
    void hasPhysicalChildren_oneWoodChild_returnsTrue() {
        Tree tree = newTree();
        TreeNode parent = new TreeNode(tree, null, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        TreeNode child = new TreeNode(tree, null, parent, WoodState.INSTANCE,
            1, 0, Direction.up(), false, false, "F");
        assertThat(LSystemInterpreter.hasPhysicalChildren(parent)).isTrue();
    }

    @Test
    void hasPhysicalChildren_oneBudChild_returnsTrue() {
        Tree tree = newTree();
        TreeNode parent = new TreeNode(tree, tree.root.tile, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        // BUD с tile — физический (проросший)
        TreeNode child = new TreeNode(tree, tree.root.tile, parent, new BudState(0),
            1, 0, Direction.up(), false, false, "F");
        assertThat(LSystemInterpreter.hasPhysicalChildren(parent)).isTrue();
    }

    @Test
    void hasPhysicalChildren_oneDormantBudChild_returnsTrue() {
        Tree tree = newTree();
        TreeNode parent = new TreeNode(tree, tree.root.tile, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        TreeNode child = new TreeNode(tree, tree.root.tile, parent, new DormantBudState(0, 0),
            1, 0, Direction.up(), false, false, "F");
        assertThat(LSystemInterpreter.hasPhysicalChildren(parent)).isTrue();
    }

    @Test
    void hasPhysicalChildren_virtualBudChild_returnsFalse() {
        Tree tree = newTree();
        TreeNode parent = new TreeNode(tree, tree.root.tile, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        // BUD без tile — виртуальный ребёнок (клон)
        TreeNode child = new TreeNode(tree, null, parent, new BudState(0),
            1, 0, Direction.up(), true, false, "F");
        assertThat(LSystemInterpreter.hasPhysicalChildren(parent)).isFalse();
    }

    @Test
    void hasPhysicalChildren_virtualCloneWithoutTile_returnsFalse() {
        Tree tree = newTree();
        TreeNode parent = new TreeNode(tree, null, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        TreeNode clone = new TreeNode(tree, null, parent, new BudState(0),
            0, 0, Direction.up(), true, false, "F");
        // hasPhysicalChildren(clone) смотрит на детей клона, а не на самого клона
        assertThat(LSystemInterpreter.hasPhysicalChildren(clone)).isFalse();
    }

    @Test
    void hasPhysicalChildren_withPendingX_returnsTrue() {
        Tree tree = newTree();
        TreeNode node = new TreeNode(tree, null, tree.root, WoodState.INSTANCE,
            0, 0, Direction.up(), false, false, "F");
        node.pendingXDirections.add(Direction.up());
        assertThat(LSystemInterpreter.hasPhysicalChildren(node)).isTrue();
    }

    // ================= createBud =================

    @Test
    void createBud_setsAllFields() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode parent = tw.tree.root;
        EnvironmentTile tile = tw.world.getTile(5, 6);

        // isClone=false: клон с tile структурно невозможен
        TreeNode bud = TreeNode.createBud(tw.tree, parent, tile, 5, 6, 2,
            "F[+X]", 1, false, false);

        assertThat(bud.type()).isEqualTo(CellType.BUD);
        assertThat(bud.parent).isSameAs(parent);
        assertThat(bud.tile).isSameAs(tile);
        assertThat(bud.gridX).isEqualTo(5);
        assertThat(bud.gridY).isEqualTo(6);
        assertThat(bud.direction).isEqualTo(2);
        assertThat(bud.ruleString).isEqualTo("F[+X]");
        assertThat(bud.ruleIndex()).isEqualTo(1);
        assertThat(bud.isClone).isFalse();
        assertThat(bud.currentXHost()).isSameAs(bud);
        assertThat(bud.isInSoilContext).isFalse();
        // bracketPairs построены
        assertThat(bud.bracketPairs).isNotNull();
        assertThat(bud.bracketPairs.get(1)).isEqualTo(4); // [ на 1, ] на 4
    }

    @Test
    void createBud_setsOccupantNodeIfTileNotNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        EnvironmentTile tile = tw.world.getTile(5, 6);

        TreeNode bud = TreeNode.createBud(tw.tree, tw.tree.root, tile, 5, 6, 0,
            "F", 0, false, false);

        assertThat(tile.getOccupantNode()).isSameAs(bud);
    }

    @Test
    void createBud_doesNotSetOccupantIfTileNull() {
        TestWorld tw = new TestWorld(new int[]{5, 5});

        TreeNode bud = TreeNode.createBud(tw.tree, tw.tree.root, null, 5, 6, 0,
            "F", 0, true, false);

        assertThat(bud.tile).isNull();
        // ни один тайл не помечен occupantNode == bud
        for (int x = 0; x < 10; x++) {
            for (int y = 0; y < 10; y++) {
                EnvironmentTile t = tw.world.getTile(x, y);
                assertThat(t.getOccupantNode()).isNotSameAs(bud);
            }
        }
    }

    @Test
    void createBud_doesNotAddToAllNodes() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        int sizeBefore = tw.tree.allNodes.size();

        TreeNode.createBud(tw.tree, tw.tree.root, tw.world.getTile(5, 6), 5, 6, 0,
            "F", 0, false, false);

        // ВАЖНО: фабрика НЕ мутирует allNodes — это ответственность вызывающего
        assertThat(tw.tree.allNodes.size()).isEqualTo(sizeBefore);
    }

    @Test
    void createBud_nullRuleString_allowedOnlyForRoot() {
        TestWorld tw = new TestWorld(new int[]{5, 5});

        // null-правило допустимо только для узла без parent (root-подобного):
        // для не-корня конструктор TreeNode бросает TreeInvariantException.
        TreeNode bud = TreeNode.createBud(tw.tree, null, tw.world.getTile(5, 6), 5, 6, 0,
            null, 0, false, false);

        assertThat(bud.ruleString).isNull();
        assertThat(bud.bracketPairs).isNull();          // null-safe: пары не строятся
        assertThat(Tree.buildBracketPairs(null)).isEmpty();  // а сам хелпер null-safe
    }

    // ================= currentXHost = производное значение =================

    @Test
    void currentXHost_physicalNode_isSelf() {
        TestWorld tw = new TestWorld(new int[]{5, 5});

        TreeNode bud = TreeNode.createBud(tw.tree, tw.tree.root, tw.world.getTile(5, 6), 5, 6, 0,
            "F", 0, false, false);

        assertThat(bud.currentXHost()).isSameAs(bud);
    }

    @Test
    void currentXHost_clone_isNearestPhysicalAncestor() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode physical = tw.spawnBud(5, 6, Direction.up(), "F");
        TreeNode clone = TreeNode.createBud(tw.tree, physical, null, 5, 6,
            Direction.up(), "F", 0, true, false);

        assertThat(clone.currentXHost()).isSameAs(physical);
    }
}
