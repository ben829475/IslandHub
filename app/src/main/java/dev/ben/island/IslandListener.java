package dev.ben.island;

import android.app.ActivityOptions;
import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.KeyEvent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Main-thread bridge to the overlay. No notification history, disk writes or polling. */
public class IslandListener extends NotificationListenerService {
    public static final class Media {
        public String title, artist;
        public boolean playing, canPrev, canNext;
        boolean canSeek, activePlayback;
        long durationMs;
        Object coverVersion;
    }
    public static final class Notice {
        public String app, title, text, longText = "";
        public Drawable icon;
        int progress, progressMax;
        boolean indeterminate, preview;
        String pkg, channel;
        private String key;
        private long postTime;
        private PendingIntent action;
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static IslandListener live;
    private static Runnable observer;
    private static Runnable connectionObserver;
    static void watchConnection(Runnable callback) {connectionObserver=callback;}
    private static Runnable channelObserver, mediaObserver;
    static void watchChannels(Runnable observer) {
        channelObserver=observer;
        if(live!=null)live.refresh();
    }
    static void watchMedia(Runnable observer) {
        mediaObserver=observer;
        if(live!=null)live.refresh();
    }
    private static void channelsChanged() {if(channelObserver!=null)channelObserver.run();}
    private static long rebindAfter;
    private static long activitySerial;
    private static Runnable pendingRebind;
    static long activitySerial() { return activitySerial; }
    private static final Runnable publish = () -> {
        if (observer != null) observer.run();
    };

    private SharedPreferences prefs;
    private boolean watchingOps, watchingScreen, alertsEnabled, detailsEnabled, musicEnabled;
    private boolean includeSilent, includePersistent, previewEnabled, playerOpen;
    private Set<String> excludedApps=Collections.emptySet();
    private final PanelPolicy.Groups groups=new PanelPolicy.Groups();
    private final Set<String> pendingSummaries=new HashSet<>();
    private final Runnable resolveSummaries=this::resolveSummaries;
    private final Runnable reconcile=this::reconcileRankings;
    private MediaSessionManager manager;
    private final List<Session> sessions = new ArrayList<>();
    private Session selected;
    private Media song;
    private final PanelPolicy.Banners<Notice> banners = new PanelPolicy.Banners<>();
    // Only active foreground / ongoing items. Updates retain their original order.
    private final PanelPolicy.Activities<Notice> running = new PanelPolicy.Activities<>(n -> true);
    private final Runnable expire = this::clearBanner;
    private String heldBannerKey;

    public static void observe(Runnable callback) {
        observer = callback;
        if (callback==null) stopRebind();
        MAIN.removeCallbacks(publish);
        if (live != null) live.refresh();
    }

    public static boolean connected() { return live != null && granted(live); }
    public static Media media() { return live == null ? null : live.song; }
    public static Notice notice() { return live == null ? null : live.banners.first(); }
    public static Notice ongoing() { return live == null ? null : live.currentActivity(); }
    public static int ongoingCount() { return live == null ? 0 : live.running.count(); }
    static void selectOngoing(int index) { if(live!=null)live.running.selectNewest(index); }
    // Even a clock-only layout can request controls on demand via a pull.
    static Media beginPull() {
        IslandListener s=live;
        if(s==null || s.prefs==null || !s.prefs.getBoolean("music",false))return null;
        s.playerOpen=true;
        s.refresh();
        if(s.song!=null && s.song.activePlayback)return s.song;
        endPull();
        return null;
    }
    static void endPull() {
        IslandListener s=live;
        if(s==null || !s.playerOpen)return;
        s.playerOpen=false;
        s.refresh();
    }
    public static boolean same(Notice a, Notice b) {
        return a != null && b != null && a.key != null && !a.key.isEmpty() && a.key.equals(b.key);
    }

    /** Called on the main thread when the current short notification expands or collapses. */
    public static void holdNotice(boolean hold) {
        IslandListener s = live;
        if (s == null) return;
        Notice n = s.banners.first();
        if (hold) {
            if (n == null || !s.enabled(false)) return;
            s.heldBannerKey = n.key;
            MAIN.removeCallbacks(s.expire);
        } else if (s.heldBannerKey != null) {
            // A late collapse event must not shorten the next notification's five seconds.
            if (n != null && s.heldBannerKey.equals(n.key)) {
                MAIN.removeCallbacks(s.expire);
                MAIN.postDelayed(s.expire, 3000);
            }
            s.heldBannerKey = null;
        }
    }

    private static void changed() {
        MAIN.removeCallbacks(publish);
        if (observer != null) MAIN.post(publish);
    }

    private static boolean granted(Context c) {
        try {
            return Hub.canListen(c);
        } catch (RuntimeException unavailable) { return false; }
    }

    private static boolean wanted(Context c, SharedPreferences p) {
        if(observer==null || !p.getBoolean("island",false)) return false;
        return PanelPolicy.requested(p.getBoolean("music", false), p.getBoolean("alerts", false),
                Settings.canDrawOverlays(c), granted(c));
    }

