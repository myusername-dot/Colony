package io.github.colony.environment;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Связь массы океана и его уровня: уровень следует за массой, но ограничен
 * бассейном и берегами.
 */
class OceanLevelTest {

    /** Профиль дна: у левых колонок дно глубокое, у правых — уходит на сушу. */
    private static final int[] BEACHES = {35, 42, 50, 58, 62, 70, 80};
    private static final float UNIT = 5f;

    private static OceanLevel level() {
        return new OceanLevel(BEACHES, 120, UNIT, 55, 70);
    }

    @Test
    void levelFor_massFor_roundTrip() {
        OceanLevel ocean = level();
        for (int l = 56; l <= 70; l++) {
            assertThat(ocean.levelFor(ocean.massFor(l)))
                .as("уровень %d должен восстанавливаться из своей массы", l)
                .isEqualTo(l);
        }
    }

    @Test
    void moreMass_meansHigherLevel() {
        OceanLevel ocean = level();
        float low = ocean.massFor(57);
        float high = ocean.massFor(64);

        assertThat(high).isGreaterThan(low);
        assertThat(ocean.levelFor(low)).isLessThan(ocean.levelFor(high));
    }

    @Test
    void levelIsClampedToBasinAndShores() {
        OceanLevel ocean = level();

        assertThat(ocean.levelFor(0f)).isEqualTo(55);          // ниже дна не падает
        assertThat(ocean.levelFor(1_000_000f)).isEqualTo(70);  // выше берегов не растёт
    }

    @Test
    void emptyProfile_costsNothingPerLevel() {
        OceanLevel ocean = new OceanLevel(new int[]{80, 80}, 120, UNIT, 55, 70);

        // все колонки выше любого уровня — вода не набирается,
        // и любая масса мгновенно заполняет бассейн до максимума
        assertThat(ocean.massFor(70)).isZero();
        assertThat(ocean.levelFor(10f)).isEqualTo(70);
    }
}
