package dev.ben.island;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Plain-JVM tests with no Android or test library dependencies. */
public final class IslandClockTest {
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final long NOW = Instant.parse("2026-12-13T15:59:59.250Z").toEpochMilli();
    private static int checks;

    private static void check(boolean value, String note) {
        ++checks;
        if (!value) throw new AssertionError(note);
    }

    public static void main(String[] args) {
        IslandClock clock = new IslandClock(true, "", 0L, null);
        IslandClock.Reading at = clock.at(NOW, SHANGHAI);
        check(at.mode == IslandClock.TIME && at.left.equals("23:59:59"), "local time");
        check(at.right.equals("12/13 周日"), "local date");
        check(at.nextMs == 750L, "next second");
        check(clock.nextDelay(NOW,at,true)==750L,"visible clock ticks");
        check(clock.nextDelay(NOW,at,false)==Long.MAX_VALUE,"hidden clock has no second ticks");
        IslandClock dateOnly=new IslandClock(false,false,true,true,"",0,null);
        check(dateOnly.nextDelay(NOW,dateOnly.at(NOW,SHANGHAI),true)==Long.MAX_VALUE,"static date");
        check(clock.at(NOW + 750L, SHANGHAI).right.equals("12/14 周一"), "day rollover");
        check(clock.at(NOW, ZoneId.of("UTC")).left.equals("15:59:59"), "zone change");

        long midnight = NOW + 750L;
        Set<String> daily = new HashSet<>(Arrays.asList("bad", "00:00|早睡|关灯", "00:01|  "));
        IslandClock banner = new IslandClock(false, " 晚安 ", 0L, daily);
        check(banner.nextDelay(NOW,banner.at(NOW,SHANGHAI),false)==750L,"hidden reminder wakes on minute");
        check(banner.at(NOW, SHANGHAI).right.equals("晚安"), "normal banner");
        at = banner.at(midnight, SHANGHAI);
        check(at.left.equals("00:00") && at.nextMs == 60_000L, "minute tick with seconds off");
        check(at.banner == IslandClock.REMINDER && at.right.equals("早睡|关灯"), "reminder overrides slogan");
        check(banner.at(midnight + 59_999L, SHANGHAI).nextMs == 1L, "last millisecond");
        check(banner.at(midnight + 60_000L, SHANGHAI).banner == IslandClock.SLOGAN, "minute ended");
        check(banner.at(midnight + 86_400_000L, SHANGHAI).banner == IslandClock.REMINDER, "repeats daily");

        long end = midnight + 5_155L;
        IslandClock timer = new IslandClock(false, "休息", end, daily);
        at = timer.at(midnight, SHANGHAI);
        check(at.mode == IslandClock.TIMER && at.left.equals("00:06"), "round up");
        check(timer.nextDelay(midnight,at,false)==5155L,"hidden timer only wakes for deadline");
        check(timer.nextDelay(midnight,at,true)==155L,"visible countdown ticks");
        check(at.nextMs == 155L && at.banner == IslandClock.REMINDER, "deadline tick and reminder");
        check(timer.at(end - 3_600_000L, SHANGHAI).left.equals("01:00:00"), "hours");
        check(timer.at(end - 360_000_000L, SHANGHAI).left.equals("4天04:00"), "long timer");
        check(timer.at(end - 1L, SHANGHAI).left.equals("00:01"), "never early");
        at = timer.at(end, SHANGHAI);
        check(at.mode == IslandClock.FINISHED && at.right.equals("时间到"), "alert wins");
        check(at.nextMs == 10_000L && timer.at(end + 9_999L, SHANGHAI).nextMs == 1L, "alert duration");
        at = timer.at(end + 10_000L, SHANGHAI);
        check(at.mode == IslandClock.TIME && at.banner == IslandClock.REMINDER, "resume reminder");
        at = timer.at(end + 120_000L, SHANGHAI);
        check(at.mode == IslandClock.TIME && at.right.equals("休息"), "wake after expiry");
        System.out.println("IslandClock passed " + checks + " checks.");
    }
}
