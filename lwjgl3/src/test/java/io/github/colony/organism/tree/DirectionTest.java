// src/test/java/io/github/colony/organism/tree/DirectionTest.java
package io.github.colony.organism.tree;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DirectionTest {

    @Test
    void count_isEight() {
        assertThat(Direction.COUNT).isEqualTo(8);
    }

    @Test
    void up_and_down() {
        assertThat(Direction.up()).isZero();
        assertThat(Direction.down()).isEqualTo(4);
    }

    @Test
    void rotate_byOneWrapsForward() {
        assertThat(Direction.rotate(0, 1)).isEqualTo(1);
        assertThat(Direction.rotate(7, 1)).isEqualTo(0);
    }

    @Test
    void rotate_byMinusOneWrapsBackward() {
        assertThat(Direction.rotate(0, -1)).isEqualTo(7);
        assertThat(Direction.rotate(1, -1)).isEqualTo(0);
    }

    @Test
    void rotate_byFullCircle_isIdentity() {
        for (int dir = 0; dir < 8; dir++) {
            assertThat(Direction.rotate(dir, 8)).isEqualTo(dir);
            assertThat(Direction.rotate(dir, -8)).isEqualTo(dir);
            assertThat(Direction.rotate(dir, 16)).isEqualTo(dir);
        }
    }

    @Test
    void rotate_largeDeltas_wrapCorrectly() {
        for (int dir = 0; dir < 8; dir++) {
            for (int delta : new int[]{100, -100, 1000, -1000}) {
                int expected = ((dir + delta) % 8 + 8) % 8;
                assertThat(Direction.rotate(dir, delta)).isEqualTo(expected);
            }
        }
    }

    @Test
    void rotate_roundTrip() {
        for (int dir = 0; dir < 8; dir++) {
            assertThat(Direction.rotate(Direction.rotate(dir, 1), -1)).isEqualTo(dir);
            assertThat(Direction.rotate(Direction.rotate(dir, -3), 3)).isEqualTo(dir);
        }
    }

    @Test
    void dxDy_matchDocumentedDirections() {
        assertThat(Direction.DX[0]).isZero();
        assertThat(Direction.DY[0]).isEqualTo(1);
        assertThat(Direction.DX[2]).isEqualTo(1);
        assertThat(Direction.DY[2]).isZero();
        assertThat(Direction.DX[4]).isZero();
        assertThat(Direction.DY[4]).isEqualTo(-1);
        assertThat(Direction.DX[6]).isEqualTo(-1);
        assertThat(Direction.DY[6]).isZero();
    }

    @Test
    void dxDy_areCardinalOrDiagonal() {
        for (int i = 0; i < Direction.COUNT; i++) {
            int dx = Direction.DX[i];
            int dy = Direction.DY[i];
            // кардинальное (|dx|+|dy|=1) или диагональное (=2)
            assertThat(Math.abs(dx) + Math.abs(dy)).as("dir " + i).isBetween(1, 2);
            assertThat(Math.abs(dx)).isLessThanOrEqualTo(1);
            assertThat(Math.abs(dy)).isLessThanOrEqualTo(1);
        }
    }
}
