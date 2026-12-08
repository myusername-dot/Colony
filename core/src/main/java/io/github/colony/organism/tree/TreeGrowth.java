package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Рост дерева: BUD-ы, DORMANT_BUD, X-механика, замедление от стресса.
 * Отвечает за структуру (размер, форму).
 *
 * ВАЖНО: TreeGrowth НЕ управляет:
 *  - ресурсами (это TreeMetabolism);
 *  - листьями/плодами (это Tree, TreeReproduction);
 *  - затенением (это LightSystem);
 *  - смертью дерева (это Tree.update).
 *
 * Рост — это две чередующиеся фазы на каждый контекст (крона / корни
 * считаются независимо, корни не ждут крону и наоборот):
 *
 *  <b>GROW</b> — обычный рост BUD-ов:
 *    1. WAKE     — tryWakeDormantBuds: DORMANT_BUD с истёкшим cooldown
 *                  и свободным тайлом → BUD. ТОЛЬКО смена типа.
 *    2. EVALUATE — BudEvaluator (pure): для каждого BUD решает,
 *                  GrowForward (F/B, нужен слот) или Advance (всё остальное).
 *    3. COMMIT   — GrowthCommitter: Advance через stepBud (без бюджета),
 *                  затем GrowForward через BudgetAllocator.
 *    Попутно BUD-ы копят pendingXDirections — это заготовка следующего залпа.
 *
 *  <b>DISPATCH</b> — разбор X-залпа. Начинается, когда в контексте не осталось
 *    BUD и есть накопленные направления. BUD-ы контекста в этой фазе
 *    ЗАМОРОЖЕНЫ (evaluate их не видит), поэтому:
 *      - новые pendingX не появляются;
 *      - все BUD-ы залпа стартуют расти одновременно, когда залп разобран.
 *    Задачи разбираются по бюджету (N за тик): цель невалидна → сгорает,
 *    нет ресурсов → остаётся, иначе createBud + trySpend.
 *
 *  Переход: GROW → DISPATCH — как только контекст опустел; DISPATCH → GROW —
 *  когда разобраны все направления. При стрессе (growAerial/growRoots = false)
 *  залп не начинается, а уже начатый — приостанавливается: направления просто
 *  ждут на узлах до следующего тика без стресса.
 *
 * Бюджет слотов и распределение — в BudgetAllocator (pure).
 * Интенты — в BudIntent.
 * Состояние для решений — в TickSnapshot (immutable).
 */
public class TreeGrowth {

    private final Tree tree;
    private final WorldGrid world;
    private final Random rnd;

    private final BudEvaluator evaluator = new BudEvaluator();
    private final GrowthCommitter committer = new GrowthCommitter();
    private final BudgetAllocator allocator;

    /** Фаза DISPATCH для кроны: BUD-ы заморожены, пока залп не разобран. */
    private boolean aerialDispatch = false;

    /** Фаза DISPATCH для корней. */
    private boolean rootDispatch = false;

    public TreeGrowth(Tree tree, WorldGrid world) {
        this.tree = tree;
        this.world = world;
        this.rnd = tree.rng.world;
        this.allocator = new BudgetAllocator(rnd);
    }

    /**
     * Один тик роста: GROW, затем (возможно) DISPATCH.
     *
     * ВАЖНО:
     *  - контекст в фазе DISPATCH не растёт: его BUD-ы заморожены, пока залп
     *    не разобран целиком — так поколение X-веток стартует синхронно;
     *  - tryWakeDormantBuds НЕ вызывает stepBud — проснувшаяся почка
     *    попадает в intents текущего тика как обычный BUD;
     *  - F идёт через BudgetAllocator; накопленные X-направления
     *    разбираются в {@link #dispatchXPhases}.
     *
     * @param growAerial можно ли расти кроне (false при MINERALS или вероятностном замедлении)
     * @param growRoots  можно ли расти корням (false при вероятностном замедлении)
     * @param stress     текущий тип стресса (для будущих эвристик; pipeline его не использует)
     */
    public void growFiltered(boolean growAerial, boolean growRoots, Tree.StressType stress) {
        tryWakeDormantBuds();

        // GROW: контекст в фазе DISPATCH не растёт
        List<BudIntent> intents = evaluator.evaluate(tree,
            growAerial && !aerialDispatch,
            growRoots && !rootDispatch);
        committer.commit(tree, intents, allocator);

        dispatchXPhases(growAerial, growRoots);
    }

