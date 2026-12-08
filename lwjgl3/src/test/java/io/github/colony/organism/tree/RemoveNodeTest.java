// src/test/java/io/github/colony/organism/RemoveNodeTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RemoveNodeTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5});
    }

    @Test
    void removeNode_clearsTile() {
        TestWorld tw = air();
        TreeNode node = tw.spawnBud(5, 6, Direction.up(), "F");

        tw.tree.removeNode(node);

        assertThat(node.tile).isNull();
        assertThat(tw.world.getTile(5, 6).getOccupantNode()).isNull();
        assertThat(tw.tree.allNodes).doesNotContain(node);
    }

    @Test
    void removeNode_reparentsVirtualChildren() {
        TestWorld tw = air();
        TreeNode parent = tw.tree.root;
        TreeNode clone = new TreeNode(tw.tree, null, parent, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(clone);

        TreeNode virtualChild = new TreeNode(tw.tree, null, clone, new BudState(0),
            5, 6, Direction.up(), true, false, "F");
        tw.tree.allNodes.add(virtualChild);

        tw.tree.removeNode(clone);

        assertThat(tw.tree.allNodes).doesNotContain(clone);
        assertThat(virtualChild.parent).isEqualTo(parent);
        assertThat(parent.children).contains(virtualChild);
    }

    @Test
    void removeNode_noOrphans() {
        TestWorld tw = air();
        TreeNode node = tw.spawnBud(5, 6, Direction.up(), "F");

        tw.tree.removeNode(node);

        // Проверка: нет узлов с parent не в allNodes
        for (TreeNode n : tw.tree.allNodes) {
            if (n.parent != null) {
                assertThat(tw.tree.allNodes).contains(n.parent);
            }
        }
    }
}
