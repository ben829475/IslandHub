package dev.ben.island;

import java.time.ZoneId;
import static dev.ben.island.IslandRotation.*;

public final class IslandRotationTest {
    private static int count;
    private static void expect(boolean condition) {
        if(!condition) throw new AssertionError("rotation check " + count);
        count++;
    }
    public static void main(String[] args) {
        ZoneId zone=ZoneId.of("UTC");
        for(int mask=0;mask<16;mask++) {
            boolean t=(mask&1)!=0, s=(mask&2)!=0, d=(mask&4)!=0, w=(mask&8)!=0;
            IslandClock c=new IslandClock(t,s,d,w,"",0,null);
            IslandClock.Reading r=c.at(1000,zone);
            String text=r.left + " " +r.right;
            expect(text.contains(":")==t);
            expect(text.contains("00:00:01")==(t && s));
            expect(text.contains("01/01")==d);
            expect(text.contains("周四")==w);
            expect((r.nextMs==1000)==(t&&s));
        }
        expect(card(EMPTY,false,false,false)==EMPTY);
        expect(card(MUSIC,true,true,true)==NOTICE);
        expect(card(MUSIC,true,true,false)==MUSIC);
        expect(card(ACTIVITY,true,true,false)==ACTIVITY);
        expect(card(CLOCK,true,true,false)==CLOCK);
        expect(card(CLOCK,false,false,false)==CLOCK);
        expect(card(ACTIVITY,true,false,false)==EMPTY);
        // A tap is contextual. Pulling from any page is a shortcut to playback
        // or the active task, including while the clock or a banner is showing.
        for(int page:new int[]{EMPTY,CLOCK,MUSIC,ACTIVITY,NOTICE}) {
            for(boolean notice:new boolean[]{false,true}) {
                expect(pull(page,true,true,notice)==MUSIC);
                expect(pull(page,true,false,notice)==MUSIC);
                expect(pull(page,false,true,notice)==ACTIVITY);
                expect(pull(page,false,false,notice)==card(page,false,false,notice));
            }
        }
        expect(downward(0,24,24));
        expect(downward(-10,30,24));
        expect(!downward(0,23,24));
        expect(!downward(0,-50,24));
        expect(!downward(40,32,24));
        expect(!downward(-40,32,24));
        for(int saved:new int[]{-1,0,3,5,8,10,12,Integer.MAX_VALUE}) {
            expect(interval(saved)==10);
            IslandRotation migrated=new IslandRotation();
            expect(migrated.select(0,saved,true,true,true,0,false,false)==MUSIC);
            expect(migrated.delay(0)==10000);
        }
        for(int cycle:new int[]{10,60,300}) {
            expect(interval(cycle)==cycle);
            timeline(cycle);
            for(boolean music:new boolean[]{false,true})
                for(boolean clock:new boolean[]{false,true})
                    for(int tasks=0;tasks<=3;tasks++)roundTrip(cycle,music,clock,tasks);
        }
        singlePage();
        activityChanges();
        interruptions();
        fixedPrimary();
        switching();
        changeInterval();
        pressAndEvents();
        System.out.println("Rotation + toggles: "+count+" checks passed");
    }

    private static void timeline(int cycle) {
        long ms=cycle*1000L;
        IslandRotation rot=new IslandRotation();
        expect(rot.select(0,cycle,true,true,false,0,false,false)==CLOCK);
        expect(rot.delay(0)==Long.MAX_VALUE);
        expect(rot.select(1,cycle,true,true,true,0,false,false)==MUSIC);
        // Clock ticks and metadata refreshes must not shorten or restart a slot.
        for(int i=1;i<=cycle;i++) {
            long now=1000L*i;
            expect(rot.select(now,cycle,true,true,true,0,false,false)==MUSIC);
            expect(rot.delay(now)==ms+1-now);
        }
        expect(rot.select(ms+1,cycle,true,true,true,0,false,false)==CLOCK);
        expect(rot.delay(ms+1)==4000);
        expect(rot.select(ms+4000,cycle,true,true,true,0,false,false)==CLOCK);
        expect(rot.select(ms+4001,cycle,true,true,true,0,false,false)==MUSIC);
        expect(rot.delay(ms+4001)==ms);
    }

