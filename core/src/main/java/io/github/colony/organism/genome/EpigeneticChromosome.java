package io.github.colony.organism.genome;

import io.github.colony.annotation.Tracked;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Эпигенетическая хромосома: все числовые параметры генома.
 *
 * Секции:
 *  - MUTATING — параметры, которые мутируют (см. mutate());
 *  - FIXED — параметры, которые не мутируют (final);
 *  - DERIVED — вычисляются из других полей.
 *
 * Механизм мутаций:
 *  - ORGANISM_MUTATION_CHANCE — шанс, что организм мутирует (иначе — копия);
 *  - FIELDS_PER_MUTATION — сколько полей мутирует внутри мутанта;
 *  - каждое поле мутирует на ±delta (фиксированная для поля), clamp в [min, max].
 */
public class EpigeneticChromosome {

    // @formatter:off

    // ================= MUTATING =================

    // Листья
    @Tracked public   int leafMaxAge = 70;                  // сколько тиков живёт лист
    @Tracked public float minLeafLight = 0.2f;               // точка светового насыщения листа (ниже — падает эффективность)
    // FIXME большой коэффициент photosynthesisRate востребован только из-за неравномерности
    //  трат при потреблении корней воды и минералов, когда копится огромный пулл
    @Tracked public float leafPhotosynthesisRate = 3f;       // базовая эффективность фотосинтеза

    // Корни
    @Tracked public float rootWaterUptakeRate = 0.30f;
    @Tracked public float rootMineralUptakeRate = 1f;

    // Запас ресурсов — стратегия, а не константа: сколько «буфера» держать
    // в пуле и насколько сжимать его при энергетическом стрессе.
    // Плата за большой запас — энергия на всасывание и транспорт, поэтому
    // эволюция сама найдёт оптимум под конкретную почву.
    @Tracked public float storageMultiplier = 4f;      // целевой запас = порог стресса × узлы × этот множитель
    @Tracked public float stressUptakeCut = 0.75f;     // доля целевого запаса, снимаемая при полном энергострессе

    // Рост: какую долю пула можно тратить на рост за тик (риск/агрессивность)
    @Tracked public float growthSafetyFactor = 0.2f;

    // Стресс
    @Tracked public float stressGrowthSlowdown = 0.5f;       // 0..1, доля пропущенных тиков роста
    @Tracked public float stressEnergyPerNode = 0.3f;        // миним. количество запасенной энергии на узел без стресса
    @Tracked public float stressWaterPerNode = 0.5f;         // миним. количество запасенной воды на узел без стресса
    // Минеральный стресс: минимальный запас минералов на узел. Ниже него
    // дерево считает себя голодающим (и перекладывает рост в корни).
    @Tracked public float stressMineralPerNode = 0.5f;
    @Tracked public float waterStressWiltFactor = 0.7f;      // насколько сворачиваются листья (0..1)
    @Tracked public float normalRegrowChance = 0.1f;         // шанс восстановления каждого листа/фрукта за тик в норме
    @Tracked public float stressRegrowChance = 0.5f;         // шанс восстановления каждого листа/фрукта за тик при стрессе
    @Tracked public float rootGrowthSlowdown = 0.2f;         // замедление роста корней относительно кроны

    // Размножение
    @Tracked public float fruitChance = 0.2f;                // шанс плода вместо листа
    @Tracked public   int fruitMaturityAge = 25;             // тиков до созревания. всегда больше 0!
    @Tracked public float seedCostEnergy = 80f;              // стоимость создания плода
    @Tracked public float seedCostWater = 40f;
    @Tracked public float seedCostMinerals = 40f;
    //@Tracked public float minSeedLight = 0.5f;               // минимальный свет над семенем
    @Tracked public   int seedMinWaitingTicks = 30;          // минимум тиков до прорастания

    // Возраст
    @Tracked public   int maxOrganismAge = 300;              // Время жизни организма
    @Tracked public float maturityFraction = 0.3f;           // Зрелость = доля от maxOrganismAge
    @Tracked public   int maturityMinNodes = 30;             // Минимальное число узлов для зрелости (альтернатива возрасту)
    @Tracked public float postMaturityGrowthSlowdown = 0.2f; // Замедление роста после начала плодоношения (0..0.9)

    // ================= FIXED =================

