package io.github.colony.organism.tree;

/**
 * Намерение BUD-а, которое GrowthPipeline исполняет за один тик.
 * <p>
 * Evaluate (pure) порождает интенты, Commit (impure) их применяет.
 * Два вида интента — по способу получения физического тайла:
 * <ul>
 *   <li>{@link GrowForward} — символ {@code F} или {@code B} в текущей позиции
 *       правила: BUD растёт вперёд. Нужен слот бюджета.</li>
 *   <li>{@link Advance} — всё остальное ({@code + - [ ] L X} и default):
 *       продвижение по правилу без занятия нового тайла, слот не нужен.</li>
 * </ul>
 * <p>
 * X-побегов здесь нет: они живут в отдельной фазе ({@code DISPATCH}),
 * в которой BUD-ы контекста заморожены, поэтому не конкурируют с F за слоты
 * и не смешиваются с обычным ростом (см. {@link TreeGrowth}).
 */
public interface BudIntent {

    /**
     * F в текущей позиции правила — растит физический узел, нужен слот.
     */
    final class GrowForward implements BudIntent {
        private final TreeNode bud;
        private final boolean isAerial;

        public GrowForward(TreeNode bud, boolean isAerial) {
            this.bud = bud;
            this.isAerial = isAerial;
        }

        public TreeNode bud() { return bud; }

        public boolean isAerial() { return isAerial; }
    }

    /**
     * Любой другой символ (+, -, [, ], L, X, default) — обрабатывается
     * через LSystemInterpreter.stepBud без бюджета.
     */
    final class Advance implements BudIntent {
        private final TreeNode bud;

        public Advance(TreeNode bud) {
            this.bud = bud;
        }

        public TreeNode bud() { return bud; }
    }
}