    // Check two full passes. Each secondary slot must be followed by the
    // full main interval, including when only different ACTIVITY keys change.
    private static void roundTrip(int cycle,boolean music,boolean clock,int tasks) {
        int firstSecondary=music?0:1;
        int secondaryCount=tasks-firstSecondary+(clock?1:0);
        if(secondaryCount<=0)return;
        int main=music?MUSIC:ACTIVITY;
        long ms=cycle*1000L, now=123;
        IslandRotation rot=new IslandRotation();
        expect(rot.select(now,cycle,true,clock,music,tasks,false,false)==main);
        for(int turn=0;turn<secondaryCount*2;turn++) {
            int slot=turn%secondaryCount;
            int secondary=clock && slot==0 ? CLOCK : ACTIVITY;
            int index=firstSecondary+slot-(clock?1:0);
            if(main==ACTIVITY)expect(rot.activityIndex()==0);
            int turns=rot.turns();
            expect(rot.delay(now)==ms);
            expect(rot.select(now+ms-1,cycle,true,clock,music,tasks,false,false)==main);
            expect(rot.turns()==turns && rot.delay(now+ms-1)==1);
            now+=ms;
            expect(rot.select(now,cycle,true,clock,music,tasks,false,false)==secondary);
            if(secondary==ACTIVITY)expect(rot.activityIndex()==index);
            expect(rot.turns()==turns+1 && rot.delay(now)==4000);
            expect(rot.select(now+3999,cycle,true,clock,music,tasks,false,false)==secondary);
            expect(rot.delay(now+3999)==1);
            now+=4000;
            expect(rot.select(now,cycle,true,clock,music,tasks,false,false)==main);
            expect(rot.turns()==turns+2);
        }
    }

    private static void singlePage() {
        for(int page:new int[]{EMPTY,CLOCK,MUSIC,ACTIVITY}) {
            IslandRotation rot=new IslandRotation();
            boolean clock=page==CLOCK, music=page==MUSIC;
            int activities=page==ACTIVITY?1:0;
            expect(rot.select(0,10,true,clock,music,activities,false,false)==page);
            int turns=rot.turns();
            rot.keep(1,650);
            for(int i=1;i<=120;i++) {
                long now=i*60000L;
                expect(rot.select(now,10,true,clock,music,activities,false,false)==page);
                expect(rot.turns()==turns);
                expect(rot.delay(now)==Long.MAX_VALUE);
            }
        }
    }

    private static void activityChanges() {
        IslandRotation rot=new IslandRotation();
        expect(rot.select(0,10,true,false,false,1,false,false)==ACTIVITY);
        expect(rot.delay(0)==Long.MAX_VALUE);
        expect(rot.select(5,10,true,false,false,3,false,false)==ACTIVITY);
        expect(rot.delay(5)==10000 && rot.activityIndex()==0);
        expect(rot.select(10005,10,true,false,false,3,false,false)==ACTIVITY);
        expect(rot.activityIndex()==1);
        // Removing an item invalidates the displayed secondary index.
        expect(rot.select(10006,10,true,false,false,2,false,false)==ACTIVITY);
        expect(rot.activityIndex()==0 && rot.delay(10006)==10000);
        expect(rot.select(10007,10,true,false,false,1,false,false)==ACTIVITY);
        expect(rot.delay(10007)==Long.MAX_VALUE);
        expect(rot.select(10008,10,true,false,false,0,false,false)==EMPTY);
        expect(rot.delay(10008)==Long.MAX_VALUE);
        // Playback starting, pausing, resuming and finally stopping.
        expect(rot.select(10009,10,true,true,false,1,false,false)==ACTIVITY);
        expect(rot.select(10010,10,true,true,true,1,false,false)==MUSIC);
        expect(rot.delay(10010)==10000);
        expect(rot.select(20010,10,true,true,true,1,false,false)==CLOCK);
        expect(rot.select(20011,10,true,true,false,1,false,false)==ACTIVITY);
        expect(rot.delay(20011)==10000 && rot.activityIndex()==0);
        expect(rot.select(20012,10,true,true,true,1,false,false)==MUSIC);
        expect(rot.select(20013,10,true,true,true,0,false,false)==MUSIC);
        expect(rot.delay(20013)==10000);
        expect(rot.select(20014,10,true,true,false,0,false,false)==CLOCK);
        expect(rot.delay(20014)==Long.MAX_VALUE);
        // A removal and a new posting in one UI frame can leave the count unchanged.
        expect(rot.select(20015,10,true,false,false,2,false,false)==ACTIVITY);
        expect(rot.select(30015,10,true,false,false,2,false,false)==ACTIVITY);
        expect(rot.activityIndex()==1);
        rot.prefer(ACTIVITY);
        expect(rot.select(30016,10,true,false,false,2,false,false)==ACTIVITY);
        expect(rot.activityIndex()==0 && rot.delay(30016)==10000);
    }

