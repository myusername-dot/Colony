// src/test/java/io/github/colony/organism/GrowForwardTest.java
package io.github.colony.organism.tree;

import io.github.colony.organism.genome.Genome;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrowForwardTest {

    private TestWorld air() {
        return new TestWorld(new int[]{5, 5});
    }

    @Test
    void growForward_nonClone_createsNewBudAndBecomesWood() {
        TestWorld tw = air();
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "FF");

        boolean result = LSystemInterpreter.growForward(bud, tw.genome, tw.tree);

        assertThat(result).isTrue();
        assertThat(bud.type()).isEqualTo(CellType.WOOD);
        TreeNode newBud = tw.nodeAt(5, 7);
        assertThat(newBud).isNotNull();
        assertThat(newBud.ruleIndex()).isEqualTo(1);
    }

    @Test
    void growForward_clone_createsPhysicalChild() {
        TestWorld tw = air();
        TreeNode clone = TreeNode.createBud(tw.tree, tw.tree.root, null, 5, 6,
            Direction.up(), "F", 0, true, false);
        tw.tree.allNodes.add(clone);

        LSystemInterpreter.growForward(clone, tw.genome, tw.tree);

        // Клон удалён, создан физический WOOD на (5,7)
        assertThat(tw.tree.allNodes).doesNotContain(clone);
        TreeNode physical = tw.nodeAt(5, 7);
        assertThat(physical).isNotNull();
        assertThat(physical.type()).isEqualTo(CellType.WOOD);
    }

    @Test
    void growForward_foreignOccupant_goesDormant() {
        TestWorld tw = air();
        // «Чужое» дерево на (5,7)
        TestWorld other = new TestWorld(new int[]{5, 5, 5, 7});
        assertTrue(tw.world.authority().tryPlaceNode(5, 7, other.tree.root));

        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");

        LSystemInterpreter.growForward(bud, tw.genome, tw.tree);

        assertThat(bud.type()).isEqualTo(CellType.DORMANT_BUD);
        assertThat(bud.getWakeCooldown()).isBetween(5, 9);
    }

    @Test
    void growForward_ownOccupant_endsBud() {
        TestWorld tw = air();
        // Свой узел на (5,7)
        TreeNode own = new TreeNode(tw.tree, tw.world.getTile(5, 7), tw.tree.root,
            WoodState.INSTANCE, 5, 7, Direction.up(), false, false, "F");
        assertTrue(tw.world.authority().tryPlaceNode(5, 7, own));
        tw.tree.allNodes.add(own);

        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");

        LSystemInterpreter.growForward(bud, tw.genome, tw.tree);

        assertThat(bud.type()).isEqualTo(CellType.WOOD);
    }

    @Test
    void growForward_insufficientResources_returnsFalse() {
        TestWorld tw = new TestWorld(new int[]{5, 5}, Genome.defaultGenome(),
            new ResourcePool(0, 0, 0)); // пул пуст
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");

        boolean result = LSystemInterpreter.growForward(bud, tw.genome, tw.tree);

        assertThat(result).isFalse();
        assertThat(bud.type()).isEqualTo(CellType.BUD); // не изменился
    }

    @Test
    void growForward_clone_meetsForeignTile_becomesDormantWithCooldown() {
        TestWorld tw = air();
        TestWorld other = new TestWorld(new int[]{5, 5, 5, 7});
        assertTrue(tw.world.authority().tryPlaceNode(5, 7, other.tree.root));   // чужой на целевом

        // Клон: tile = null, isClone = true, на (5,6), direction = up
        TreeNode clone = TreeNode.createBud(tw.tree, tw.tree.root, null, 5, 6, Direction.up(),
            "F", 0, true, false);
        tw.tree.allNodes.add(clone);

        LSystemInterpreter.stepBud(clone);

        // Клон легально засыпает и ждёт освобождения тайла
        assertThat(clone.type()).isEqualTo(CellType.DORMANT_BUD);
        assertThat(clone.getWakeCooldown()).isBetween(5, 9);
        assertThat(clone.isClone).isTrue();
        tw.verify();   // инвариант НЕ нарушен
    }

    @Test
    void growForward_clone_meetsFreeTile_growsNormally() {
        TestWorld tw = air();
        // (5,7) свободен — клон растит узел
        TreeNode clone = TreeNode.createBud(tw.tree, tw.tree.root, null, 5, 6, Direction.up(),
            "F", 0, true, false);
        tw.tree.allNodes.add(clone);

        LSystemInterpreter.stepBud(clone);

        // Клон вырастил WOOD на (5,7) и создал нового клона-продолжение
        assertThat(tw.nodeAt(5, 7)).isNotNull();
        assertThat(tw.nodeAt(5, 7).type()).isEqualTo(CellType.WOOD);
        tw.verify();
    }
}