    // Листья
    public final float leafMineralContent = 5f;     // сколько минералов «внутри» листа
    public final float leafMineralReturnRatio = 0.85f; // 85% в пул, 15% в тайл
    public final   int maxLeavesPerNode = 2;        // максимум листьев на узле
    public final float leafUpkeepEnergy = 0.05f;    // дыхание листа (энергия)
    public final float leafUpkeepWater = 0.025f;    // транспирация (вода)
    public final float leafUpkeepMineral = 0.02f;   // минералы на активный фотосинтез
    public final float leafShadingStrength = 0.1f;  // насколько лист затеняет тайлы ниже
    public final   int regrowDelay = 5;             // тиков до восстановления листа или фрукта
    public final float wiltTransitionTicks = 10f;   // за сколько тиков листья сворачиваются/расправляются

    // Корни
    public final float rootUpkeepEnergy = 0.025f;    // энергия на осмос/транспорт
    public final float rootUpkeepMinerals = 0.0f;
    public final float neighborUptakePenalty = 0.1f;// эффективность всасывания из соседних тайлов
    /**
     * Курс «вода растения ↔ вода среды»: сколько единиц внутренней воды
     * даёт одна единица почвенной. Ввод — умножение, отдача — деление,
     * поэтому баланс мира остаётся точным, а экономику растения можно
     * настраивать независимо от гидрологии почвы. 1.0 = единые единицы.
     */
    public final float waterUnitScale = 5f;

    @Deprecated
    public final float soilWaterToPool = 5f;
    public final float rootWaterAbsorptionEnergyPerRate = 1f; // корни — стоимость всасывания cost = waterGained * (k * rootWaterUptakeRate)
    public final float rootMineralAbsorptionEnergyPerRate = 0.3f; // аналогично для минералов

    // Дерево
    public final float woodUpkeepEnergy = 0.005f;    // Базовые траты узлов за тик
    public final float woodUpkeepWater = 0.01f;
    public final float woodShadingStrength = 0.1f;  // затенение от WOOD
    public final float budShadingStrength = 0.04f;  // затенение от BUD (слабее)

    // Рост
    public final float growCostEnergy = 5f;
    public final float growCostWater = 2.5f;
    public final float growCostMinerals = 4f;
    public final   int nodesPerMaxF = 20;           // 1 слот F на N узлов контекста

    // Размножение
    public final   int maxFruitingNodes = 5;        // максимум плодов на дереве

    // Мерцание
    public final float shadowFlickerAmplitude = 0.8f;
    public final   int shadowFlickerPeriod = 3;

    // @formatter:on

    // ================= DERIVED =================

    public int leafMaturityAge() {
        return 3 + leafMaxAge / 30;
    }

    /**
     * Конец пика эффективности листа. Immutable после завершения мутации, что-то сделать TODO
     */
    public int leafPeakEndAge() {
        return (int) (leafMaxAge * mapRange(leafMaxAge, 200, 50, 0.6f, 0.9f));
    }

    private float mapRange(float x, float in_min, float in_max, float out_min, float out_max) {
        return out_min + (x - in_min) * (out_max - out_min) / (in_max - in_min);
    }

    public boolean isMature(int age, int nodes) {
        boolean ageMature = age >= maxOrganismAge * maturityFraction;
        boolean nodesMature = nodes >= maturityMinNodes;
        return ageMature || nodesMature;
    }

    // ================= COPY =================

    public EpigeneticChromosome copy() {
        EpigeneticChromosome c = new EpigeneticChromosome();
        // MUTATING
        c.leafMaxAge = this.leafMaxAge;
        c.minLeafLight = this.minLeafLight;
        c.leafPhotosynthesisRate = this.leafPhotosynthesisRate;
        c.rootWaterUptakeRate = this.rootWaterUptakeRate;
        c.rootMineralUptakeRate = this.rootMineralUptakeRate;
        c.storageMultiplier = this.storageMultiplier;
        c.stressUptakeCut = this.stressUptakeCut;
        c.growthSafetyFactor = this.growthSafetyFactor;
        c.stressGrowthSlowdown = this.stressGrowthSlowdown;
        c.stressEnergyPerNode = this.stressEnergyPerNode;
        c.stressWaterPerNode = this.stressWaterPerNode;
        c.stressMineralPerNode = this.stressMineralPerNode;
        c.waterStressWiltFactor = this.waterStressWiltFactor;
        c.normalRegrowChance = this.normalRegrowChance;
        c.stressRegrowChance = this.stressRegrowChance;
        c.rootGrowthSlowdown = this.rootGrowthSlowdown;
        c.fruitChance = this.fruitChance;
        c.fruitMaturityAge = this.fruitMaturityAge;
        c.seedCostEnergy = this.seedCostEnergy;
        c.seedCostWater = this.seedCostWater;
        c.seedCostMinerals = this.seedCostMinerals;
        //c.minSeedLight = this.minSeedLight;
        c.seedMinWaitingTicks = this.seedMinWaitingTicks;
        c.maxOrganismAge = this.maxOrganismAge;
        c.maturityFraction = this.maturityFraction;
        c.maturityMinNodes = this.maturityMinNodes;
        c.postMaturityGrowthSlowdown = this.postMaturityGrowthSlowdown;
        return c;
    }

