package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldGrid;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.Direction;
import io.github.colony.organism.tree.Seed;
import io.github.colony.organism.tree.Tree;
import io.github.colony.random.RandomSource;

import java.util.Iterator;
import java.util.List;

/**
 * Система семян: движение, падение, герминация, разложение.
 * <p>
 * Отвечает за:
 * - addSeed()  — добавить семя в мир (с проверкой тайла);
 * - update()   — тик всех семян (через seed.update(environmentGrid));
 * - createTreeFromSeed() — превратить проросшее семя в дерево.
 * <p>
 * НЕ хранит список семян — он в SimulationEngine.seeds (это данные).
 * НЕ управляет климатом/светом/почвой — только читает environmentGrid.
 * НЕ управляет деревьями — только создаёт новое дерево при герминации
 * и добавляет его в trees.
 * <p>
 * ВАЖНО: после создания дерева в trees — его корневой узел занимает тайл
 * (tile.occupantNode = tree.root), а семя удаляется из seeds.
 * <p>
 * Контракт со списками:
 * - seeds: SeedManager мутирует (add/remove) — список принадлежит SimulationEngine.
 * - trees: SeedManager добавляет новые деревья при герминации.
 */
public class SeedManager {

    private final WorldGrid world;
    private final List<Tree> trees;
    private final List<Seed> seeds;
    private final WorldSettings settings;
    private final RandomSource rng;

    public SeedManager(WorldGrid world,
                       List<Tree> trees, List<Seed> seeds,
                       WorldSettings settings, RandomSource rng) {
        this.world = world;
        this.trees = trees;
        this.seeds = seeds;
        this.settings = settings;
        this.rng = rng;
    }

    /**
     * Добавить семя в мир.
     * Если тайл невалиден или переполнен — семя гибнет.
     * Иначе — инкрементируется seedsCount и семя попадает в seeds.
     */
    public void addSeed(Seed seed) {
        int tx = (int) Math.floor(seed.x);
        int ty = (int) Math.floor(seed.y);
        if (world.getTile(tx, ty) == null) { seed.kill(world); return; }
        if (!world.authority().tryAddSeed(tx, ty)) { seed.kill(world); return; }
        seeds.add(seed);
    }

    /**
     * Один тик всех семян: падение, ожидание, герминация, разложение.
     */
    public void update() {
        Iterator<Seed> it = seeds.iterator();
        while (it.hasNext()) {
            Seed seed = it.next();

            int oldTx = (int) Math.floor(seed.x);
            int oldTy = (int) Math.floor(seed.y);

            boolean germinated = seed.update(world);

            int newTx = (int) Math.floor(seed.x);
            int newTy = (int) Math.floor(seed.y);

            // Семя переместилось
            if (newTx != oldTx || newTy != oldTy) {
                if (isValidTile(oldTx, oldTy)) {
                    world.authority().removeSeed(oldTx, oldTy);   // было: grid[oldTx][oldTy].decrementSeedsCount()
                }
                if (isValidTile(newTx, newTy)) {
                    if (!world.authority().tryAddSeed(newTx, newTy)) {   // было: target.canAddSeed() + target.incrementSeedsCount()
                        seed.kill(world);
                        it.remove();
                        continue;
                    }
                } else {
                    seed.kill(world);
                    it.remove();
                    continue;
                }
            }

            if (germinated) {
                if (isValidTile(newTx, newTy)) world.authority().removeSeed(newTx, newTy);
                if (!createTreeFromSeed(seed, newTx, newTy)) {
                    // Дерево не создалось (тайл занят/не почва) — ресурсы семени
                    // возвращаем в мир, иначе они исчезают из баланса
                    seed.kill(world);
                }
                it.remove();
            } else if (seed.isDead()) {
                if (isValidTile(newTx, newTy)) world.authority().removeSeed(newTx, newTy);
                it.remove();
            }
        }
    }

    /**
     * Превратить проросшее семя в дерево.
     * Семя уже удалено из seeds — здесь только создание Tree и BUD-ов.
     */
    private boolean createTreeFromSeed(Seed seed, int gx, int gy) {
        if (!isValidTile(gx, gy)) return false;
        // Слева от первой суши (под океаном) растения не живут
        if (gx < world.plantZoneMinX()) return false;
        EnvironmentTile tile = world.getTile(gx, gy);
        if (tile == null) return false;
        if (!tile.isSoil || tile.getOccupantNode() != null) return false;

        Tree newTree = new Tree(seed.genome, gx, gy, tile, world, seed.pool.copy(), rng);
        if (!world.authority().tryPlaceNode(gx, gy, newTree.root)) return false;   // было: tile.occupantNode = newTree.root
        trees.add(newTree);

        if (gy + 1 < WorldSettings.WORLD_HEIGHT) {
            EnvironmentTile above = world.getTile(gx,gy + 1);
            newTree.spawnInitialBud(above, gx, gy + 1, Direction.up(),
                newTree.genome.structure.aerialRules.get('X'));
        }
        if (gy - 1 >= 0) {
            EnvironmentTile below = world.getTile(gx, gy - 1);
            newTree.spawnInitialBud(below, gx, gy - 1, Direction.down(),
                newTree.genome.structure.subterraneanRules.get('X'));
        }
        return true;
    }

    private boolean isValidTile(int x, int y) {
        return x >= 0 && x < WorldSettings.WORLD_WIDTH
            && y >= 0 && y < WorldSettings.WORLD_HEIGHT;
    }
}
