package dev.ben.island;

/** The same primary content in both modes. Only automatic mode visits secondary pages. */
final class IslandRotation {
    static final int EMPTY=0, CLOCK=1, MUSIC=2, ACTIVITY=4, NOTICE=8;
    private static final int PEEK_MS=4000;
    static int card(int page, boolean music, boolean activity, boolean notice) {
        if (notice) return NOTICE;
        if (page==ACTIVITY && activity) return ACTIVITY;
        if (page==MUSIC && music) return MUSIC;
        if (page==CLOCK) return CLOCK;
        return EMPTY;
    }
    static int pull(int page,boolean activeMusic,boolean activity,boolean notice) {
        if(activeMusic)return MUSIC;
        if(activity)return ACTIVITY;
        return card(page,false,false,notice);
    }
    static boolean downward(float dx,float dy,float threshold) {
        return dy>=threshold && dy>1.35f*Math.abs(dx);
    }
    static int interval(int seconds) {
        return seconds==60 || seconds==300 ? seconds : 10;
    }

    private int active, turns, primary, count, currentIndex, nextSecondary, intervalSeconds;
    private boolean rotating, withClock, visiting, interrupted, newActivity;
    private long until;
    void prefer(int kind) { if(kind==ACTIVITY)newActivity=true; }
    int activityIndex(){return currentIndex;}
    int turns(){return turns;}
    void resume(){interrupted=true;until=0;}

    int select(long now, int seconds, boolean enabled, boolean clock, boolean music, int activities,
               boolean notice, boolean clockAlert) {
        int main=music?MUSIC:activities>0?ACTIVITY:clock?CLOCK:EMPTY;
        boolean changed=rotating!=enabled || main!=primary || activities!=count || clock!=withClock || newActivity;
        if(changed)nextSecondary=0;
        rotating=enabled;
        primary=main;
        count=activities;
        withClock=clock;
        newActivity=false;
        if(notice || clockAlert) {
            interrupted=true;
            until=0;
            active=notice?NOTICE:CLOCK;
            return active;
        }
        int interval=interval(seconds);
        boolean adjusted=intervalSeconds!=interval;
        intervalSeconds=interval;
        long period=interval*1000L;
        boolean showClock=clock && main!=CLOCK;
        int firstActivity=main==ACTIVITY?1:0;
        // Switching off during a visit also resets the activity cursor to the newest item.
        int secondaryCount=rotating ? (showClock?1:0)+activities-firstActivity : 0;
        if(changed || interrupted || (visiting && (adjusted || now>=until))) {
            visiting=interrupted=false;
            currentIndex=0;
            active=main;
            until=secondaryCount>0?now+period:0;
            turns++;
        } else if(secondaryCount==0) {
            until=0;
        } else if(adjusted || until==0) {
            until=now+period;
        } else if(now>=until) {
            int index=nextSecondary;
            nextSecondary=(index+1)%secondaryCount;
            if(showClock && index==0) {
                active=CLOCK;
            } else {
                active=ACTIVITY;
                currentIndex=firstActivity+index-(showClock?1:0);
            }
            visiting=true;
            until=now+PEEK_MS;
            turns++;
        }
        return active;
    }
    long delay(long now) {
        return until==0 ? Long.MAX_VALUE : Math.max(1,until-now);
    }
    void keep(long now,int ms) {
        if(active!=EMPTY && active!=NOTICE && until!=0) until=Math.max(until,now+ms);
    }
}
