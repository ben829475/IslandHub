package dev.ben.island;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PanelPolicy {
    static boolean requested(boolean music, boolean alerts, boolean overlay, boolean listener) {
        return (music || alerts) && overlay && listener;
    }
    static boolean showText(boolean details, boolean secret) {
        return details && !secret;
    }
    static boolean freshMessage(boolean chat,boolean details,boolean unchanged,long prior,long posted) {
        return chat && (details ? !unchanged : posted>prior);
    }
    static boolean playbackChannel(Object selectedToken,Object notificationToken,boolean transport) {
        return notificationToken!=null ? notificationToken.equals(selectedToken) : transport;
    }
    static boolean allowNotification(boolean interruptible, boolean silent, boolean persistent,
            boolean includeSilent, boolean includePersistent) {
        return interruptible && (!silent || includeSilent) && (!persistent || includePersistent);
    }
    static boolean sourceAllowed(String source, String self, boolean sameUser, Set<String> excluded) {
        return sameUser && source!=null && !source.equals(self) && !excluded.contains(source);
    }

    // Restrict text-only progress to transfers. Discounts, power and weather reports
    // routinely contain a percent sign and should remain short notifications.
    private static final Pattern PERCENT = Pattern.compile(
            "(?<![0-9.,+\\-])([0-9]{1,3}(?:[.][0-9]{1,2})?)[ \\u00a0\\u3000]*[%％]");
    private static final Pattern TRANSFER = Pattern.compile(
            "上传|下载|传输|拷贝|复制中|解压|安装中|接收文件|发送文件|备份中|正在备份|同步中|正在同步|"
            +"\\b(?:download(?:ing|ed)?|upload(?:ing|ed)?|transfer(?:ring)?|copying|extracting|installing|syncing|backing up)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NON_TRANSFER = Pattern.compile(
            "电池|电量|充电|折扣|立减|优惠|返现|降价|节省|湿度|降雨|下载立送|下载领|"
            +"\\b(?:battery|discount|coupon|off|save|humidity|chance|promo)\\b",Pattern.CASE_INSENSITIVE);
    static int transferPercent(String text) {
        Matcher number=PERCENT.matcher(text);
        while(number.find()) {
            double percent=Double.parseDouble(number.group(1));
            if(percent>100) continue;
            String context=text.substring(Math.max(0,number.start()-36),Math.min(text.length(),number.end()+36));
            if(TRANSFER.matcher(context).find() && !NON_TRANSFER.matcher(context).find())
                return (int)percent;
        }
        return -1;
    }
    static boolean activePlayback(int priority) {
        // Buffering and paused players can be controlled, but don't own a carousel slot.
        return priority==3;
    }
    static boolean playbackNotice(boolean transport,boolean token,String template,String channel) {
        // Some custom players (including PLAY_SERVICE_CHANNEL) omit both the
        // transport category and the session token when rebuilding the same post.
        return transport || token || "PLAY_SERVICE_CHANNEL".equals(channel)
                || "android.app.Notification$MediaStyle".equals(template)
                || "android.app.Notification$DecoratedMediaCustomViewStyle".equals(template);
    }
    static boolean progressing(boolean indeterminate, int progress, int max) {
        return indeterminate || (max>0 && progress<max);
    }
    static boolean liveActivity(boolean ongoing, boolean timedOrNavigating, boolean controls,
                                boolean content, boolean indeterminate, int progress, int max) {
        if(indeterminate || max>0)return progressing(indeterminate,progress,max);
        // Many background services post a permanent status even when idle.
        return (timedOrNavigating && (content || controls)) || (ongoing && controls && content);
    }

    /** Track only the keys of active groups. A summary may stand in for missing children. */
    static final class Groups {
        private final Map<String,String> children=new HashMap<>(), covers=new HashMap<>();
        String child(String key,String group) {
            remove(key);
            if(group==null)return null;
            children.put(key,group);
            return covers.remove(group);
        }
        boolean summary(String key,String group) {
            remove(key);
            if(group==null || children.containsValue(group))return false;
            covers.put(group,key);
            return true;
        }
        void remove(String key) {
            children.remove(key);
            covers.values().remove(key);
        }
        void clear() {children.clear();covers.clear();}
    }

    /** New short messages interrupt, unless the user is reading an expanded message. */
    static final class Banners<T> {
        private final HashMap<String,T> pending = new HashMap<>();
        private final ArrayDeque<String> order = new ArrayDeque<>();
        T first() { return pending.get(order.peekFirst()); }
        T get(String key) { return pending.get(key); }
        Set<String> keys() { return new HashSet<>(pending.keySet()); }
        void put(String key, T value, String held) {
            if (pending.put(key, value) != null) order.remove(key);
            boolean pinned = held != null && held.equals(order.peekFirst());
            if (pinned) order.removeFirst();
            order.addFirst(key);
            if (pinned) order.addFirst(held);
        }
        void remove(String key) {
            if (pending.remove(key) != null) order.remove(key);
        }
        void clear() { pending.clear(); order.clear(); }
    }

    /** Keyed by active notification, not by list index or the latest progress update. */
    static final class Activities<T> {
        private final LinkedHashMap<String,T> active = new LinkedHashMap<>();
        private final Predicate<T> visible;
        private String cursor;
        Activities(Predicate<T> visible) { this.visible = visible; }
        T get(String key) { return active.get(key); }
        Set<String> keys() { return new HashSet<>(active.keySet()); }
        void put(String key, T item) { active.put(key,item); }
        boolean focus(String key) {
            T item=active.get(key);
            if(item==null || !visible.test(item))return false;
            cursor=key;
            return true;
        }
        // Insertion order stays stable when the same notification changes progress.
        void selectNewest(int index) {
            int remaining=count()-1-index;
            cursor=null;
            for(Map.Entry<String,T> entry:active.entrySet()) {
                if(visible.test(entry.getValue()) && remaining--==0) {
                    cursor=entry.getKey();
                    break;
                }
            }
        }
        void remove(String key) {
            if (key.equals(cursor)) advance();
            active.remove(key);
            if (key.equals(cursor)) cursor = null;
        }
        void clear() { active.clear(); cursor = null; }
        boolean isEmpty() { return active.isEmpty(); }
        int count() {
            int n = 0;
            for (T item : active.values()) if (visible.test(item)) n++;
            return n;
        }
        T current() {
            T current = active.get(cursor);
            if (current != null && visible.test(current)) return current;
            // A read before the first ACTIVITY page must not consume its first turn.
            cursor = null;
            T newest = null;
            for (T item : active.values()) if (visible.test(item)) newest = item;
            return newest;
        }
        void advance() {
            String newest = null, older = null;
            for (Map.Entry<String,T> e : active.entrySet()) {
                if (!visible.test(e.getValue())) continue;
                if (e.getKey().equals(cursor)) older = newest;
                newest = e.getKey();
            }
            cursor = older != null ? older : newest;
        }
    }
    // An active player outranks a buffering one, then a paused player. Keep
    // Android's ordering when two sessions are playing at the same time.
    static boolean prefer(int rank, long lastUpdate, int selected, long selectedUpdate) {
        return rank > selected || (rank == 1 && selected == 1 && lastUpdate > selectedUpdate);
    }
}
