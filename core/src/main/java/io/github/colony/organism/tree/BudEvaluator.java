package io.github.colony.organism.tree;

import java.util.ArrayList;
import java.util.List;

/**
 * Чистая функция: по состоянию дерева решает, что каждый BUD хочет сделать
 * в этом тике. НИЧЕГО НЕ МУТИРУЕТ — ни узлы, ни пул, ни тайлы,
 * ни pendingXDirections.
 *
 * Проходит по tree.allNodes в порядке добавления, поэтому intents[]
 * упорядочен по порядку узлов в дереве. GrowthCommitter сохраняет этот порядок
 * для Advance-интентов (важно для воспроизводимости RNG).
 *
 * Интенты BUD:
 *  - TreeGrowth.isForwardAt(node) → GrowForward (нужен слот бюджета);
 *  - иначе                        → Advance (без бюджета).
 *
 * Фильтры:
 *  - DORMANT_BUD, WOOD, ROOT — пропускаются (не BUD);
 *  - {@code isInSoilContext && !growRoots} → пропустить;
 *  - {@code !isInSoilContext && !growAerial} → пропустить.
 * <p>
 * X-залп здесь НЕ решается: пока контекст разбирает залп (фаза DISPATCH),
 * его BUD-ы заморожены, и evaluate их просто не получает — в этом и состоит
 * синхронизация поколений (см. {@link TreeGrowth}).
 */
public final class BudEvaluator {

    public List<BudIntent> evaluate(Tree tree, boolean growAerial, boolean growRoots) {
        List<BudIntent> intents = new ArrayList<>();

        for (TreeNode node : tree.allNodes) {
            if (!node.isBud()) continue;

            boolean isSoil = node.isInSoilContext;
            if (isSoil && !growRoots) continue;
            if (!isSoil && !growAerial) continue;

            if (TreeGrowth.isForwardAt(node)) {
                intents.add(new BudIntent.GrowForward(node, !isSoil));
            } else {
                intents.add(new BudIntent.Advance(node));
            }
        }
        return intents;
    }
}
