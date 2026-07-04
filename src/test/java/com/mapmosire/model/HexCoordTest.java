package com.mapmosire.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HexCoordTest {

    @Test
    void cubeCoordinate() {
        assertThat(new HexCoord(3, 2).s()).isEqualTo(-5);
        assertThat(new HexCoord(0, 0).s()).isEqualTo(0);
        assertThat(new HexCoord(-1, 3).s()).isEqualTo(-2);
    }

    @Test
    void neighborDirections() {
        HexCoord origin = new HexCoord(5, 5);
        assertThat(origin.neighbor(0)).isEqualTo(new HexCoord(6, 5)); // E
        assertThat(origin.neighbor(1)).isEqualTo(new HexCoord(5, 6)); // SE
        assertThat(origin.neighbor(2)).isEqualTo(new HexCoord(4, 6)); // SW
        assertThat(origin.neighbor(3)).isEqualTo(new HexCoord(4, 5)); // W
        assertThat(origin.neighbor(4)).isEqualTo(new HexCoord(5, 4)); // NW
        assertThat(origin.neighbor(5)).isEqualTo(new HexCoord(6, 4)); // NE
    }

    @Test
    void neighborRoundTrip() {
        HexCoord origin = new HexCoord(10, 10);
        // Going E then W should return to origin
        assertThat(origin.neighbor(0).neighbor(3)).isEqualTo(origin);
        // Going SE then NW should return to origin
        assertThat(origin.neighbor(1).neighbor(4)).isEqualTo(origin);
    }

    @Test
    void invalidDirection() {
        assertThatThrownBy(() -> new HexCoord(0, 0).neighbor(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HexCoord(0, 0).neighbor(6))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void distance() {
        HexCoord a = new HexCoord(3, 2);
        HexCoord b = new HexCoord(0, 0);
        assertThat(a.distanceTo(a)).isEqualTo(0);
        assertThat(a.distanceTo(a.neighbor(0))).isEqualTo(1);
        assertThat(a.distanceTo(b)).isEqualTo(5); // max(|Δq|,|Δr|,|Δs|)
    }

    @Test
    void distanceSymmetric() {
        HexCoord a = new HexCoord(7, 3);
        HexCoord b = new HexCoord(1, 5);
        assertThat(a.distanceTo(b)).isEqualTo(b.distanceTo(a));
    }

    @Test
    void distanceTriangleInequality() {
        HexCoord a = new HexCoord(0, 0);
        HexCoord b = new HexCoord(5, 2);
        HexCoord c = new HexCoord(3, 4);
        int d_ab = a.distanceTo(b);
        int d_bc = b.distanceTo(c);
        int d_ac = a.distanceTo(c);
        assertThat(d_ac).isLessThanOrEqualTo(d_ab + d_bc);
    }
}
