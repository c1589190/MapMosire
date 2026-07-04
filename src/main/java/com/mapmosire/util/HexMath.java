package com.mapmosire.util;

import com.mapmosire.model.HexCoord;
import java.util.List;
import java.util.stream.IntStream;

/** Pure hex-grid math utilities. */
public final class HexMath {

    private HexMath() {}

    /** All 6 neighbors of a hex cell. */
    public static List<HexCoord> neighbors(HexCoord coord) {
        return IntStream.range(0, 6)
                .mapToObj(coord::neighbor)
                .toList();
    }

    /** Hex distance between two cells. */
    public static int distance(HexCoord a, HexCoord b) {
        return a.distanceTo(b);
    }

    /** Check if a hex coordinate is within the grid bounds. */
    public static boolean inBounds(HexCoord coord, int width, int height) {
        return coord.q() >= 0 && coord.q() < width
                && coord.r() >= 0 && coord.r() < height;
    }

    /** Check if two hex cells are adjacent (distance == 1). */
    public static boolean isAdjacent(HexCoord a, HexCoord b) {
        return distance(a, b) == 1;
    }

    /** Get the set of common neighbors between two adjacent hexes (the 2 shared neighbors). */
    public static List<HexCoord> sharedNeighbors(HexCoord a, HexCoord b) {
        return neighbors(a).stream()
                .filter(n -> isAdjacent(n, b))
                .toList();
    }
}
