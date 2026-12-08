package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.*;

class TreeInvariantsFullCheckTest {

    @Test
    void verify_healthyTree_ok() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 6});
        tw.spawnBud(5, 6, Direction.up(), "F");
        assertThatCode(() -> TreeInvariants.verify(tw.tree)).doesNotThrowAnyException();
    }

    @Test
    void verify_leafOccupantMismatch_reportsViolation() {
        TestWorld tw = new TestWorld(new int[]{50, 50});
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FF");

        LSystemInterpreter.growForward(bud, tw.genome, tw.tree);
        assertThat(bud.type()).isEqualTo(CellType.WOOD);

        bud.getOrCreateSlot(2);
        Leaf leaf = tw.tree.leavesLogic.createLeaf(bud, 2);

        EnvironmentTile leafTile = tw.world.getTile(leaf.gridX, leaf.gridY);
        assertNotNull(leafTile.getOccupantLeaf());
        assertSame(leafTile.getOccupantLeaf(), leaf);

        tw.world.authority().releaseLeaf(leaf.gridX, leaf.gridY, leaf);

        assertThatThrownBy(tw::verify).isInstanceOf(TreeInvariantException.class);
    }

    @Test
    void verify_parentNotInAllNodes_reportsViolation() {
        TestWorld tw = new TestWorld(new int[]{5, 5, 5, 6});
        TreeNode orphan = tw.spawnBud(5, 6, Direction.up(), "F");
        tw.tree.allNodes.remove(orphan);   // удалили из allNodes, оставили в parent.children
        // Теперь: orphan.parent = tree.root, но orphan сам в allNodes отсутствует
        // verify должен поймать через check() — ноды в parent.children но не в allNodes

        assertThatThrownBy(() -> TreeInvariants.verify(tw.tree))
            .isInstanceOf(TreeInvariantException.class);
    }
}
