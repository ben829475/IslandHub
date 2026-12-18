package dev.ben.island;

public final class RingGeometryTest {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Ring geometry #" + checks);
        checks++;
    }
    private static boolean close(double a, double b) { return Math.abs(a - b) < 0.001; }

    public static void main(String[] args) {
        check(RingGeometry.DOTS == 5);
        check(RingGeometry.START > 90 && RingGeometry.START < 180);
        check(close(RingGeometry.START + RingGeometry.sweep(50), 270));
        check(close(RingGeometry.START + RingGeometry.sweep(100), 540 - RingGeometry.START));
        check(RingGeometry.sweep(-1) == 0 && RingGeometry.sweep(0) == 0);
        check(RingGeometry.sweep(101) == RingGeometry.SWEEP);
        for (int level = 1; level <= 100; level++) {
            check(RingGeometry.sweep(level) > RingGeometry.sweep(level - 1));
        }
        check(RingGeometry.litDots(0) == 0);
        check(RingGeometry.litDots(4) == RingGeometry.DOTS);
        for (int signal = 1; signal <= 4; signal++) {
            check(RingGeometry.litDots(signal) > RingGeometry.litDots(signal - 1));
        }
        double r = RingGeometry.RADIUS, c = RingGeometry.CENTER;
        check(r + Math.max(RingGeometry.DOT_RADIUS, RingGeometry.STROKE / 2f) <= c);
        double start = Math.toRadians(RingGeometry.START);
        double prevX = r * Math.cos(start), prevY = r * Math.sin(start);
        for (int i = 0; i < RingGeometry.DOTS; i++) {
            double x = RingGeometry.dotX(i) - c, y = RingGeometry.dotY(i) - c;
            int mirror = RingGeometry.DOTS - 1 - i;
            check(close(Math.hypot(x, y), r));
            check(y > 0 && x > prevX);
            check(close(-x, RingGeometry.dotX(mirror) - c));
            check(close(y, RingGeometry.dotY(mirror) - c));
            check(Math.hypot(x - prevX, y - prevY) > 2 * RingGeometry.DOT_RADIUS);
            prevX = x;
            prevY = y;
        }
        System.out.println("Battery and signal geometry: " + checks + " checks passed");
    }
}
