package com.editora.coverage;

/** How much of one source line ran under the tests. */
public enum LineHit {
    /** Every part of the line ran. */
    COVERED,
    /** The line ran, but some of its branches (or some of the statements on it) never did. */
    PARTIAL,
    /** Nothing on the line ran. */
    MISSED;

    /** Two parts of one line's hits put together (two of Go's blocks on it): partial when they differ. */
    LineHit and(LineHit other) {
        if (this == other) {
            return this;
        }
        return PARTIAL;
    }
}
