package dev.ben.island;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Android-independent display state. Always recompute from wall time after waking. */
final class IslandClock {
    static final int TIME = 0, TIMER = 1, FINISHED = 2;
    static final int DATE = 0, SLOGAN = 1, REMINDER = 2, ALERT = 3;
    private static final String WEEK = "一二三四五六日";
    private static final long ALERT_MS = 10_000L;

    static final class Reading {
        final int mode, banner;
        final String left, right;
        final long nextMs;

        Reading(int mode, String left, int banner, String right, long nextMs) {
            this.mode = mode;
            this.left = left;
            this.banner = banner;
            this.right = right;
            this.nextMs = nextMs;
        }
    }

    private final boolean seconds, time, dateVisible, week;
    private final String slogan;
    private final long deadline;
    private final Map<String, String> daily = new HashMap<>();

    IslandClock(boolean seconds, String slogan, long deadline, Set<String> entries) {
        this(true, seconds, true, true, slogan, deadline, entries);
    }

    IslandClock(boolean time, boolean seconds, boolean date, boolean week,
                String slogan, long deadline, Set<String> entries) {
        this.time = time;
        this.dateVisible = date;
        this.week = week;
        this.seconds = seconds;
        this.slogan = clean(slogan);
        this.deadline = deadline;
        if (entries != null) {
            for (String entry : entries) {
                if (entry == null || entry.indexOf('|') != 5) continue;
                String message = clean(entry.substring(6));
                if (!message.isEmpty()) daily.put(entry.substring(0, 5), message);
            }
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static String two(long number) {
        return number < 10 ? "0" + number : Long.toString(number);
    }

    private static String countdown(long secondsLeft) {
        long hours = secondsLeft / 3600;
        String minutes = two(secondsLeft / 60 % 60);
        if (hours > 99) return hours / 24 + "天" + two(hours % 24) + ":" + minutes;
        return (hours > 0 ? two(hours) + ":" : "") + minutes + ":" + two(secondsLeft % 60);
    }

    // A hidden clock doesn't need second/minute redraws. Still interrupt for the
    // countdown deadline and scheduled reminders, even during a five-minute slot.
    long nextDelay(long now, Reading value, boolean visible) {
        // IslandView also receives date, time and timezone changes.
        if(value.mode==TIME && !time && daily.isEmpty())return Long.MAX_VALUE;
        if(visible || value.mode==FINISHED)return value.nextMs;
        long delay=deadline>now ? deadline-now : Long.MAX_VALUE;
        if(!daily.isEmpty())delay=Math.min(delay,60_000L-Math.floorMod(now,60_000L));
        return delay;
    }

    Reading at(long now, ZoneId zone) {
        if (deadline > 0 && now >= deadline && now - deadline < ALERT_MS) {
            return new Reading(FINISHED, "00:00", ALERT, "时间到", ALERT_MS - (now - deadline));
        }
        ZonedDateTime local = Instant.ofEpochMilli(now).atZone(zone);
        String minute = two(local.getHour()) + ":" + two(local.getMinute());
        long delay = 60_000 - local.getSecond() * 1000 - local.getNano() / 1_000_000;
        int mode = TIME;
        String left = time ? minute : "";
        if (deadline > 0 && deadline > now) {
            mode = TIMER;
            // Round up so the display never reaches 00:00 before the actual deadline.
            long remaining = deadline - now;
            left = countdown(1 + (remaining - 1) / 1000);
            delay = Math.min(delay, 1 + (remaining - 1) % 1000);
        } else if (time && seconds) {
            left += ":" + two(local.getSecond());
            delay = 1000 - local.getNano() / 1_000_000;
        }
        String reminder = daily.get(minute);
        if (reminder != null) return new Reading(mode, left, REMINDER, reminder, delay);
        if (!slogan.isEmpty()) return new Reading(mode, left, SLOGAN, slogan, delay);
        String date = dateVisible ? two(local.getMonthValue()) + "/" + two(local.getDayOfMonth()) : "";
        String day = week ? "周" + WEEK.charAt(local.getDayOfWeek().getValue() - 1) : "";
        if(left.isEmpty() && !date.isEmpty() && !day.isEmpty()) {
            return new Reading(mode,date,DATE,day,delay);
        }
        if(!day.isEmpty()) date += (date.isEmpty() ? "" : " ") + day;
        return new Reading(mode, left, DATE, date, delay);
    }
}
