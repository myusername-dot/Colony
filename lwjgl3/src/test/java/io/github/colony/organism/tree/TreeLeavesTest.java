package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class TreeLeavesTest {

    // (5,5) — корень в почве, (5,6) — воздух над ним, (5,7) — выше, ...
    private TestWorld air() {
        return new TestWorld(new int[]{5, 5, 5, 4, 5, 3});
    }

    @Test
    void recoverSlots_mature_createsFruitInsteadOfLeaf() {
        TestWorld tw = air();
        tw.tree.isMature = true;
        tw.genome.epigenetics.fruitChance = 1f;
        tw.genome.epigenetics.normalRegrowChance = 1f;  // всегда срабатывает

        // Создать узел со слотом
        TreeNode node = tw.spawnBud(5, 6, Direction.up(), "L");
        LSystemInterpreter.stepBud(node);
        node.setState(WoodState.INSTANCE);  // стал WOOD

        tw.tree.leavesLogic.recoverSlots(false);

        assertThat(tw.tree.fruits).isNotEmpty();
    }
}