    public static void sync(Context c) {
        if (live != null) {
            live.refresh();
        } else if (wanted(c, Hub.prefs(c))) {
            long now=SystemClock.elapsedRealtime();
            if(now>=rebindAfter) {
                rebindAfter=now+5000;
                try { requestRebind(new ComponentName(c, IslandListener.class)); }
                catch (RuntimeException ignored) { /* Access may have been revoked in Settings. */ }
            }
            // Hiding the island cancels pending callbacks. Restore the bounded retry
            // even when a rapid change back to a visible scene hits the cooldown.
            scheduleRebind(c.getApplicationContext());
        }
    }
    private static void stopRebind() {
        if(pendingRebind!=null) MAIN.removeCallbacks(pendingRebind);
        pendingRebind=null;
    }
    // A transient One UI listener restart must not require opening the settings
    // screen. Only retry a bounded number of times while access is still allowed.
    private static void scheduleRebind(Context app) {
        if (pendingRebind!=null || !wanted(app,Hub.prefs(app)))return;
        pendingRebind=new Runnable() {
            int attempt;
            @Override public void run() {
                if(this!=pendingRebind)return;
                if(live!=null || !wanted(app,Hub.prefs(app))) {stopRebind();return;}
                try {requestRebind(new ComponentName(app,IslandListener.class));}
                catch (RuntimeException ignored) {}
                if(++attempt<4) MAIN.postDelayed(this,2500L << attempt);
                else stopRebind();
            }
        };
        MAIN.postDelayed(pendingRebind,2500);
    }

    @Override public void onListenerConnected() {
        if (live != null && live != this) live.disconnect();
        live = this;
        stopRebind();
        prefs = Hub.prefs(this);
        if(connectionObserver!=null)connectionObserver.run();
        if (!watchingOps) {
            try {
                getSystemService(AppOpsManager.class).startWatchingMode(
                        AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, getPackageName(), ops);
                watchingOps = true;
            } catch (RuntimeException ignored) { /* Also checked on individual events. */ }
        }
        refresh();
        changed();
    }

