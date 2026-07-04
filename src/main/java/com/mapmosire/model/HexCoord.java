package com.mapmosire.model;

/**
 * Axial coordinates for a hex grid cell.
 * Uses the "pointy-top" orientation with axial (q, r) coordinates.
 *
 * <p>Direction mapping (0-5):
 * <pre>
 *     5(NE)  0(E)
 *       \  ___  /
 *        \/   \/
 *        /\   /\
 *       /  ‾‾  \
 *     4(NW)     1(SE)
 *        3(W)  2(SW)
 * </pre>
 */
public record HexCoord(int q, int r) {

    /** Cube coordinate s = -q - r (always satisfies q + r + s = 0). */
    public int s() {
        return -q - r;
    }

    /**
     * Get the neighbor in the given direction.
     * @param direction 0=E, 1=SE, 2=SW, 3=W, 4=NW, 5=NE
     */
    public HexCoord neighbor(int direction) {
        return switch (direction) {
            case 0 -> new HexCoord(q + 1, r);
            case 1 -> new HexCoord(q, r + 1);
            case 2 -> new HexCoord(q - 1, r + 1);
            case 3 -> new HexCoord(q - 1, r);
            case 4 -> new HexCoord(q, r - 1);
            case 5 -> new HexCoord(q + 1, r - 1);
            default -> throw new IllegalArgumentException(
                    "Direction must be 0-5, got: " + direction);
        };
    }

    /**
     * Hex distance (Manhattan distance in cube coordinates divided by 2).
     */
    public int distanceTo(HexCoord other) {
        return (Math.abs(q - other.q)
                + Math.abs(r - other.r)
                + Math.abs(s() - other.s())) / 2;
    }

    @Override
    public String toString() {
        return "(" + q + "," + r + ")";
    }
}
