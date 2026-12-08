package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Единственное место, где применяются изменения роста к дереву.
 * Может мутировать tree.allNodes, tile.occupantNode, pool, pendingXDirections.
 * <p>
 * <b>Stateless:</b> у коммитера нет собственного состояния — он не хранит
 * ничего между вызовами. Всё состояние роста живёт в дереве (BUD-ы,
 * pendingXDirections) и в фазовых флагах {@link TreeGrowth}.
 * <p>
 * У коммитера два входа — по числу фаз роста:
 *
 *  <h2>1. {@link #commit} — обычный рост BUD-ов (фаза GROW)</h2>
 *
 *  Порядок фаз (важно для RNG-воспроизводимости):
 *   A. ADVANCE — все не-F intents в порядке intents (= порядок allNodes
 *                на момент evaluate). Каждый → stepBud(bud). Без бюджета.
 *                L/X/+/−/[/] могут потреблять tree.rng.world
 *                (fruitChance, shuffle внутри placeX-хоста) — порядок важен.
 *   B. BUDGET  — N = allocator.computeGrowSlots(snapshot), снятый ПОСЛЕ Advance
 *                (L-листья и B-рост уже потратили свой пул).
 *                [aerialSlots, rootSlots] = distributeSlots(...) по числу
 *                F-почек в контекстах.
 *   C. COMMIT  — shuffle кандидатов контекста (rng.world) и первые
 *                min(slots, |candidates|) → stepBud.
 *
 *  <h2>2. {@link #commitXWave} — диспетчеризация X-залпа (фаза DISPATCH)</h2>
 *
 *  BUD-ы этого контекста в этой фазе заморожены (их не отдаёт evaluate),
 *  поэтому залп разбирается без смешивания с обычным ростом:
 *   A. COLLECT — все pendingXDirections физических узлов (WOOD/ROOT) контекста.
 *   B. PRUNE   — задачи, которые заведомо не могут дать узел (нет программы
 *                роста у хоста, край мира, занято, вода, граница почва/воздух),
 *                «сгорают»: направление снимается с узла.
 *   C. BUDGET  — N слотов на тик, делятся между контекстами (distributeSlots).
 *   D. DISPATCH— до slots задач: trySpend + createBud + снять направление.
 *
 *  Контракт неудачи X-задачи:
 *   - невалидная цель → сгорает (направление снимается);
 *   - не хватило ресурсов → направление ОСТАЁТСЯ на узле (повтор в следующем
 *     тике, симметрично F-почке, которая ждёт ресурсов);
 *   - не хватило слота → направление остаётся.
 */
public final class GrowthCommitter {

    /** Одна X-задача: направление на конкретном физическом узле. */
    private static final class XTask {
        final TreeNode host;
        final int dir;

        XTask(TreeNode host, int dir) {
            this.host = host;
            this.dir = dir;
        }
    }

    // ================= ФАЗА GROW =================

    /**
     * Применить BUD-интенты к дереву (обычный рост).
     *
     * @param tree      дерево, чьи allNodes/pool будут мутированы
     * @param intents   BUD-интенты из BudEvaluator (GrowForward / Advance)
     * @param allocator источник бюджета и rnd для нечётного распределения
     */
    public void commit(Tree tree, List<BudIntent> intents, BudgetAllocator allocator) {
        List<TreeNode> aerialF = new ArrayList<>();
        List<TreeNode> rootF = new ArrayList<>();

        // A. ADVANCE — может тратить ресурсы (L, B) и менять allNodes
        for (BudIntent intent : intents) {
            if (intent instanceof BudIntent.Advance) {
                LSystemInterpreter.stepBud(((BudIntent.Advance) intent).bud());
            } else if (intent instanceof BudIntent.GrowForward) {
                BudIntent.GrowForward gf = (BudIntent.GrowForward) intent;
                (gf.isAerial() ? aerialF : rootF).add(gf.bud());
            }
        }

        if (aerialF.isEmpty() && rootF.isEmpty()) return;

        // B. BUDGET — из СВЕЖЕГО состояния (после Advance)
        TickSnapshot fresh = TickSnapshot.of(tree);
        int N = allocator.computeGrowSlots(fresh);
        if (N <= 0) return;

        // C. COMMIT
        int[] slots = allocator.distributeSlots(N, aerialF.size(), rootF.size());
        growBuds(tree, aerialF, slots[0]);
        growBuds(tree, rootF, slots[1]);
    }

    /**
     * Выбрать до slots BUD-ов контекста и продвинуть их через stepBud().
     *
     * Контракт: ресурсы списывает growForward через trySpend; если не хватило,
     * BUD остаётся BUD и повторит попытку в следующем тике (слот теряется).
     */
    private void growBuds(Tree tree, List<TreeNode> candidates, int slots) {
        if (slots <= 0 || candidates.isEmpty()) return;

        Collections.shuffle(candidates, tree.rng.world);

        int attempts = Math.min(slots, candidates.size());
        for (int i = 0; i < attempts; i++) {
            TreeNode bud = candidates.get(i);
            TreeInvariants.assertIsForwardAt(bud);
            LSystemInterpreter.stepBud(bud);
        }
    }

    // ================= ФАЗА DISPATCH =================

    /**
     * Разобрать X-залп: создать BUD-ы по накопленным pendingXDirections.
     * Вызывается только для контекстов, находящихся в фазе DISPATCH
     * (см. {@link TreeGrowth}); их BUD-ы в это время заморожены.
     *
     * @param tree      дерево
     * @param allocator бюджет: сколько задач можно разобрать за тик
     * @param doAerial  разбирать ли крону
     * @param doRoot    разбирать ли корни
     */
    public void commitXWave(Tree tree, BudgetAllocator allocator,
                            boolean doAerial, boolean doRoot) {
        List<XTask> aerialTasks = new ArrayList<>();
        List<XTask> rootTasks = new ArrayList<>();
        collect(tree, aerialTasks, rootTasks, doAerial, doRoot);
        if (aerialTasks.isEmpty() && rootTasks.isEmpty()) return;

        // PRUNE — задачи, которым некуда/незачем расти, сгорают сразу
        prune(tree, aerialTasks);
        prune(tree, rootTasks);
        if (aerialTasks.isEmpty() && rootTasks.isEmpty()) return;

        TickSnapshot fresh = TickSnapshot.of(tree);
        int N = allocator.computeGrowSlots(fresh);
        if (N <= 0) return;

        int[] slots = allocator.distributeSlots(N, aerialTasks.size(), rootTasks.size());
        dispatch(tree, aerialTasks, slots[0]);
        dispatch(tree, rootTasks, slots[1]);
    }

    /** Собрать задачи залпа по pendingXDirections физических узлов. */
    private void collect(Tree tree, List<XTask> aerial, List<XTask> root,
                         boolean doAerial, boolean doRoot) {
        for (TreeNode node : tree.allNodes) {
            if (node.pendingXDirections.isEmpty()) continue;
            if (!node.isWood() && !node.isRoot()) continue;

            boolean isSoil = node.isInSoilContext;
            if (isSoil ? !doRoot : !doAerial) continue;

            List<XTask> target = isSoil ? root : aerial;
            for (int dir : node.pendingXDirections) {
                target.add(new XTask(node, dir));
            }
        }
    }

    /** Сжечь задачи, которые заведомо не могут дать узел. */
    private void prune(Tree tree, List<XTask> tasks) {
        Iterator<XTask> it = tasks.iterator();
        while (it.hasNext()) {
            XTask task = it.next();
            if (isValidXGrow(tree, task.host, task.dir)) continue;

            task.host.pendingXDirections.remove(Integer.valueOf(task.dir));
            it.remove();
        }
    }

    /** Выполнить до slots задач контекста. */
    private void dispatch(Tree tree, List<XTask> tasks, int slots) {
        if (slots <= 0 || tasks.isEmpty()) return;

        Collections.shuffle(tasks, tree.rng.world);

        int attempts = Math.min(slots, tasks.size());
        for (int i = 0; i < attempts; i++) {
            XTask task = tasks.get(i);
            if (!isValidXGrow(tree, task.host, task.dir)) {
                // Цель заняли соседней задачей в этом же тике
                task.host.pendingXDirections.remove(Integer.valueOf(task.dir));
                continue;
            }

            if (!tree.pool.trySpend(
                    tree.genome.epigenetics.growCostEnergy,
                    tree.genome.epigenetics.growCostWater,
                    tree.genome.epigenetics.growCostMinerals)) {
                // Нет ресурсов — направление остаётся, повторим в следующем тике
                continue;
            }

            // Замкнутый баланс: минералы — в ткани, вода — в дождевой бак
            tree.bodyMinerals += tree.genome.epigenetics.growCostMinerals;
            tree.getWorld().waterCycle().evaporate(tree.genome.epigenetics.growCostWater / tree.genome.epigenetics.waterUnitScale);

            int nx = task.host.gridX + Direction.DX[task.dir];
            int ny = task.host.gridY + Direction.DY[task.dir];
            EnvironmentTile target = tree.getWorld().getTile(nx, ny);

            TreeNode bud = TreeNode.createBud(tree, task.host, target, nx, ny, task.dir,
                task.host.ruleString, 0, false, target.isSoil);
            tree.addNode(bud);

            task.host.pendingXDirections.remove(Integer.valueOf(task.dir));
        }
    }

    // ================= ВАЛИДНОСТЬ ЗАДАЧИ =================

    /**
     * Может ли задача дать узел: у хоста есть непустое правило роста,
     * а целевой тайл существует, свободен, без воды и в том же контексте
     * (почва/воздух), что и хост.
     */
    private boolean isValidXGrow(Tree tree, TreeNode host, int dir) {
        return hasGrowthProgram(host) && isTargetValid(tree, host, dir);
    }

    /**
     * У корня дерева правило пустое: X-побег от него дал бы BUD без символов,
     * который через тик станет WOOD. Платить growCost за такой тайл незачем —
     * задача сгорает.
     */
    private boolean hasGrowthProgram(TreeNode host) {
        return host.ruleString != null && !host.ruleString.isEmpty();
    }

    /**
     * Цель задачи: тайл существует, свободен, без воды и в том же
     * контексте (почва/воздух), что и хост.
     */
    private boolean isTargetValid(Tree tree, TreeNode host, int dir) {
        int nx = host.gridX + Direction.DX[dir];
        int ny = host.gridY + Direction.DY[dir];
        EnvironmentTile target = tree.getWorld().getTile(nx, ny);
        return target != null
            && target.getOccupantNode() == null
            && !target.hasWater
            && host.isInSoilContext == target.isSoil
            && (!target.isSoil || nx >= tree.getWorld().plantZoneMinX());
    }
}