    // ================= MUTATION =================

    /**
     * Применить мутации к target (на месте).
     *
     * @param target копия, в которую записываются мутации
     * @param rnd    источник случайности
     * @return true, если хотя бы одно поле изменилось
     */
    public boolean mutate(EpigeneticChromosome target, Random rnd) {
        // 1. Шанс, что организм вообще мутирует
        if (rnd.nextFloat() >= MutationConfig.ORGANISM_MUTATION_CHANCE) {
            return false;  // target уже копия — ничего не делаем
        }

        // 2. Собрать все мутаторы
        List<Consumer<EpigeneticChromosome>> mutators = buildMutators(rnd);

        // 3. Выбрать FIELDS_PER_MUTATION случайных
        Collections.shuffle(mutators, rnd);
        int n = Math.min(MutationConfig.FIELDS_PER_MUTATION, mutators.size());

        // 4. Применить (target уже копия — мутируем на месте)
        for (int i = 0; i < n; i++) {
            mutators.get(i).accept(target);
        }

        // 5. Валидация пар
        validatePairs(target);
        return true;
    }

    /** Список мутаторов — по одному на каждое MUTATING-поле. */
    private List<Consumer<EpigeneticChromosome>> buildMutators(Random rnd) {
        List<Consumer<EpigeneticChromosome>> list = new ArrayList<>();

        // Листья
        list.add(m -> m.leafMaxAge = GeneRanges.LEAF_MAX_AGE.mutateInt(m.leafMaxAge, 5f, rnd));
        list.add(m -> m.minLeafLight = GeneRanges.MIN_LEAF_LIGHT.mutateFloat(m.minLeafLight, 0.1f, rnd));
        list.add(m -> m.leafPhotosynthesisRate = GeneRanges.LEAF_PHOTOSYNTHESIS_RATE.mutateFloat(m.leafPhotosynthesisRate, 0.2f, rnd));
        // Корни
        list.add(m -> m.rootWaterUptakeRate = GeneRanges.ROOT_WATER_UPTAKE_RATE.mutateFloat(m.rootWaterUptakeRate, 0.05f, rnd));
        list.add(m -> m.rootMineralUptakeRate = GeneRanges.ROOT_MINERAL_UPTAKE_RATE.mutateFloat(m.rootMineralUptakeRate, 0.05f, rnd));
        // Запас и стратегия роста
        list.add(m -> m.storageMultiplier = GeneRanges.STORAGE_MULTIPLIER.mutateFloat(m.storageMultiplier, 0.5f, rnd));
        list.add(m -> m.stressUptakeCut = GeneRanges.STRESS_UPTAKE_CUT.mutateFloat(m.stressUptakeCut, 0.1f, rnd));
        list.add(m -> m.growthSafetyFactor = GeneRanges.GROWTH_SAFETY_FACTOR.mutateFloat(m.growthSafetyFactor, 0.05f, rnd));
        // Стресс
        list.add(m -> m.stressGrowthSlowdown = GeneRanges.STRESS_GROWTH_SLOWDOWN.mutateFloat(m.stressGrowthSlowdown, 0.1f, rnd));
        list.add(m -> m.stressEnergyPerNode = GeneRanges.STRESS_ENERGY_PER_NODE.mutateFloat(m.stressEnergyPerNode, 0.1f, rnd));
        list.add(m -> m.stressWaterPerNode = GeneRanges.STRESS_WATER_PER_NODE.mutateFloat(m.stressWaterPerNode, 0.1f, rnd));
        list.add(m -> m.stressMineralPerNode = GeneRanges.STRESS_MINERAL_PER_NODE.mutateFloat(m.stressMineralPerNode, 0.05f, rnd));
        list.add(m -> m.waterStressWiltFactor = GeneRanges.STRESS_WATER_WILT_FACTOR.mutateFloat(m.waterStressWiltFactor, 0.1f, rnd));
        list.add(m -> m.normalRegrowChance = GeneRanges.NORMAL_REGROW_CHANCE.mutateFloat(m.normalRegrowChance, 0.05f, rnd));
        list.add(m -> m.stressRegrowChance = GeneRanges.STRESS_REGROW_CHANCE.mutateFloat(m.stressRegrowChance, 0.1f, rnd));
        list.add(m -> m.rootGrowthSlowdown = GeneRanges.ROOT_GROWTH_SLOWDOWN.mutateFloat(m.rootGrowthSlowdown, 0.1f, rnd));
        // Размножение
        list.add(m -> m.fruitChance = GeneRanges.FRUIT_CHANCE.mutateFloat(m.fruitChance, 0.05f, rnd));
        list.add(m -> m.fruitMaturityAge = GeneRanges.FRUIT_MATURITY_AGE.mutateInt(m.fruitMaturityAge, 3f, rnd));
        list.add(m -> m.seedCostEnergy = GeneRanges.SEED_COST_ENERGY.mutateFloat(m.seedCostEnergy, 5f, rnd));
        list.add(m -> m.seedCostWater = GeneRanges.SEED_COST_WATER.mutateFloat(m.seedCostWater, 5f, rnd));
        list.add(m -> m.seedCostMinerals = GeneRanges.SEED_COST_MINERALS.mutateFloat(m.seedCostMinerals, 5f, rnd));
        //list.add(m -> m.minSeedLight = GeneRanges.MIN_SEED_LIGHT.mutateFloat(m.minSeedLight, 0.1f, rnd));
        list.add(m -> m.seedMinWaitingTicks = GeneRanges.SEED_MIN_WAITING_TICKS.mutateInt(m.seedMinWaitingTicks, 3f, rnd));
        // Возраст
        list.add(m -> m.maxOrganismAge = GeneRanges.MAX_ORGANISM_AGE.mutateInt(m.maxOrganismAge, 5f, rnd));
        list.add(m -> m.maturityFraction = GeneRanges.MATURITY_FRACTION.mutateFloat(m.maturityFraction, 0.05f, rnd));
        list.add(m -> m.maturityMinNodes = GeneRanges.MATURITY_MIN_NODES.mutateInt(m.maturityMinNodes, 5f, rnd));
        list.add(m -> m.postMaturityGrowthSlowdown = GeneRanges.POST_MATURITY_GROWTH_SLOWDOWN.mutateFloat(m.postMaturityGrowthSlowdown, 0.1f, rnd));

        return list;
    }

