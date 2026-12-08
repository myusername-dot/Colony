package io.github.colony.organism.tree;

import java.util.Random;

/**
 * Чистая функция: по TickSnapshot решает, сколько F-слотов доступно на тик
 * и как их распределить между кроной и корнями.
 *
 * Не мутирует дерево. Использует Random только для «честного» выбора
 * при нечётном N в distributeSlots — это единственный источник
 * недетерминизма в pipeline.
 */
public final class BudgetAllocator {

    /**
     * Сколько узлов «в запасе» держать, прежде чем расти. Без этого дерево
     * тратило энергию и минералы под ноль, не могло оплатить upkeep и умирало.
     */
    public static final float ENERGY_AND_MINERALS_RESERVE_SLOTS = 1f;

    private final Random rnd;

    public BudgetAllocator(Random rnd) {
        this.rnd = rnd;
    }

    /**
     * Общее число F-слотов N на тик (потолок, не факт).
     *
     * Формула:
     *   maxF      = max(3, totalNodesExcludingBuds / nodesPerMaxF);
     *   poolSlots = floor(pool.water * growthSafetyFactor / growCostWater);
     *   если {@code poolSlots == 0 && pool.water >= growCostWater} — poolSlots = 1;
     *   N = clamp(min(maxF, poolSlots), 0, +inf).
     *
     * Гарантии (по состоянию snapshot — снимается ПОСЛЕ Advance-фазы):
     *   - {@code N * growCostWater <= snap.water * growthSafetyFactor}
     *     (кроме «гарантии одного слота»);
     *   - при N == 0 дерево не тратит воду на F в этом тике.
     *
     * ВАЖНО: snapshot снимается после Advance-фазы (L-листья и B-рост
     * уже потратили свой пул), поэтому гарантия отражает РЕАЛЬНЫЙ остаток,
     * а не до-Advance состояние.
     *
     * F-рост и X-залп используют один и тот же N: X-побеги не обходят
     * бюджет и не получают отдельный счётчик.
     *
     * НЕ учитывает:
     *   - число BUD (это делает distributeSlots);
     *
     * @param snap снимок с totalNodesExcludingBuds, water, growCostWater,
     *             growthSafetyFactor, nodesPerMaxF
     * @return N >= 0
     */
    public int computeGrowSlots(TickSnapshot snap) {
        float safety = snap.getGrowthSafetyFactor();

        float costWater = Math.max(snap.getGrowCostWater(), 1e-6f);
        int maxF = Math.max(3, snap.getTotalNodesExcludingBuds() / Math.max(1, snap.getNodesPerMaxF()));
        int poolSlots = (int) Math.floor(snap.getWater() * safety / costWater);
        if (poolSlots == 0 && snap.getWater() >= costWater) poolSlots = 1;
        int N = Math.max(0, Math.min(maxF, poolSlots));

        if (N == 0) return 0;

        // Энергия — валюта выживания: один слот всегда держим в запасе.
        // Воду и минералы можно добрать корнями, поэтому им резерв не нужен.
        N = Math.min(N, affordableSlots(snap.getEnergy(),
            snap.getGrowCostEnergy(), safety, 1));
        N = Math.min(N, affordableSlots(snap.getMinerals(),
            snap.getGrowCostMinerals(), safety, 0));

        return N;
    }

    /**
     * Сколько слотов оплачивается запасом ресурса с учётом запаса прочности.
     * <p>
     * Важно: если ресурса хватает ровно на один слот, слот выдаётся, даже
     * если «запас прочности» запрещает. Иначе сеянец с маленьким стартовым
     * пулом (например, 17 энергии при цене 5) не может сделать ни одного
     * шага, стоит до maxAge и умирает без потомства. Один слот — это не
     * читерство: он всё равно оплачивается из пула.
     */
    private int affordableSlots(float available, float costPerSlot, float safety,
                                int reserveSlots) {
        if (costPerSlot <= 0f) return Integer.MAX_VALUE;
        if (available <= 0f) return 0;
        int slots = (int) Math.floor(available * safety
            / (costPerSlot * ENERGY_AND_MINERALS_RESERVE_SLOTS));
        // Даже «запас прочности» не должен запрещать первый шаг: если хватает
        // на рост + reserveSlots слотов запаса, один слот выдаём.
        if (slots == 0
            && available >= costPerSlot * (1 + reserveSlots)) {
            slots = 1;
        }
        return slots;
    }

    /**
     * Разделить N слотов между кроной и корнями по числу F-BUD.
     *
     * Обозначим X = aerialFBud, Y = rootFBud, B = min(X,Y), D = |X-Y|.
     *
     * Случай N >= 2B:
     *   - каждому контексту — по B слотов;
     *   - остаток R = N - 2B отдаётся большему контексту, но не больше D;
     *   - если X == Y (D == 0), остаток «теряется» (некуда впихивать).
     *
     * Случай {@code N < 2B}:
     *   - Bs = N / 2 каждому;
     *   - при нечётном N один слот уходит случайному контексту.
     *
     * Дополнительно: результат обрезается по aerialFBud / rootFBud.
     *
     * НЕ зависит от ресурсов — только от числа BUD и rnd.
     *
     * @return [aerialSlots, rootSlots]
     */
    public int[] distributeSlots(int N, int aerialFBud, int rootFBud) {
        if (N <= 0) return new int[]{0, 0};

        int B = Math.min(aerialFBud, rootFBud);
        int D = Math.abs(aerialFBud - rootFBud);
        int aerialSlots, rootSlots;

        if (N >= 2 * B) {
            aerialSlots = B;
            rootSlots = B;
            int remaining = N - 2 * B;
            if (aerialFBud > rootFBud) {
                aerialSlots += Math.min(remaining, D);
            } else if (rootFBud > aerialFBud) {
                rootSlots += Math.min(remaining, D);
            }
        } else {
            int Bs = N / 2;
            aerialSlots = Bs;
            rootSlots = Bs;
            if (N > Bs * 2) {
                if (rnd.nextBoolean()) aerialSlots++;
                else rootSlots++;
            }
        }

        aerialSlots = Math.min(aerialSlots, aerialFBud);
        rootSlots = Math.min(rootSlots, rootFBud);
        return new int[]{aerialSlots, rootSlots};
    }
}
