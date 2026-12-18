package dev.ben.island;

/** Main-thread retry budget. No timers on a healthy window. */
final class OverlayRecovery {
    private static final long STABLE_MS=20_000;
    private final long[] delays;
    private int attempts;
    private long healthySince=-1;
    private boolean waiting;

    OverlayRecovery(long... delays) {this.delays=delays;}
    boolean waiting() {return waiting;}
    void reset() {
        attempts=0;
        healthySince=-1;
        waiting=false;
    }
    void beginAttempt() {waiting=false;}
    void success(long uptime) {
        // Do not immediately reset the budget. Some hosts accept the window
        // and detach it on the next frame. Count that as the same failure.
        if(!waiting && healthySince<0) healthySince=uptime;
    }
    long failed(long uptime) {
        if(waiting)return -1;
        if(healthySince>=0 && uptime-healthySince>=STABLE_MS)attempts=0;
        healthySince=-1;
        waiting=true;
        // After exhaustion only an explicit lifecycle event can restart work.
        return attempts<delays.length?delays[attempts++]:-1;
    }
}
