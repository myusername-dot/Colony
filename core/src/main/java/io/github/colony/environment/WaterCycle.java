package io.github.colony.environment;

/**
 * Замкнутый цикл воды: дождевой бак (атмосфера) + океан.
 * <p>
 * Инвариант: {@code Σ water(активная почва) + tank + ocean = const}.
 * <ul>
 *   <li>{@link #evaporate} — почва/растение отдают воду в бак (испарение,
 *       транспирация);</li>
 *   <li>{@link #take} — бак отдаёт воду на дождь;</li>
 *   <li>{@link #runoff} — грунтовый сток с суши уходит в океан;</li>
 *   <li>{@link #evaporateOcean} — океан испаряется обратно в бак
 *       (скорость ограничена сверху, а не пропорциональна объёму: иначе
 *       океан высохнет и осушит планету).</li>
 * </ul>
 * Уровень океана следует за его массой (см. {@code OceanLevel}), но у
 * бассейна есть неприкосновенный минимум: {@link #setOceanFloor}. Ниже него
 * океан не отдаёт воду — иначе масса падала бы ниже уровня
 * {@code OCEAN_LEVEL_MIN}, а уровень оставался бы на месте и врал бы о том,
 * сколько воды в мире.
 */
public final class WaterCycle {

    // Внутри double: на массе океана (~65 000) float-операции за тик
    // копят систематический дрейф при подпитке тысяч тайлов
    private double tank;
    private double ocean;
    private double oceanCapacity;
    /** Неприкосновенный объём бассейна: ниже него вода не отдаётся. */
    private double oceanFloor;

    public WaterCycle(float initialTank, float initialOcean, float oceanCapacity) {
        this.tank = Math.max(0d, initialTank);
        this.ocean = Math.max(0d, initialOcean);
        this.oceanCapacity = Math.max(1d, oceanCapacity);
    }

    /** Резервуар без океана (для простых сценариев и тестов почвы). */
    public WaterCycle(float initialTank) {
        this(initialTank, 0f, 1f);
    }

    /** Дождевой бак (атмосфера над почвой). */
    public float tank() { return (float) tank; }

    /** Масса океана. */
    public float ocean() { return (float) ocean; }

    public float oceanCapacity() { return (float) oceanCapacity; }

    /** Начальная установка массы океана (после генерации рельефа). */
    public void setOcean(float mass) {
        this.ocean = Math.max(oceanFloor, mass);
    }

    /** Начальная установка ёмкости бассейна. */
    public void setOceanCapacity(float capacity) {
        this.oceanCapacity = Math.max(1d, capacity);
    }

    /**
     * Задать неприкосновенный объём бассейна — массу океана на уровне
     * {@code OCEAN_LEVEL_MIN}. Испарение и капиллярный подхват не могут
     * опустить океан ниже: иначе уровень упёрся бы в минимум, а масса
     * продолжала бы уходить в бак, и уровень перестал бы соответствовать массе.
     */
    public void setOceanFloor(float floor) {
        this.oceanFloor = Math.max(0d, floor);
        if (this.ocean < this.oceanFloor) this.ocean = this.oceanFloor;
    }

    /** Масса океана сверх неприкосновенного объёма — только она доступна. */
    private double drainableOcean() { return Math.max(0d, ocean - oceanFloor); }

    /** Отдать воду в бак (испарение, транспирация, сток из бака не сюда). */
    public void evaporate(float amount) {
        if (amount <= 0f) return;
        tank += amount;
    }

    /** Забрать из бака не больше, чем есть. */
    public float take(float amount) {
        if (amount <= 0f) return 0f;
        double taken = Math.min(tank, amount);
        tank -= taken;
        return (float) taken;
    }

    /**
     * Забрать воду из океана (питание водоносного горизонта капиллярами).
     * Ниже {@link #oceanFloor} вода не отдаётся.
     *
     * @return сколько реально взято
     */
    public float takeOcean(float amount) {
        if (amount <= 0f) return 0f;
        double taken = Math.min(drainableOcean(), amount);
        ocean -= taken;
        return (float) taken;
    }

    /**
     * Грунтовый сток с суши в океан. Если океан уже полон — излишек уходит
     * в бак (не теряется).
     */
    public void runoff(float amount) {
        if (amount <= 0f) return;
        double free = Math.max(0d, oceanCapacity - ocean);
        double toOcean = Math.min(amount, free);
        ocean += toOcean;
        tank += amount - toOcean;
    }

    /**
     * Испарение океана в бак: поверхностно-ограниченное, не пропорциональное
     * объёму (иначе положительная обратная связь и высыхание). Ниже
     * {@link #oceanFloor} не испаряет.
     *
     * @return сколько реально испарилось
     */
    public float evaporateOcean(float maxAmount) {
        if (maxAmount <= 0f) return 0f;
        double evap = Math.min(drainableOcean(), maxAmount);
        if (evap <= 0d) return 0f;
        ocean -= evap;
        tank += evap;
        return (float) evap;
    }

    /** Вся вода в резервуарах (без почвы) — для инварианта. */
    public float total() { return (float) (tank + ocean); }

    @Override
    public String toString() {
        return "WaterCycle{tank=" + tank + ", ocean=" + ocean + '}';
    }
}