    private static void interruptions() {
        IslandRotation rot=new IslandRotation();
        expect(rot.select(0,60,true,true,true,2,false,false)==MUSIC);
        expect(rot.select(60000,60,true,true,true,2,false,false)==CLOCK);
        expect(rot.select(60500,60,true,true,true,2,true,true)==NOTICE);
        expect(rot.delay(60500)==Long.MAX_VALUE);
        expect(rot.select(65500,60,true,true,true,2,false,true)==CLOCK);
        expect(rot.delay(65500)==Long.MAX_VALUE);
        expect(rot.select(70500,60,true,true,true,2,false,false)==MUSIC);
        expect(rot.delay(70500)==60000);
        // Pick the live source after the interruption, not what it interrupted.
        expect(rot.select(70501,60,true,true,true,2,true,false)==NOTICE);
        expect(rot.select(70502,60,true,true,false,1,true,false)==NOTICE);
        expect(rot.select(75501,60,true,true,false,1,false,false)==ACTIVITY);
        expect(rot.activityIndex()==0 && rot.delay(75501)==60000);
        expect(rot.select(75502,60,true,true,false,1,true,false)==NOTICE);
        expect(rot.select(80502,60,true,true,false,0,false,false)==CLOCK);
        expect(rot.delay(80502)==Long.MAX_VALUE);
    }

    private static void fixedPrimary() {
        for(int seconds:new int[]{10,60,300}) {
            for(boolean clock:new boolean[]{true,false}) {
                for(boolean music:new boolean[]{true,false}) {
                    for(int tasks=0;tasks<=3;tasks++) {
                        IslandRotation rot=new IslandRotation();
                        int expected=music?MUSIC:tasks>0?ACTIVITY:clock?CLOCK:EMPTY;
                        expect(rot.select(0,seconds,false,clock,music,tasks,false,false)==expected);
                        int turns=rot.turns();
                        rot.keep(1,650);
                        for(long now:new long[]{1,10000,60000,300000,86400000}) {
                            expect(rot.select(now,seconds,false,clock,music,tasks,false,false)==expected);
                            expect(rot.activityIndex()==0 && rot.turns()==turns);
                            expect(rot.delay(now)==Long.MAX_VALUE);
                        }
                    }
                }
            }
        }
        IslandRotation rot=new IslandRotation();
        // Incoming notifications and reminders take priority, then the current
        // primary wins even if the active session changed while interrupted.
        expect(rot.select(0,10,false,true,false,0,false,false)==CLOCK);
        expect(rot.select(10,10,false,true,false,2,false,false)==ACTIVITY);
        int turns=rot.turns();
        rot.prefer(ACTIVITY);
        expect(rot.select(11,10,false,true,false,2,false,false)==ACTIVITY);
        expect(rot.activityIndex()==0 && rot.turns()==turns+1);
        expect(rot.select(20,10,false,true,true,2,false,false)==MUSIC);
        expect(rot.select(30,10,false,true,true,2,true,true)==NOTICE);
        expect(rot.select(31,10,false,true,false,1,true,true)==NOTICE);
        expect(rot.select(5030,10,false,true,false,1,false,true)==CLOCK);
        expect(rot.select(10030,10,false,true,false,1,false,false)==ACTIVITY);
        expect(rot.select(10040,10,false,true,true,1,false,false)==MUSIC);
        rot.resume();
        expect(rot.select(10050,10,false,true,true,2,false,false)==MUSIC);
        expect(rot.select(10060,10,false,true,false,0,false,false)==CLOCK);
        expect(rot.delay(10060)==Long.MAX_VALUE);
    }

