package dev.ben.island;

/** In a 100-unit square, all five dots sit on the battery stroke's centerline. */
final class RingGeometry {
    static final float CENTER = 50f;
    static final float RADIUS = 44.5f;
    static final float STROKE = 8.5f;
    static final float DOT_RADIUS = 4.6f;
    static final int DOTS = 5;
    private static final float GAP = 120f;
    private static final float STEP = GAP / (DOTS + 1);
    // Canvas angles increase clockwise. Start near 8 o'clock and end near 4.
    static final float START = 90f + GAP / 2f;
    static final float SWEEP = 360f - GAP;
    private static final float[] x = new float[DOTS];
    private static final float[] y = new float[DOTS];
    static {
        for (int i = 0; i < DOTS; i++) {
            double radians = Math.toRadians(START - (i + 1) * STEP);
            x[i] = CENTER + RADIUS * (float) Math.cos(radians);
            y[i] = CENTER + RADIUS * (float) Math.sin(radians);
        }
    }
    private RingGeometry() {}

    static float dotX(int i) { return x[i]; }
    static float dotY(int i) { return y[i]; }
    static float sweep(int percent) {
        return SWEEP * Math.max(0, Math.min(percent, 100)) / 100f;
    }
    static int litDots(int level) {
        // Android reports 0..4. Map that to the nearest of five visible dots.
        return Math.round(Math.max(0, Math.min(4, level)) * DOTS / 4f);
    }
}
