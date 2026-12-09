package com.settlement.sim.core.town;

import java.util.Arrays;

/**
 * Discrete Leslie age-structured population matrix.
 * <p>
 * Cohort {@code 0} is the youngest female class. Fertility gives female births per female in
 * each class; survival gives the fraction of a class entering the next class. The final class
 * may also retain survivors within the class.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class LeslieMatrix {

    private static final int POWER_ITERATIONS = 256;
    private static final double CONVERGENCE_EPSILON = 1.0e-12;

    private final double[] fertility;
    private final double[] survival;

    /**
     * Creates a matrix.
     *
     * @param fertility per-cohort fertility rates ({@code >= 0}, non-null)
     * @param survival  per-cohort survival rates ({@code >= 0}, non-null, same length)
     * @throws IllegalArgumentException if arrays are null, empty, mismatched, or contain invalid values
     */
    public LeslieMatrix(double[] fertility, double[] survival) {
        validateRates(fertility, "fertility");
        validateRates(survival, "survival");
        if (fertility.length != survival.length) {
            throw new IllegalArgumentException("fertility and survival must have the same length");
        }
        this.fertility = fertility.clone();
        this.survival = survival.clone();
    }

    private static void validateRates(double[] rates, String name) {
        if (rates == null || rates.length == 0) {
            throw new IllegalArgumentException(name + " must be a non-empty array");
        }
        for (double rate : rates) {
            if (!Double.isFinite(rate) || rate < 0.0) {
                throw new IllegalArgumentException(name + " must contain finite values >= 0.0");
            }
        }
    }

    /**
     * Projects one generation.
     *
     * @param cohorts current female cohort counts ({@code >= 0}, same length)
     * @return next-generation female cohort counts
     * @throws IllegalArgumentException if the vector is null, mismatched, or contains invalid values
     */
    public double[] project(double[] cohorts) {
        if (cohorts == null || cohorts.length != this.fertility.length) {
            throw new IllegalArgumentException("cohorts must match matrix length");
        }
        for (double count : cohorts) {
            if (!Double.isFinite(count) || count < 0.0) {
                throw new IllegalArgumentException("cohorts must contain finite values >= 0.0");
            }
        }

        double[] next = new double[cohorts.length];
        this.projectInto(cohorts, next);
        return next;
    }

    private void projectInto(double[] cohorts, double[] next) {
        int n = cohorts.length;
        double births = 0.0;
        for (int i = 0; i < n; i++) {
            births += this.fertility[i] * cohorts[i];
        }
        next[0] = births;
        if (n == 1) {
            next[0] += this.survival[0] * cohorts[0];
            return;
        }
        for (int i = 1; i < n; i++) {
            double survivors = this.survival[i - 1] * cohorts[i - 1];
            if (i == n - 1) {
                survivors += this.survival[n - 1] * cohorts[n - 1];
            }
            next[i] = survivors;
        }
    }

    /**
     * Estimates the dominant eigenvalue (asymptotic growth rate) by power iteration.
     *
     * @return growth rate ({@code >= 0}); zero when the population dies out
     */
    public double growthRate() {
        int n = this.fertility.length;
        double[] vector = new double[n];
        double[] next = new double[n];
        Arrays.fill(vector, 1.0);
        double vectorSum = n;
        double lambda = 0.0;
        for (int iteration = 0; iteration < POWER_ITERATIONS; iteration++) {
            this.projectInto(vector, next);
            double nextSum = sum(next);
            if (nextSum <= 0.0) {
                return 0.0;
            }
            double nextLambda = nextSum / vectorSum;
            for (int i = 0; i < n; i++) {
                next[i] /= nextSum;
            }
            vectorSum = 1.0;
            double[] tmp = vector;
            vector = next;
            next = tmp;
            if (Math.abs(nextLambda - lambda) < CONVERGENCE_EPSILON) {
                return nextLambda;
            }
            lambda = nextLambda;
        }
        return lambda;
    }

    /**
     * Returns the stable cohort distribution (dominant eigenvector, normalised to sum 1).
     *
     * @return stable distribution; all zeros when the population dies out
     */
    public double[] stableDistribution() {
        int n = this.fertility.length;
        double[] vector = new double[n];
        double[] next = new double[n];
        Arrays.fill(vector, 1.0 / n);
        for (int iteration = 0; iteration < POWER_ITERATIONS; iteration++) {
            this.projectInto(vector, next);
            double nextSum = sum(next);
            if (nextSum <= 0.0) {
                return new double[n];
            }
            double maxDelta = 0.0;
            for (int i = 0; i < n; i++) {
                double normalized = next[i] / nextSum;
                maxDelta = Math.max(maxDelta, Math.abs(normalized - vector[i]));
                next[i] = normalized;
            }
            double[] tmp = vector;
            vector = next;
            next = tmp;
            if (maxDelta < CONVERGENCE_EPSILON) {
                return vector;
            }
        }
        return vector;
    }

    /** @return copy of the fertility vector */
    public double[] fertility() {
        return this.fertility.clone();
    }

    /** @return copy of the survival vector */
    public double[] survival() {
        return this.survival.clone();
    }

    private static double sum(double[] values) {
        double total = 0.0;
        for (double value : values) {
            total += value;
        }
        return total;
    }
}