    private static void switching() {
        IslandRotation rot=new IslandRotation();
        expect(rot.select(0,60,true,true,true,2,false,false)==MUSIC);
        rot.prefer(ACTIVITY);
        expect(rot.select(1,60,true,true,true,2,true,false)==NOTICE);
        expect(rot.select(2,60,false,true,true,2,true,false)==NOTICE);
        expect(rot.delay(2)==Long.MAX_VALUE);
        expect(rot.select(5001,60,false,true,true,2,false,false)==MUSIC);
        int turns=rot.turns();
        expect(rot.select(120000,60,false,true,true,2,false,false)==MUSIC);
        expect(rot.turns()==turns && rot.delay(120000)==Long.MAX_VALUE);
        expect(rot.select(120001,60,false,false,true,2,false,false)==MUSIC);
        expect(rot.select(120002,60,false,false,true,2,false,true)==CLOCK);
        expect(rot.select(120003,60,false,false,true,2,true,true)==NOTICE);
        expect(rot.select(125003,60,false,false,true,2,false,false)==MUSIC);
        // Turning rotation back on must not replay a focus request from before the switch.
        expect(rot.select(125004,60,true,true,true,2,false,false)==MUSIC);
        expect(rot.delay(125004)==60000);
        expect(rot.select(125005,60,false,true,true,2,false,false)==MUSIC);
        expect(rot.delay(125005)==Long.MAX_VALUE);
        // The explicit clock-only setting supplies no music or persistent entries.
        expect(rot.select(125006,60,false,true,false,0,true,false)==NOTICE);
        expect(rot.select(130006,60,false,true,false,0,false,false)==CLOCK);
        expect(rot.delay(130006)==Long.MAX_VALUE);
        // Disabling rotation during a secondary visit must immediately return
        // to the newest activity and disarm all timers, even on the same page type.
        expect(rot.select(130007,10,true,false,false,3,false,false)==ACTIVITY);
        expect(rot.select(140007,10,true,false,false,3,false,false)==ACTIVITY);
        expect(rot.activityIndex()==1 && rot.delay(140007)==4000);
        turns=rot.turns();
        expect(rot.select(140008,10,false,false,false,3,false,false)==ACTIVITY);
        expect(rot.activityIndex()==0 && rot.turns()==turns+1);
        expect(rot.delay(140008)==Long.MAX_VALUE);
        expect(rot.select(150008,10,true,false,false,3,false,false)==ACTIVITY);
        expect(rot.delay(150008)==10000);
        expect(rot.select(160008,10,true,false,false,3,false,false)==ACTIVITY);
        expect(rot.activityIndex()==1);
        expect(rot.select(160009,10,true,true,true,3,false,false)==MUSIC);
        expect(rot.select(170009,10,true,true,true,3,false,false)==CLOCK);
        expect(rot.select(170010,10,false,true,true,3,false,false)==MUSIC);
        expect(rot.delay(170010)==Long.MAX_VALUE);
    }

    private static void changeInterval() {
        IslandRotation rot=new IslandRotation();
        expect(rot.select(0,10,true,true,true,0,false,false)==MUSIC);
        expect(rot.select(9999,300,true,true,true,0,false,false)==MUSIC);
        expect(rot.delay(9999)==300000);
        expect(rot.select(309998,300,true,true,true,0,false,false)==MUSIC);
        expect(rot.select(309999,300,true,true,true,0,false,false)==CLOCK);
        expect(rot.select(313999,300,true,true,true,0,false,false)==MUSIC);
        expect(rot.select(314000,60,true,true,true,0,false,false)==MUSIC);
        expect(rot.delay(314000)==60000);
        expect(rot.select(374000,60,true,true,true,0,false,false)==CLOCK);
    }

    private static void pressAndEvents() {
        IslandRotation press=new IslandRotation();
        expect(press.select(0,10,true,true,true,0,false,false)==MUSIC);
        press.keep(9950,650);
        expect(press.select(10599,10,true,true,true,0,false,false)==MUSIC);
        expect(press.select(10600,10,true,true,true,0,false,false)==CLOCK);
        press.keep(14550,650);
        expect(press.select(14740,10,true,true,true,0,false,false)==CLOCK);
        expect(press.select(14770,10,true,true,true,0,true,false)==NOTICE);
        IslandRotation event=new IslandRotation();
        expect(event.select(0,10,true,true,true,1,false,false)==MUSIC);
        expect(event.select(10000,10,true,true,true,1,false,false)==CLOCK);
        event.prefer(ACTIVITY);
        expect(event.select(10200,10,true,true,true,2,false,false)==MUSIC);
        expect(event.delay(10200)==10000);
        int turns=event.turns();
        for(int i=1;i<4500;i+=150) {
            expect(event.select(10200+i,10,true,true,true,2,false,false)==MUSIC && event.turns()==turns);
            expect(event.delay(10200+i)==10000-i);
        }
        event.prefer(ACTIVITY);
        expect(event.select(14900,10,true,true,true,3,true,false)==NOTICE);
        expect(event.select(19900,10,true,true,true,3,false,false)==MUSIC);
        expect(event.select(29900,10,true,true,true,3,false,false)==CLOCK);
        event.resume();
        expect(event.select(30000,10,true,true,true,3,false,false)==MUSIC);
        expect(event.delay(30000)==10000);
    }
}
