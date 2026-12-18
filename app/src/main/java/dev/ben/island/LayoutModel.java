package dev.ben.island;

/** Coordinates and movement are in physical pixels. The origin is never adjusted by a timer. */
final class LayoutModel {
    static final long STEP_MS = 60000;
    private static final int[][] PATH = {
        {0, 0}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1},
        {1, 0}, {1, 1}, {0, 1}, {-1, 1}
    };
    static final class Position {
        final int x, y;
        Position(int x, int y) { this.x = x; this.y = y; }
    }
    private boolean active;
    private int step;
    boolean setMotion(boolean on) {
        if (on == active) return false;
        active = on;
        step = 0;
        return true;
    }
    boolean moving() { return active; }
    void tick() { if (active) step = (step + 1) % PATH.length; }
    int dx() {return PATH[step][0];}
    int dy() {return PATH[step][1];}
    static int limit(int v, int max) { return Math.max(0, Math.min(v, max)); }
    // Trim only the left wing. The camera and the right edge stay put on every page.
    static int leftTrim(int w,int h,boolean compact) { return compact ? Math.max(0,(w-h)/2) : 0; }
    static int top(int preferred,int bar,int gap,int bottom,boolean below) {
        return limit(below ? Math.max(preferred,bar+gap) : preferred,bottom);
    }
    // Never move the top edge. Without a top layer or handle, keep a visible lower
    // edge to tap where the system status bar can no longer intercept touches.
    static int touchHeight(int height,int top,int bar,boolean elevated,boolean grip,int reach) {
        return elevated || grip || top>=bar ? height : Math.max(height,bar-top+reach);
    }
    static boolean needGrip(boolean interactive, boolean elevated, boolean grip,
                            int bottom, int bar, int minTouch) {
        return interactive && !elevated && grip && bottom < bar+minTouch;
    }
    static boolean visible(boolean immersive,boolean hideInFullscreen) {
        return !immersive || !hideInFullscreen;
    }
    Position position(int width, int height, int size, boolean left, int margin, int top) {
        int x = left ? margin : width - size - margin;
        return new Position(limit(x + PATH[step][0], width - size),
                limit(top + PATH[step][1], height - size));
    }
    static boolean shouldRun(boolean allowed, boolean island, boolean icon) {
        return allowed && (island || icon);
    }
}
