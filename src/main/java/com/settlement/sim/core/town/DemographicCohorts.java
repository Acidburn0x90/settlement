package com.settlement.sim.core.town;

/**
 * Age/gender cohort wrapper used by the settlement demographic loop.
 * <p>
 * Four female cohorts (children, youth, adults, elders) map directly onto the default
 * {@link LeslieMatrix} fertility and survival vectors used by the simulation.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public record DemographicCohorts(int children, int youth, int adults, int elders) {

    /** Default female fertility per cohort (children, youth, adults, elders). */
    public static final double[] DEFAULT_FERTILITY = {0.0, 0.90, 0.35, 0.0};

    /** Default survival per cohort, including elder retention. */
    public static final double[] DEFAULT_SURVIVAL = {0.95, 0.95, 0.85, 0.45};

    /** Cached immutable default Leslie matrix reused by {@link #defaultMatrix()} and {@link #project()}. */
    private static final LeslieMatrix DEFAULT_MATRIX = new LeslieMatrix(DEFAULT_FERTILITY, DEFAULT_SURVIVAL);

    /** Validates non-negative cohort counts. */
    public DemographicCohorts {
        if (children < 0 || youth < 0 || adults < 0 || elders < 0) {
            throw new IllegalArgumentException("cohort counts must be >= 0");
        }
    }

    /**
     * Returns the default simulation matrix.
     *
     * @return shared immutable {@link LeslieMatrix}
     */
    public static LeslieMatrix defaultMatrix() {
        return DEFAULT_MATRIX;
    }

    /**
     * Projects these cohorts by one generation using the default matrix.
     *
     * @return next-generation cohort counts, rounded to integers
     */
    public DemographicCohorts project() {
        return this.project(DEFAULT_MATRIX);
    }

    /**
     * Projects these cohorts by one generation.
     *
     * @param matrix Leslie matrix to apply
     * @return next-generation cohort counts, rounded to integers
     * @throws IllegalArgumentException if {@code matrix} is {@code null}
     * @throws ArithmeticException      if any rounded cohort overflows {@code int}
     */
    public DemographicCohorts project(LeslieMatrix matrix) {
        if (matrix == null) {
            throw new IllegalArgumentException("matrix must not be null");
        }
        double[] next = matrix.project(this.toVector());
        return new DemographicCohorts(
                Math.toIntExact(Math.round(next[0])),
                Math.toIntExact(Math.round(next[1])),
                Math.toIntExact(Math.round(next[2])),
                Math.toIntExact(Math.round(next[3]))
        );
    }

    /**
     * Returns total female population.
     *
     * @return sum of all cohorts
     */
    public int total() {
        return Math.addExact(Math.addExact(this.children, this.youth), Math.addExact(this.adults, this.elders));
    }

    /**
     * Converts to the matrix vector form.
     *
     * @return cohort vector
     */
    public double[] toVector() {
        return new double[]{this.children, this.youth, this.adults, this.elders};
    }
}