    /** Валидация парных параметров после мутации. */
    private void validatePairs(EpigeneticChromosome m) {
        // Стресс не должен быть хуже нормы
        if (m.stressRegrowChance < m.normalRegrowChance) {
            m.stressRegrowChance = m.normalRegrowChance;
        }
        // fruitMaturityAge связан с seedCostEnergy (дешёвое семя — быстро зреет).
        // Связь двусторонняя: минимум = 0.5x, максимум = 2x.
        float expectedMaturity = m.seedCostEnergy / 3f;
        int minMaturity = (int) Math.max(5, expectedMaturity / 2f);   // половина ожидаемого
        int maxMaturity = (int) Math.max(5, expectedMaturity * 2f);   // в два раза больше ожидаемого
        m.fruitMaturityAge = Math.max(minMaturity, Math.min(m.fruitMaturityAge, maxMaturity));
    }

    // ================= MUTATORS =================

    /**
     * Аддитивная мутация float: value + gauss * delta, clamp [min, max].
     * delta — фиксированная для поля (не зависит от min/max).
     */
    private float mutateFloat(float value, float min, float max, float delta, Random rnd) {
        float factor = (float) rnd.nextGaussian() * delta;
        return Math.max(min, Math.min(max, value + factor));
    }

    /**
     * Аддитивная мутация int: value + gauss * delta (с округлением), clamp [min, max].
     * Эквивалентна float-версии по распределению.
     */
    private int mutateInt(int value, int min, int max, float delta, Random rnd) {
        float factor = (float) rnd.nextGaussian() * delta;
        return Math.max(min, Math.min(max, Math.round(value + factor)));
    }
}
