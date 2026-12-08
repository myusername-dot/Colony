package io.github.colony.simulationengine.systems;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.WorldSettings;
import io.github.colony.organism.tree.CellType;
import io.github.colony.organism.tree.Leaf;
import io.github.colony.organism.tree.Tree;
import io.github.colony.organism.tree.TreeNode;

import java.util.List;

/**
 * Система освещения: природный свет (вода/почва) + биологическое затенение
 * (WOOD / BUD / DORMANT_BUD / листья).
 * <p>
 * Один проход по тайлам сверху вниз. Состояние — два бегущих значения
 * на колонку:
 * <ul>
 *   <li>{@code runningLight} — сколько света дошло до текущего яруса
 *       (после воды/почвы и затенений от источников ВЫШЕ);</li>
 *   <li>{@code runningBioShade} — накопленная биологическая тень от
 *       источников выше (для шейдеров / отладки).</li>
 * </ul>
 * <p>
 * Инварианты (сохранены из старого naturalShading + applyWood/LeafShading):
 * <ul>
 *   <li>почва полностью блокирует свет и для себя, и ниже;</li>
 *   <li>вода поглощает {@link WorldSettings#lightWaterAbsorption} в СВОЁМ
 *       тайле (накопительно);</li>
 *   <li>источник (WOOD/BUD/лист) в тайле {@code y} затеняет тайлы
 *       {@code y-1 .. 0}, но НЕ свой собственный — поэтому
 *       {@code availableLight} и {@code biologicalShade} для {@code y}
 *       записываются ДО учёта собственного {@code occupantNode}/{@code occupantLeaf};</li>
 *   <li>{@code ROOT} не затеняет;</li>
 *   <li>порядок источников в одном тайле неважен — они складываются
 *       (ассоциативность).</li>
 * </ul>
 * <p>
 * Сложность: {@code O(W × H)} независимо от числа узлов и листьев
 * (было {@code O(W × H + nodes × H + leaves × H)}).
 * <p>
 * Порядок вызовов (см. {@code SimulationEngine.updateStep}):
 * <pre>
 *   climate → soil → light → treeManager → seedManager
 * </pre>
 * {@code light.update()} ОБЯЗАН идти ДО {@code tree.update()}:
 * {@code TreeMetabolism.collectResources()} и {@code TreeLeaves.createLeaf()}
 * читают {@code tile.availableLight}. Семена свет не читают — теневыносливость
 * решается на листе.
 */
public class LightSystem {

    private static final float LIGHT_IN_AIR = 1.0f;
    private static final float MIN_LIGHT_INTENSITY = 0f;

    private final EnvironmentTile[][] grid;
    private final WorldSettings settings;

    public LightSystem(EnvironmentTile[][] grid, List<Tree> trees, WorldSettings settings) {
        this.grid = grid;
        this.settings = settings;
    }

    /**
     * Один тик освещения: единый проход по всем тайлам сверху вниз.
     * <p>
     * Листья затеняют соседние тайлы своим постоянным геномным
     * {@link Leaf#shadingStrength}. Мерцание вынесено в рендерер и больше
     * не трогает RNG/симуляцию.
     */
    public void update() {
        // Единый проход по тайлам сверху вниз
        final int width = WorldSettings.WORLD_WIDTH;
        final int height = WorldSettings.WORLD_HEIGHT;

        for (int x = 0; x < width; x++) {
            EnvironmentTile[] column = grid[x];
            float runningLight = LIGHT_IN_AIR;
            float runningBioShade = 0f;

            for (int y = height - 1; y >= 0; y--) {
                EnvironmentTile tile = column[y];

                // 2a. Природное поглощение в этом тайле.
                //     Вода уменьшает свет, дошедший до тайла (включая сам тайл).
                //     Почва полностью блокирует (и этот тайл, и всё ниже).
                if (tile.isSoil) {
                    runningLight = MIN_LIGHT_INTENSITY;
                } else if (tile.hasWater) {
                    runningLight -= Math.max(0f, settings.lightWaterAbsorption);
                    if (runningLight < MIN_LIGHT_INTENSITY) runningLight = MIN_LIGHT_INTENSITY;
                }

                // 2b. Записать итог для ЭТОГО тайла (до учёта собственных источников).
                tile.availableLight = runningLight;
                tile.biologicalShade = runningBioShade;

                // 2c. Затенение от occupantNode / occupantLeaf В ЭТОМ ТАЙЛЕ.
                //     Действует только на тайлы НИЖЕ (y-1 .. 0), не на себя.
                float bioHere = 0f;

                TreeNode node = tile.getOccupantNode();
                if (node != null) {
                    switch (node.type()) {
                        case WOOD:
                            bioHere += node.owner.genome.epigenetics.woodShadingStrength;
                            break;
                        case BUD:
                        case DORMANT_BUD:
                            bioHere += node.owner.genome.epigenetics.budShadingStrength;
                            break;
                        default:
                            // ROOT / прочее — не затеняет
                            break;
                    }
                }

                Leaf leaf = tile.getOccupantLeaf();
                if (leaf != null && leaf.shadingStrength > 0f) {
                    bioHere += leaf.shadingStrength;
                }

                // Fruits не затеняют: нет гена fruitShadingStrength,
                // и старый код их не учитывал.

                // 2d. Накопить для следующего (более низкого) яруса.
                if (bioHere > 0f) {
                    runningLight -= bioHere;
                    if (runningLight < MIN_LIGHT_INTENSITY) runningLight = MIN_LIGHT_INTENSITY;
                    runningBioShade += bioHere;
                }
            }
        }
    }
}
