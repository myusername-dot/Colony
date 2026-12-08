package io.github.colony.organism.tree;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.SoilHorizon;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Регрессия на «гибель на богатой почве».
 * <p>
 * До появления управления всасыванием корни качали воду и минералы «впрок»:
 * энергозатраты пропорциональны объёму ({@code waterGain} × rate + транспорт),
 * поэтому на плодородной почве сеянец тратил всю энергию на закачку пула
 * и умирал, имея тысячи единиц воды и минералов. Тест фиксирует, что дерево
 * на богатой почве растёт, а пул не раздувается до бесконечности.
 */
class RichSoilGrowthTest {

    /** Богатая почва: поверхность y=5, корень в (5,5), вокруг — плодородный блок. */
    private static TestWorld richWorld() {
        TestWorld tw = new TestWorld(new int[]{5, 5});
        for (int x = 0; x <= 25; x++) {
            for (int y = 0; y <= 5; y++) {
                EnvironmentTile t = tw.world.getTile(x, y);
                t.isSoil = true;
                t.baseDepth = 5 - y;
                t.horizon = SoilHorizon.HUMUS;
                t.maxWater = t.horizon.maxWater;
                t.water = t.maxWater;          // почва насыщена
                t.maxMinerals = 100f;
                t.availableMinerals = 90f;     // и богата минералами
            }
        }
        tw.tree.pool.energy = 150f;
        tw.tree.pool.water = 150f;
        tw.tree.pool.minerals = 150f;
        return tw;
    }

    @Test
    void seedling_onRichSoil_doesNotStarveOnUptake() {
        TestWorld tw = richWorld();
        tw.spawnBud(5, 6, Direction.up(), tw.genome.structure.aerialRules.get('X'));
        tw.spawnBud(5, 4, Direction.down(), tw.genome.structure.subterraneanRules.get('X'));

        for (int i = 1; i <= 120; i++) {
            tw.tree.update();
            // Полная проверка O(n²) — на 400+ узлах незачем гонять её каждый тик
            if (i % 10 == 0) tw.verify();
        }
        tw.verify();

        assertThat(tw.tree.alive)
            .as("дерево не должно гибнуть от энергозатрат на всасывание")
            .isTrue();
        assertThat(tw.tree.allNodes.size())
            .as("дерево должно успеть вырасти")
            .isGreaterThan(100);
        assertThat(tw.tree.pool.water)
            .as("пул не должен раздуваться: всасывание ограничено потребностью")
            .isLessThan(tw.tree.metabolism.waterStorageCap() * 2f + 100f);
        assertThat(tw.tree.pool.minerals)
            .as("пул минералов не должен раздуваться")
            .isLessThan(tw.tree.metabolism.mineralStorageCap() * 2f + 100f);
    }
}
