package dev.ben.island;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import java.util.HashSet;

/** Optional overlay host. Window events are opt-in and carry no view tree. */
public final class TopLayer extends AccessibilityService {
    private static TopLayer current;
    private static Runnable change;
    private static Runnable status;
    private static Runnable homeChange;
    private HomeDetector detector;
    private static boolean attached;
    static TopLayer host() { return current; }
    static boolean connected() { return current!=null; }
    static boolean inUse() {return connected() && attached;}
    static void setAttached(boolean active) {
        if(attached==active)return;
        attached=active;
        if(status!=null)status.run();
    }
    static void observeStatus(Runnable cb) {status=cb;}
    static String description(Context c) {
        if(inUse())return "已连接 · 灵动岛正在使用顶层";
        if(connected() && (Hub.profile(Hub.prefs(c),ScenePolicy.APP)&ScenePolicy.ISLAND)==0)
            return "已连接 · 应用内未启用灵动岛";
        if(connected())return Hub.prefs(c).getBoolean("island",false)?
                "已连接 · 顶层窗口未启用，当前可用普通悬浮窗":"已连接 · 等待开启灵动岛";
        // Check our own component only, without logging or storing service names.
        try {
            ComponentName me=new ComponentName(c,TopLayer.class);
            String enabled=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if(enabled!=null)for(String entry:enabled.split(":"))
                if(me.equals(ComponentName.unflattenFromString(entry)))
                    return "系统已开启 · 服务未连接，暂用普通悬浮窗";
            return "系统未开启 · 普通悬浮窗仍可点按展开";
        } catch(RuntimeException unavailable) {
            return "服务未连接 · 无法确认系统开关状态";
        }
    }
    static void watch(Runnable cb) { change=cb; }
    static boolean atHome() { return current!=null && current.detector!=null && current.detector.atHome(); }
    static void watchHome(Runnable cb) {
        homeChange=cb;
        if(current!=null) configureHome(current);
    }
    static void configureHome(Context c) {
        if(current==null)return;
        boolean enabled=homeChange!=null && Hub.separateHome(Hub.prefs(c)) && Hub.run(c);
        current.configureDetector(enabled,false);
    }

    private HomeDetector resolveHome() {
        PackageManager pm=getPackageManager();
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        HashSet<String> packages=new HashSet<>();
        ResolveInfo selected=pm.resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY);
        if(selected!=null && selected.activityInfo!=null && !"android".equals(selected.activityInfo.packageName))
            packages.add(selected.activityInfo.packageName);
        else for(ResolveInfo entry:pm.queryIntentActivities(home,PackageManager.MATCH_DEFAULT_ONLY))
            if(entry.activityInfo!=null && !"android".equals(entry.activityInfo.packageName))
                packages.add(entry.activityInfo.packageName);
        return packages.isEmpty()?null:new HomeDetector(packages,getPackageName());
    }
    private void configureDetector(boolean enabled,boolean force) {
        if(!force && enabled==(detector!=null))return;
        boolean wasHome=detector!=null && detector.atHome();
        detector=null;
        try {
            HomeDetector next=enabled?resolveHome():null;
            AccessibilityServiceInfo info=getServiceInfo();
            if(info!=null) {
                info.eventTypes=next==null?0:AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
                setServiceInfo(info);
                detector=next;
            }
        } catch(RuntimeException unavailable) {
            // Continue providing the overlay under the app profile on unsupported builds.
        }
        if(wasHome && homeChange!=null)homeChange.run();
    }
    private String keyboardPackage() {
        try {
            String id=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
            ComponentName ime=id==null?null:ComponentName.unflattenFromString(id);
            return ime==null?null:ime.getPackageName();
        } catch(RuntimeException unavailable) {return null;}
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        current=this;
        attached=false;
        configureDetector(homeChange!=null && Hub.separateHome(Hub.prefs(this)) && Hub.run(this),true);
        if(change!=null) change.run();
        if(status!=null) status.run();
    }
    private void release() {
        detector=null;
        if(current==this) {
            current=null;
            attached=false;
            if(change!=null) change.run();
            if(status!=null) status.run();
        }
    }
    @Override public boolean onUnbind(Intent i) { release();return super.onUnbind(i); }
    @Override public void onDestroy() { release();super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if(current!=this || detector==null || homeChange==null || event==null
                || event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        if(Build.VERSION.SDK_INT>=33 && event.getDisplayId()>Display.DEFAULT_DISPLAY)return;
        if(!getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked())return;
        // Never inspect the event's text, source, window title, or accessibility nodes.
        CharSequence pkg=event.getPackageName(), type=event.getClassName();
        if(pkg==null)return;
        if(detector.accept(pkg.toString(),type==null?"":type.toString(),
                detector.atHome()?keyboardPackage():null))homeChange.run();
    }
    @Override public void onInterrupt() {}
}