    /**
     * Переключение фаз и разбор X-залпа.
     * <p>
     * Залп начинается в том же тике, в котором контекст опустел (это происходит
     * уже после GROW-фазы), и продолжается, пока не разобраны все направления.
     */
    private void dispatchXPhases(boolean growAerial, boolean growRoots) {
        if (!aerialDispatch && growAerial && !hasBuds(true) && hasPendingX(true)) {
            aerialDispatch = true;
        }
        if (!rootDispatch && growRoots && !hasBuds(false) && hasPendingX(false)) {
            rootDispatch = true;
        }
        // Стресс-гейт действует и на УЖЕ начатый залп, а не только на старт:
        // иначе под энергетическим/водным стрессом дерево продолжало бы
        // тратить бюджет на X-побеги. Незавершённые направления просто ждут.
        boolean doAerial = aerialDispatch && growAerial;
        boolean doRoot = rootDispatch && growRoots;
        if (!doAerial && !doRoot) return;

        committer.commitXWave(tree, allocator, doAerial, doRoot);

        if (aerialDispatch && !hasPendingX(true)) aerialDispatch = false;
        if (rootDispatch && !hasPendingX(false)) rootDispatch = false;
    }

    /** Есть ли в контексте активные BUD (true — крона, false — корни). */
    private boolean hasBuds(boolean aerial) {
        for (TreeNode node : tree.allNodes) {
            if (!node.isBud()) continue;
            if (node.isInSoilContext != aerial) return true;
        }
        return false;
    }

    /** Есть ли в контексте неразобранные X-направления на физических узлах. */
    private boolean hasPendingX(boolean aerial) {
        for (TreeNode node : tree.allNodes) {
            if (node.pendingXDirections.isEmpty()) continue;
            if (!node.isWood() && !node.isRoot()) continue;
            if (node.isInSoilContext != aerial) return true;
        }
        return false;
    }

    /**
     * Символ на текущей позиции правила растит физический узел вперёд:
     * только {@code F}. X-направления обрабатывает {@link #dispatchXPhases}.
     */
    static boolean isForwardAt(TreeNode node) {
        if (!node.isGrowing()) return false;
        return node.currentBudSymbol() == 'F';
    }

    /**
     * Разбудить DORMANT_BUD с истёкшим cooldown и свободным целевым тайлом.
     *
     * ВАЖНО: это только WAKE (смена типа DORMANT_BUD → BUD). stepBud НЕ вызывается.
     * Проснувшаяся почка попадёт в BudEvaluator текущего growFiltered
     * как обычный BUD и получит бюджет через GrowthCommitter.
     *
     * (Раньше вызывался stepBud сразу — это был bypass бюджета.)
     *
     * Для каждого DORMANT_BUD:
     *  1. Инвариант 6: если tile != null, то tile.occupantNode == node.
     *  2. Инвариант 7а: wakeCooldown >= 0.
     *  3. Если wakeCooldown > 0 — уменьшить и пропустить.
     *  4. Проверить целевой тайл (gridX + DX[dir], gridY + DY[dir]):
     *       - target == null           → endBud (структурный тупик);
     *       - граница почва/воздух     → endBud (структурный тупик);
     *       - target.occupantNode != null:
     *           - чужое дерево         → снова уснуть (wakeCooldown = 5..9);
     *           - своё дерево          → endBud (своё не освободится);
     *             плюс инвариант: для не-клона endBud ОБЯЗАН сменить
     *             DORMANT_BUD на WOOD/ROOT (assertNotDormantAfterEndBud);
     *       - свободен                 → type = BUD (без stepBud!).
     *
     * Список dormant строится как копия — endBud может менять allNodes.
     */
    void tryWakeDormantBuds() {
        List<TreeNode> dormant = new ArrayList<>();
        for (TreeNode node : tree.allNodes) {
            if (node.isDormantBud()) dormant.add(node);
        }
        if (dormant.isEmpty()) return;

        for (TreeNode node : dormant) {
            DormantBudState ds = node.dormantState();
            TreeInvariants.assertTileOccupancy(node);

            if (!ds.isReady()) {
                ds.decrementCooldown();
                continue;
            }

            int nx = node.gridX + Direction.DX[node.direction];
            int ny = node.gridY + Direction.DY[node.direction];
            EnvironmentTile target = world.getTile(nx, ny);

            if (target == null) { LSystemInterpreter.endBud(node, tree); continue; }

            if (node.isInSoilContext != target.isSoil) {
                LSystemInterpreter.endBud(node, tree);
                continue;
            }
            if (target.isSoil && nx < world.plantZoneMinX()) {
                LSystemInterpreter.endBud(node, tree);
                continue;
            }

            TreeNode occupant = target.getOccupantNode();
            if (occupant != null) {
                if (occupant.owner == tree) {
                    LSystemInterpreter.endBud(node, tree);
                } else {
                    ds.resetCooldown(5 + rnd.nextInt(5));
                }
                continue;
            }

            // Пробуждение: DORMANT_BUD → BUD
            node.setState(ds.toBud());
        }
    }

}
