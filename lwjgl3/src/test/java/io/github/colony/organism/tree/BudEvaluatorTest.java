package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class BudEvaluatorTest {

    private final BudEvaluator evaluator = new BudEvaluator();

    @Test
    void emptyTree_noIntents() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        List<BudIntent> intents = evaluator.evaluate(tw.tree, true, true);
        assertThat(intents).isEmpty();   // только root, не BUD
    }

    @Test
    void fBud_aerialGrowEnabled_growForwardIntent() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");
        List<BudIntent> intents = evaluator.evaluate(tw.tree, true, true);

        assertThat(intents).hasSize(1);
        BudIntent intent = intents.get(0);
        assertThat(intent).isInstanceOf(BudIntent.GrowForward.class);
        BudIntent.GrowForward gf = (BudIntent.GrowForward) intent;
        assertThat(gf.bud()).isSameAs(bud);
        assertThat(gf.isAerial()).isTrue();
    }

    @Test
    void fBud_aerialDisabled_skipped() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.spawnBud(5, 6, Direction.up(), "F");
        List<BudIntent> intents = evaluator.evaluate(tw.tree, false, true);
        assertThat(intents).isEmpty();
    }

    @Test
    void nonFBud_advanceIntent() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        tw.spawnBud(5, 6, Direction.up(), "+F");
        List<BudIntent> intents = evaluator.evaluate(tw.tree, true, true);

        assertThat(intents).hasSize(1);
        assertThat(intents.get(0)).isInstanceOf(BudIntent.Advance.class);
    }

    @Test
    void evaluator_doesNotMutateTree() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode bud = tw.spawnBud(5, 6, Direction.up(), "F");
        int sizeBefore = tw.tree.allNodes.size();
        CellType typeBefore = bud.type();

        evaluator.evaluate(tw.tree, true, true);

        assertThat(tw.tree.allNodes).hasSize(sizeBefore);
        assertThat(bud.type()).isEqualTo(typeBefore);
    }

    // X-задачи живут в отдельной фазе DISPATCH: evaluate про них не знает,
    // но обязан не трогать pendingXDirections (контракт pure-функции).

    @Test
    void evaluate_doesNotTouchPendingX() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        TreeNode wood = TestNodes.attach(tw.tree, CellType.WOOD, 5, 6);
        wood.pendingXDirections.add(Direction.up());

        evaluator.evaluate(tw.tree, true, true);

        assertThat(wood.pendingXDirections).containsExactly(Direction.up());
    }
}