    private final AppOpsManager.OnOpChangedListener ops =
            (op, pkg) -> MAIN.post(() -> { if (live == this) refresh(); });
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (live != IslandListener.this) return;
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) disable();
            else refresh();
        }
    };

    private void watchScreen(boolean enable) {
        if (enable == watchingScreen) return;
        if (enable) {
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_USER_PRESENT);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, f, RECEIVER_NOT_EXPORTED);
            else registerReceiver(screen, f);
        } else {
            unregisterReceiver(screen);
        }
        watchingScreen = enable;
    }

    private boolean unlocked() {
        return getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void refresh() {
        boolean active = live == this && wanted(this, prefs);
        watchScreen(active);
        if (!active || !unlocked()) {
            disable();
            return;
        }
        boolean alerts = prefs.getBoolean("alerts", false);
        boolean preview = prefs.getBoolean("details", false);
        boolean details = preview || prefs.getBoolean("expandedDetails",false);
        boolean quiet = prefs.getBoolean("quiet", true);
        boolean followActivity = !Hub.fixedClock(prefs);
        boolean ongoing = alerts && followActivity && prefs.getBoolean("ongoing", true);
        boolean activitiesChanged = includePersistent != ongoing;
        Set<String> excluded=prefs.getStringSet("excludedApps",Collections.emptySet());
        boolean sourcesChanged=!excludedApps.equals(excluded);
        boolean rebuild = alerts != alertsEnabled || details != detailsEnabled || preview != previewEnabled ||
                includeSilent != quiet;
        alertsEnabled = alerts;
        detailsEnabled = details;
        previewEnabled = preview;
        includeSilent = quiet;
        includePersistent = ongoing;
        if(sourcesChanged)excludedApps=new HashSet<>(excluded);
        if (rebuild) clearNotifications();
        else if(sourcesChanged) {
            for(String key:banners.keys()) if(excludedApps.contains(banners.get(key).pkg))forget(key);
            for(String key:running.keys()) if(excludedApps.contains(running.get(key).pkg))forget(key);
        }
        // Switching rotation must not dismiss, restart or unpin an incoming banner.
        if(!ongoing && !running.isEmpty()) {
            running.clear();
            changed();
        }
        // A fixed active page follows playback via callbacks. A clock-only page
        // needs those callbacks only while the user is controlling the player.
        musicEnabled = prefs.getBoolean("music", false) &&
                (followActivity || playerOpen || mediaObserver!=null || channelObserver!=null);
        if (!musicEnabled) stopListening();
        else if (manager == null) {
            try {
                ComponentName listener = new ComponentName(this, IslandListener.class);
                manager = getSystemService(MediaSessionManager.class);
                manager.addOnActiveSessionsChangedListener(onSessions, listener, MAIN);
                onSessions.onActiveSessionsChanged(manager.getActiveSessions(listener));
            } catch (RuntimeException unavailable) { stopListening(); }
        }
        if ((rebuild || sourcesChanged || (activitiesChanged && ongoing)) && alertsEnabled) restoreRunning();
    }

    private boolean enabled(boolean forMusic) {
        if (live != this || !(forMusic ? musicEnabled : alertsEnabled)) return false;
        if (!wanted(this, prefs) || !prefs.getBoolean(forMusic ? "music" : "alerts", false)
                || !unlocked()) {
            refresh();
            return false;
        }
        return true;
    }

    private void disable() {
        playerOpen=false;
        musicEnabled = alertsEnabled = false;
        clearNotifications();
        stopListening();
    }

    private void disconnect() {
        if (live != this) return;
        live = null;
        if(connectionObserver!=null)connectionObserver.run();
        watchScreen(false);
        if (watchingOps) {
            getSystemService(AppOpsManager.class).stopWatchingMode(ops);
            watchingOps = false;
        }
        disable();
        changed();
    }

    @Override public void onListenerDisconnected() {
        if(live!=this)return;
        disconnect();
        scheduleRebind(getApplicationContext());
    }
    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    // Drop spans, line breaks and bidirectional controls supplied by third-party apps.
    private static String clean(CharSequence raw) {
        return clean(raw,180);
    }

    private static String clean(CharSequence raw, int limit) {
        if (raw == null) return "";
        int end = Math.min(raw.length(),limit);
        if (end > 0 && Character.isHighSurrogate(raw.charAt(end-1))) --end;
        return raw.subSequence(0,end).toString()
                .replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]+", " ").trim();
    }

    private String label(String pkg, Notice n) {
        PackageManager pm = getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            if (n != null) n.icon = pm.getApplicationIcon(info);
            String name = clean(pm.getApplicationLabel(info));
            if (!name.isEmpty()) return name;
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {}
        if (n != null && n.icon == null) n.icon = pm.getDefaultActivityIcon();
        return pkg;
    }

    private boolean source(StatusBarNotification sbn) {
        return sbn!=null && PanelPolicy.sourceAllowed(sbn.getPackageName(),getPackageName(),
                android.os.Process.myUserHandle().equals(sbn.getUser()),excludedApps);
    }
    private static boolean summary(StatusBarNotification sbn) {
        Notification n=sbn.getNotification();
        return n!=null && (n.flags&Notification.FLAG_GROUP_SUMMARY)!=0;
    }
    private void registerChild(StatusBarNotification sbn) {
        String hidden=groups.child(sbn.getKey(),sbn.isGroup()?sbn.getGroupKey():null);
        if(hidden!=null) {
            pendingSummaries.remove(hidden);
            forget(hidden);
        }
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn, RankingMap map) {
        if (selected!=null && sbn!=null && selected.controller.getPackageName().equals(sbn.getPackageName()))
            channelsChanged();
        if (!enabled(false) || !source(sbn)) return;
        String key=sbn.getKey();
        if(summary(sbn)) {
            if(!groups.summary(key,sbn.getGroupKey())) {
                pendingSummaries.remove(key);
                forget(key);
                return;
            }
            // Child callbacks often follow a summary in the same burst. Defer only
            // the summary, retaining the key rather than any remote extras.
            pendingSummaries.add(key);
            if(!MAIN.hasCallbacks(resolveSummaries)) MAIN.postDelayed(resolveSummaries,240);
            return;
        }
        pendingSummaries.remove(key);
        registerChild(sbn);
        receive(sbn,map,false);
    }

    private void resolveSummaries() {
        if (!enabled(false) || pendingSummaries.isEmpty()) return;
        String[] requested=pendingSummaries.toArray(new String[0]);
        pendingSummaries.clear();
        try {
            StatusBarNotification[] active=getActiveNotifications(requested);
            if(active==null)return;
            RankingMap map=getCurrentRanking();
            for(StatusBarNotification s:active)
                if(source(s) && summary(s) && groups.summary(s.getKey(),s.getGroupKey()))
                    receive(s,map,false);
        } catch(RuntimeException ignored) {
            if(!granted(this))disable();
        }
    }

    private Notice currentActivity() { return running.current(); }

    private boolean eligible(Ranking rank,boolean persistent) {
        NotificationChannel channel=rank.getChannel();
        boolean allowed=!rank.isSuspended() && rank.matchesInterruptionFilter()
                && rank.getImportance()!=NotificationManager.IMPORTANCE_NONE;
        boolean silent=rank.isAmbient() || rank.getImportance()<NotificationManager.IMPORTANCE_DEFAULT
                || (channel!=null && channel.getSound()==null && !channel.shouldVibrate());
        return PanelPolicy.allowNotification(allowed,silent,persistent,includeSilent,includePersistent);
    }

    private static String first(Bundle extras,String... names) {
        for(String key:names) {
            String value=clean(extras.getCharSequence(key));
            if(!value.isEmpty())return value;
        }
        return "";
    }
    private static String lines(CharSequence[] values) {
        if(values==null)return "";
        StringBuilder result=new StringBuilder();
        for(int i=0;i<Math.min(16,values.length) && result.length()<2047;i++) {
            String line=clean(values[i],2047-result.length());
            if(line.isEmpty())continue;
            if(result.length()!=0)result.append('\n');
            result.append(line);
        }
        return result.toString();
    }

    // Use current MessagingStyle messages only. The historic message array and
    // RemoteViews are deliberately not inspected, even when details are enabled.
    @SuppressWarnings("deprecation")
    private static void readMessages(Bundle extras,Notice out) {
        if(Build.VERSION.SDK_INT<30)return; // API 29 uses the normal title and text fields.
        android.os.Parcelable[] raw=extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if(raw==null || raw.length==0)return;
        try {
            int from=Math.max(0,raw.length-12);
            List<Notification.MessagingStyle.Message> messages=Notification.MessagingStyle.Message
                    .getMessagesFromBundleArray(java.util.Arrays.copyOfRange(raw,from,raw.length));
            String conversation=first(extras,Notification.EXTRA_CONVERSATION_TITLE);
            StringBuilder body=new StringBuilder();
            for(int i=messages.size()-1;i>=0 && body.length()<2047;i--) {
                Notification.MessagingStyle.Message message=messages.get(i);
                if(message==null)continue;
                String line=clean(message.getText(),2048);
                if(line.isEmpty())continue;
                android.app.Person person=message.getSenderPerson();
                String speaker=person==null?"":clean(person.getName(),80);
                if(body.length()==0) {
                    if(out.title.isEmpty())out.title=conversation.isEmpty()?speaker:conversation;
                    out.text=clean(line);
                    if(!speaker.isEmpty() && !speaker.equals(out.title) && !conversation.isEmpty())
                        out.text=clean(speaker+" · "+line);
                }
                if(!speaker.isEmpty() && !speaker.equals(out.title))line=speaker+" · "+line;
                if(body.length()>0)body.insert(0,'\n');
                body.insert(0,clean(line,2048-body.length()));
            }
            if(body.length()>0)out.longText=body.toString();
        } catch(RuntimeException ignored) { /* Retain the standard fields on an invalid message array. */ }
    }

    private static void readDetails(Notification n,Notice next) {
        Bundle extras=n.extras;
        next.title=first(extras,Notification.EXTRA_TITLE,Notification.EXTRA_TITLE_BIG,
                Notification.EXTRA_CONVERSATION_TITLE);
        next.text=first(extras,Notification.EXTRA_TEXT,Notification.EXTRA_SUB_TEXT,
                Notification.EXTRA_SUMMARY_TEXT,Notification.EXTRA_INFO_TEXT);
        next.longText=clean(extras.getCharSequence(Notification.EXTRA_BIG_TEXT),2048);
        if(next.longText.isEmpty())next.longText=lines(extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES));
        if(next.longText.isEmpty())next.longText=clean(extras.getCharSequence(Notification.EXTRA_TEXT),2048);
        if(next.text.isEmpty())next.text=clean(next.longText);
        readMessages(extras,next);
    }

    // Presence only. Never use the extracted title to judge whether a private item exists.
    @SuppressWarnings("deprecation")
    private static boolean hasContent(Notification n) {
        if(n.contentView!=null || n.bigContentView!=null || n.headsUpContentView!=null ||
                !android.text.TextUtils.isEmpty(n.tickerText))return true;
        Bundle e=n.extras;
        if(e==null)return false;
        for(String key:new String[]{Notification.EXTRA_TITLE,Notification.EXTRA_TITLE_BIG,
                Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT,Notification.EXTRA_SUB_TEXT,
                Notification.EXTRA_SUMMARY_TEXT,Notification.EXTRA_INFO_TEXT,Notification.EXTRA_CONVERSATION_TITLE}) {
            if(!android.text.TextUtils.isEmpty(e.getCharSequence(key)))return true;
        }
        return e.containsKey(Notification.EXTRA_MESSAGES) || e.containsKey(Notification.EXTRA_TEXT_LINES)
                || e.containsKey(Notification.EXTRA_PICTURE);
    }

    private void receive(StatusBarNotification sbn,RankingMap map,boolean restoring) {
        String key=sbn.getKey();
        String pkg=sbn.getPackageName();
        try {
            Notification n=sbn.getNotification();
            if(n==null || getCurrentInterruptionFilter()!=INTERRUPTION_FILTER_ALL) {
                forget(key);
                return;
            }
            Ranking rank=new Ranking();
            if(map==null || !map.getRanking(key,rank)) {
                RankingMap current=getCurrentRanking();
                if(current==null || !current.getRanking(key,rank)) {forget(key);return;}
            }
            if(!eligible(rank,false)) {forget(key);return;}
            Bundle extras=n.extras;
            boolean media=PanelPolicy.playbackNotice(Notification.CATEGORY_TRANSPORT.equals(n.category),
                    extras!=null && extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
                    extras==null?null:extras.getString(Notification.EXTRA_TEMPLATE),n.getChannelId());
            // Sessions are the sole source for playback. A player can retain its
            // transport notification even after pausing or destroying the session.
            if(media) {forget(key);return;}
            boolean navigation=Notification.CATEGORY_NAVIGATION.equals(n.category);
            boolean ongoing=sbn.isOngoing() || (n.flags & Notification.FLAG_FOREGROUND_SERVICE)!=0;
            boolean timed=extras!=null && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER);
            boolean liveType=navigation || timed || (ongoing && Notification.CATEGORY_CALL.equals(n.category));
            boolean sticky=ongoing || !sbn.isClearable() || liveType || Notification.CATEGORY_SERVICE.equals(n.category);
            if(sticky && !includePersistent) {forget(key);return;}
            int max=extras==null?0:Math.max(0,extras.getInt(Notification.EXTRA_PROGRESS_MAX));
            int progress=extras==null?0:Math.min(max,Math.max(0,extras.getInt(Notification.EXTRA_PROGRESS)));
            boolean indeterminate=extras!=null && extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE);

            Notice next=new Notice();
            next.title=next.text="";
            boolean show=extras!=null && PanelPolicy.showText(detailsEnabled,
                    n.visibility==Notification.VISIBILITY_SECRET);
            boolean transfer=show && max==0 && !indeterminate && !navigation &&
                    !extras.containsKey(Notification.EXTRA_MESSAGES) &&
                    (n.category==null || Notification.CATEGORY_PROGRESS.equals(n.category)
                    || Notification.CATEGORY_STATUS.equals(n.category)
                    || Notification.CATEGORY_SERVICE.equals(n.category));
            // A snapshot is for current activities only. Don't read chat bodies to
            // reconstruct old one-shot messages on unlock.
            if(restoring && !sticky && !transfer && !PanelPolicy.progressing(indeterminate,progress,max)) {
                if(running.get(key)!=null)forget(key);
                return;
            }
            if(show) {
                readDetails(n,next);
                if(transfer) {
                    int parsed=PanelPolicy.transferPercent(next.title+" "+next.text+" "+clean(next.longText));
                    if(parsed>=0) {progress=parsed;max=100;}
                }
                next.indeterminate=indeterminate;
                next.progress=progress;
                next.progressMax=max;
            }
            boolean content=hasContent(n);
            boolean persistent=PanelPolicy.liveActivity(ongoing,liveType,n.actions!=null && n.actions.length>0,
                    content,indeterminate,progress,max);
            if(persistent ? !includePersistent : sticky || !content) {forget(key);return;}
            if(restoring && !persistent) {
                if(running.get(key)!=null)forget(key);
                return;
            }
            Notice previous=persistent?running.get(key):banners.get(key);
            boolean unchanged=previous!=null && java.util.Objects.equals(previous.channel,n.getChannelId())
                    && previous.title.equals(next.title) && previous.text.equals(next.text)
                    && previous.progress==next.progress && previous.progressMax==next.progressMax
                    && previous.indeterminate==next.indeterminate && previous.longText.equals(next.longText);
            boolean chat=Notification.CATEGORY_MESSAGE.equals(n.category)
                    || extras!=null && extras.containsKey(Notification.EXTRA_MESSAGES);
            boolean fresh=previous!=null && !restoring && !persistent &&
                    PanelPolicy.freshMessage(chat,show,unchanged,previous.postTime,sbn.getPostTime());
            if(unchanged && !fresh) {
                previous.action=n.contentIntent;
                previous.postTime=sbn.getPostTime();
                return;
            }
            next.postTime=sbn.getPostTime();
            next.key=key;
            next.pkg=pkg;
            next.channel=n.getChannelId();
            next.preview=previewEnabled;
            next.action=n.contentIntent;
            if(previous!=null) {
                next.app=previous.app;
                next.icon=previous.icon;
            } else next.app=label(pkg,next);
            Notice oldActivity=currentActivity(),oldBanner=banners.first();
            int oldCount=running.count();
            if(persistent) {
                banners.remove(key);
                running.put(key,next);
                // A restored key may replace another in one frame, leaving the
                // activity count unchanged. Signal newly visible items in either mode.
                if(previous==null && running.focus(key))activitySerial++;
            } else {
                running.remove(key);
                banners.put(key,next,heldBannerKey);
            }
            publishChange(oldActivity,oldBanner,oldCount,fresh);
        } catch(RuntimeException ignored) {
            forget(key);
        }
    }

    // Re-entering the unlocked state recovers live activities, never old banners.
    private void restoreRunning() {
        if(!enabled(false))return;
        try {
            if(getCurrentInterruptionFilter()!=INTERRUPTION_FILTER_ALL) {clearNotifications();return;}
            RankingMap ranking=getCurrentRanking();
            StatusBarNotification[] active=getActiveNotifications();
            if(active==null)return;
            groups.clear();
            Set<String> missing=running.keys();
            missing.addAll(banners.keys());
            List<StatusBarNotification> accepted=new ArrayList<>();
            for(StatusBarNotification sbn:active) {
                if(!source(sbn))continue;
                missing.remove(sbn.getKey());
                if(!summary(sbn))registerChild(sbn);
                accepted.add(sbn);
            }
            for(String key:missing)forget(key);
            accepted.sort((a,b)->Long.compare(a.getPostTime(),b.getPostTime()));
            for(StatusBarNotification sbn:accepted) {
                if(summary(sbn) && !groups.summary(sbn.getKey(),sbn.getGroupKey())) {
                    forget(sbn.getKey());
                    continue;
                }
                if(includePersistent)receive(sbn,ranking,true);
            }
        } catch(RuntimeException ignored) {
            if(!granted(this))disable();
        }
    }

    @Override public void onNotificationRankingUpdate(RankingMap ranking) {
        if(live==this && alertsEnabled && (!running.isEmpty() || banners.first()!=null)
                && !MAIN.hasCallbacks(reconcile))MAIN.postDelayed(reconcile,350);
    }
    // A channel can become muted or the source can be suspended without another
    // post. Check only the cached active keys, without polling or replaying messages.
    private void reconcileRankings() {
        if(!enabled(false))return;
        try {
            if(getCurrentInterruptionFilter()!=INTERRUPTION_FILTER_ALL) {clearNotifications();return;}
            RankingMap map=getCurrentRanking();
            if(map==null)return;
            Set<String> keys=running.keys();
            keys.addAll(banners.keys());
            for(String key:keys) {
                Ranking rank=new Ranking();
                if(!map.getRanking(key,rank) || !eligible(rank,running.get(key)!=null))forget(key);
            }
        } catch(RuntimeException ignored) {
            if(!granted(this))disable();
        }
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if(sbn==null)return;
        if(selected!=null && selected.controller.getPackageName().equals(sbn.getPackageName()))
            channelsChanged();
        String key=sbn.getKey();
        Notice current=running.get(key);
        if(current==null)current=banners.get(key);
        if(current!=null && sbn.getPostTime()>0 && current.postTime>sbn.getPostTime())return;
        groups.remove(key);
        pendingSummaries.remove(key);
        forget(key);
    }

    @Override public void onInterruptionFilterChanged(int filter) {
        if (filter == INTERRUPTION_FILTER_ALL) restoreRunning();
        else clearNotifications();
    }

    private void publishChange(Notice oldActivity, Notice oldBanner, int oldCount,boolean fresh) {
        Notice current = banners.first();
        if (oldBanner != current) {
            // A new chat message can reuse a key. Do not expire a card being read.
            if (!same(oldBanner,current) || (fresh && heldBannerKey==null)) {
                heldBannerKey = null;
                MAIN.removeCallbacks(expire);
                if (current != null) MAIN.postDelayed(expire, 5000);
            }
            changed();
        } else if (oldActivity != currentActivity() || oldCount != running.count()) changed();
    }

    private void forget(String key) {
        if(running.get(key)==null && banners.get(key)==null)return;
        Notice oldActivity = currentActivity(), oldBanner = banners.first();
        int oldCount = running.count();
        running.remove(key);
        banners.remove(key);
        publishChange(oldActivity, oldBanner, oldCount,false);
    }

    private void clearBanner() {
        Notice current = banners.first();
        if (current != null) forget(current.key);
    }

    private void clearNotifications() {
        heldBannerKey = null;
        groups.clear();
        pendingSummaries.clear();
        MAIN.removeCallbacks(resolveSummaries);
        MAIN.removeCallbacks(reconcile);
        MAIN.removeCallbacks(expire);
        if (running.isEmpty() && banners.first() == null) return;
        running.clear();
        banners.clear();
        changed();
    }

    public static void dismiss() { if (live != null) live.clearBanner(); }

    // Track every active controller so a paused session becoming active can take priority.
    private final class Session extends MediaController.Callback {
        final MediaController controller;
        PlaybackState state;
        String title, artist;
        long durationMs;
        Object coverVersion;
        Session(MediaController c) {
            controller = c;
            state = c.getPlaybackState();
            readTrack(c.getMetadata());
            c.registerCallback(this, MAIN);
        }
        void close() {
            try { controller.unregisterCallback(this); }
            catch (RuntimeException ignored) {}
        }
        @Override public void onPlaybackStateChanged(PlaybackState value) {
            if (!sessions.contains(this) || !enabled(true)) return;
            state = value;
            selectSession();
        }
        @Override public void onMetadataChanged(MediaMetadata value) {
            if (!sessions.contains(this) || !enabled(true)) return;
            readTrack(value);
            selectSession();
        }
        @Override public void onSessionDestroyed() {
            if (!sessions.remove(this)) return;
            close();
            selectSession();
        }
        int priority() {
            if (state == null) return 0;
            switch (state.getState()) {
                case PlaybackState.STATE_PLAYING:
                case PlaybackState.STATE_FAST_FORWARDING:
                case PlaybackState.STATE_REWINDING: return 3;
                case PlaybackState.STATE_BUFFERING:
                case PlaybackState.STATE_CONNECTING:
                case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
                case PlaybackState.STATE_SKIPPING_TO_NEXT:
                case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM: return 2;
                case PlaybackState.STATE_PAUSED: return 1;
                default: return 0;
            }
        }
        void readTrack(MediaMetadata m) {
            // Retain no bitmap or metadata bundle while the card is closed.
            coverVersion = new Object();
            durationMs = 0;
            if (m != null) try {
                durationMs = Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
            } catch (RuntimeException ignored) {}
            title = field(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            artist = field(m, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                    MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            if (title.isEmpty()) title = label(controller.getPackageName(), null);
        }
    }

    private static String field(MediaMetadata metadata, String... keys) {
        if (metadata != null) for (String key : keys) {
            try {
                String value = clean(metadata.getText(key));
                if (!value.isEmpty()) return value;
            } catch (RuntimeException ignored) { /* Third-party metadata. */ }
        }
        return "";
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener onSessions = controllers -> {
        if (manager == null || !enabled(true)) return;
        for (Session s : sessions) s.close();
        sessions.clear();
        if (controllers != null) for (MediaController controller : controllers) {
            try { sessions.add(new Session(controller)); }
            catch (RuntimeException ignored) { /* Session disappeared during registration. */ }
        }
        selectSession();
    };

    private void stopListening() {
        if (manager != null) {
            try { manager.removeOnActiveSessionsChangedListener(onSessions); }
            catch (RuntimeException ignored) {}
            manager = null;
        }
        for (Session s : sessions) s.close();
        sessions.clear();
        selectSession();
    }

    private void selectSession() {
        Session best = null;
        int priority = 0;
        for (Session s : sessions) {
            int rank = s.priority();
            // The most recently paused player should resume, even among older paused sessions.
            if (PanelPolicy.prefer(rank, rank==1?s.state.getLastPositionUpdateTime():0,
                    priority, priority==1?best.state.getLastPositionUpdateTime():0)) {
                best = s;
                priority = rank;
            }
        }
        if (best != null) {
            Media m = new Media();
            m.title = best.title;
            m.artist = best.artist;
            long actions = best.state.getActions();
            m.playing = priority > 1;
            m.activePlayback = PanelPolicy.activePlayback(priority);
            m.canPrev = (actions & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0;
            m.canNext = (actions & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
            m.durationMs = best.durationMs;
            m.canSeek = m.durationMs > 0 && (actions & PlaybackState.ACTION_SEEK_TO) != 0;
            m.coverVersion = best.coverVersion;
            if (selected == best && song != null && m.title.equals(song.title)
                    && m.artist.equals(song.artist) && m.playing == song.playing && m.activePlayback==song.activePlayback
                    && m.durationMs == song.durationMs && m.canSeek == song.canSeek
                    && m.canNext == song.canNext && m.canPrev == song.canPrev) {
                if (m.coverVersion != song.coverVersion) {
                    song.coverVersion = m.coverVersion;
                    changed();
                }
                return;
            }
            song = m;
            selected = best;
            if(mediaObserver!=null)mediaObserver.run();
            channelsChanged();
            changed();
            return;
        }
        if (song != null) {
            song = null;
            selected = null;
            if(mediaObserver!=null)mediaObserver.run();
            channelsChanged();
            changed();
        }
    }

    public static void previous() { if (live != null) live.control(-1); }
    static final class PlayerInfo {
        final String pkg, label, track;
        final java.util.TreeSet<String> channels=new java.util.TreeSet<>();
        boolean unavailable;
        PlayerInfo(String pkg,String label,String track) {
            this.pkg=pkg;this.label=label;this.track=track;
        }
    }
    // Only while the player diagnostics page is visible. Never read message text,
    // and never infer a channel from a different app or an unrelated service.
    static PlayerInfo playerInfo() {
        IslandListener s=live;
        if(s==null || !s.enabled(true) || s.selected==null || s.song==null)return null;
        MediaController player=s.selected.controller;
        String pkg=player.getPackageName();
        PlayerInfo info=new PlayerInfo(pkg,s.label(pkg,null),s.song.title);
        try {
            StatusBarNotification[] active=s.getActiveNotifications();
            if(active==null) {info.unavailable=true;return info;}
            for(StatusBarNotification item:active) {
                if(item==null || !pkg.equals(item.getPackageName()) ||
                        !android.os.Process.myUserHandle().equals(item.getUser()))continue;
                Notification n=item.getNotification();
                if(n==null || n.getChannelId()==null || (n.flags&Notification.FLAG_GROUP_SUMMARY)!=0)continue;
                Object token=n.extras==null?null:n.extras.get(Notification.EXTRA_MEDIA_SESSION);
                if(PanelPolicy.playbackChannel(player.getSessionToken(),token,Notification.CATEGORY_TRANSPORT.equals(n.category)))
                    info.channels.add(n.getChannelId());
            }
        } catch(RuntimeException ignored) {info.unavailable=true;}
        return info;
    }
    public static void next() { if (live != null) live.control(1); }
    public static void toggle() { if (live != null) live.control(0); }

    // Called only for an expanded card. Do not follow URIs supplied by other apps.
    static Bitmap cover(Media expected) {
        IslandListener s = live;
        if (s == null || expected == null || s.song != expected || !s.enabled(true)) return null;
        try {
            MediaMetadata data = s.selected.controller.getMetadata();
            if (data == null) return null;
            for (String key : new String[]{MediaMetadata.METADATA_KEY_ALBUM_ART,
                    MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
                Bitmap art = data.getBitmap(key);
                if (art == null || art.isRecycled()) continue;
                int w = art.getWidth(), h = art.getHeight();
                float scale = Math.min(1f, 160f / Math.max(w,h));
                Bitmap small = Bitmap.createScaledBitmap(art, Math.max(1,Math.round(scale*w)),
                        Math.max(1,Math.round(scale*h)), true);
                // Software-rendered overlay windows cannot draw a hardware bitmap.
                return small.getConfig() == Bitmap.Config.HARDWARE
                        ? small.copy(Bitmap.Config.ARGB_8888, false) : small;
            }
        } catch (RuntimeException ignored) { /* Missing artwork is normal for streams. */ }
        return null;
    }

    // Extrapolate from the last callback rather than polling the player over Binder.
    static long positionMs(Media expected) {
        IslandListener s = live;
        if (s == null || expected == null || s.song != expected || s.selected == null) return -1;
        PlaybackState state = s.selected.state;
        long pos = state.getPosition();
        if (pos < 0) return -1;
        long at = state.getLastPositionUpdateTime();
        if (at > 0 && s.selected.priority() == 3) {
            long elapsed = Math.max(0, SystemClock.elapsedRealtime() - at);
            pos = Math.max(0, (long)(pos + elapsed * (double)state.getPlaybackSpeed()));
        }
        return expected.durationMs > 0 ? Math.min(pos, expected.durationMs) : pos;
    }

    static void seek(Media expected, long targetMs) {
        IslandListener s = live;
        if (s == null || expected == null || s.song != expected || !expected.canSeek
                || !s.enabled(true) || s.selected == null
                || (s.selected.state.getActions() & PlaybackState.ACTION_SEEK_TO) == 0) return;
        try {
            s.selected.controller.getTransportControls().seekTo(Math.max(0,Math.min(targetMs,expected.durationMs)));
        } catch (RuntimeException ignored) { /* Session ended during the gesture. */ }
    }

    private void control(int skip) {
        if (!enabled(true) || selected == null) return;
        try {
            MediaController c = selected.controller;
            MediaController.TransportControls keys = c.getTransportControls();
            if (skip < 0) { if (song.canPrev) keys.skipToPrevious(); }
            else if (skip > 0) { if (song.canNext) keys.skipToNext(); }
            else {
                long actions = selected.state.getActions();
                if ((actions & PlaybackState.ACTION_PLAY_PAUSE) != 0 &&
                        (actions & (song.playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY)) == 0) {
                    c.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                    c.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                } else if (song.playing) keys.pause();
                else keys.play();
            }
        } catch (RuntimeException ignored) { /* The source app can end playback at any time. */ }
    }

    public static void openPlayer() {
        IslandListener s = live;
        if (s == null || !s.enabled(true) || s.selected == null) return;
        MediaController c = s.selected.controller;
        try { s.open(c.getSessionActivity(), c.getPackageName()); }
        catch (RuntimeException ignored) {}
    }

    public static void openNotice() {
        IslandListener s = live;
        if (s == null || !s.enabled(false)) return;
        Notice n = s.banners.first();
        if (n == null) return;
        s.open(n.action, n.pkg);
        s.clearBanner();
    }

    public static void openOngoing() {
        IslandListener s = live;
        if (s == null || !s.enabled(false)) return;
        Notice n = s.currentActivity();
        if (n != null) s.open(n.action, n.pkg);
    }

    // Only called after an explicit user tap. No fill-in data or background launches on receipt.
    private void open(PendingIntent action, String pkg) {
        // Only explicit activity launches. A notification can also supply a broadcast
        // or service action, which must never be mistaken for an "open app" button.
        if (action != null && Build.VERSION.SDK_INT >= 31 && action.isActivity()
                && pkg.equals(action.getCreatorPackage())) {
            try {
                Bundle opts = null;
                if (Build.VERSION.SDK_INT >= 34) {
                    opts = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
                }
                action.send(this, 0, null, null, null, null, opts);
                return;
            } catch (PendingIntent.CanceledException | RuntimeException ignored) {}
        }
        try {
            Intent launcher = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launcher != null) {
                startActivity(launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
        } catch (RuntimeException ignored) {}
        Toast.makeText(this, "暂时无法打开此应用", Toast.LENGTH_SHORT).show();
    }
}
