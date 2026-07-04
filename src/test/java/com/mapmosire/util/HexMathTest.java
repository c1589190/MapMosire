package com.mapmosire.util;

import com.mapmosire.model.HexCoord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HexMathTest {

    @Test
    void neighborsReturnsSix() {
        List<HexCoord> neighbors = HexMath.neighbors(new HexCoord(5, 5));
        assertThat(neighbors).hasSize(6);
        assertThat(neighbors).allMatch(n -> HexMath.distance(n, new HexCoord(5, 5)) == 1);
    }

    @Test
    void inBounds() {
        assertThat(HexMath.inBounds(new HexCoord(0, 0), 10, 8)).isTrue();
        assertThat(HexMath.inBounds(new HexCoord(9, 7), 10, 8)).isTrue();
        assertThat(HexMath.inBounds(new HexCoord(10, 0), 10, 8)).isFalse();
        assertThat(HexMath.inBounds(new HexCoord(0, 8), 10, 8)).isFalse();
        assertThat(HexMath.inBounds(new HexCoord(-1, 0), 10, 8)).isFalse();
    }

    @Test
    void isAdjacent() {
        HexCoord a = new HexCoord(5, 5);
        assertThat(HexMath.isAdjacent(a, a.neighbor(0))).isTrue();
        assertThat(HexMath.isAdjacent(a, a.neighbor(5))).isTrue();
        assertThat(HexMath.isAdjacent(a, a)).isFalse();
        assertThat(HexMath.isAdjacent(a, a.neighbor(0).neighbor(0))).isFalse();
    }

    @Test
    void sharedNeighbors() {
        HexCoord a = new HexCoord(5, 5);
        HexCoord b = a.neighbor(0); // (6,5)
        List<HexCoord> shared = HexMath.sharedNeighbors(a, b);
        assertThat(shared).hasSize(2); // two hexes adjacent to both
    }
}
