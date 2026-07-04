package com.mapmosire.model;

/**
 * Utility for 6-bit hex-edge directional bitmasks.
 *
 * <p>Used by: riverMask, roadMask, ridgeMask.
 * Each bit (0-5) represents a hex edge direction.
 *
 * <pre>
 * Direction mapping (pointy-top hex):
 *     5(NE)   0(E)
 *       \\  ___  /
 *        \\/   \\/
 *        /\\   /\\
 *       /  ‾‾  \\
 *     4(NW)      1(SE)
 *        3(W)   2(SW)
 * </pre>
 */
public final class EdgeMask {

    public static final int ALL_EDGES = 0b111111;  // 63
    public static final int NONE = 0;

    private EdgeMask() {}

    /** Check if a specific edge is set. */
    public static boolean has(int mask, int direction) {
        if (direction < 0 || direction > 5) {
            throw new IllegalArgumentException("direction must be 0-5, got: " + direction);
        }
        return (mask & (1 << direction)) != 0;
    }

    /** Set a specific edge bit. */
    public static int set(int mask, int direction) {
        validateDirection(direction);
        return mask | (1 << direction);
    }

    /** Clear a specific edge bit. */
    public static int clear(int mask, int direction) {
        validateDirection(direction);
        return mask & ~(1 << direction);
    }

    /** Check if any edge is set. */
    public static boolean any(int mask) {
        return mask != NONE;
    }

    /** Count how many edges are set. */
    public static int count(int mask) {
        return Integer.bitCount(mask & ALL_EDGES);
    }

    /** Get direction of the first set edge, or -1 if none. */
    public static int firstDirection(int mask) {
        if (mask == NONE) return -1;
        return Integer.numberOfTrailingZeros(mask & ALL_EDGES);
    }

    /** Validate mask is in range 0-63. */
    public static void validate(int mask) {
        if ((mask & ~ALL_EDGES) != 0) {
            throw new IllegalArgumentException(
                    "Edge mask must be 0-63 (6-bit), got: " + mask);
        }
    }

    private static void validateDirection(int direction) {
        if (direction < 0 || direction > 5) {
            throw new IllegalArgumentException("direction must be 0-5, got: " + direction);
        }
    }
}
