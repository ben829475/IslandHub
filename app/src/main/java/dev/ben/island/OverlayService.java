package dev.ben.island;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.util.Log;
import android.view.*;

public final class OverlayService extends Service {
    private static final int NOTIFICATION_ID = 11;
    private static final String CHANNEL = "island.status";
    private static final String STOP = "dev.ben.island.STOP";
    private static final String RESTORE = "dev.ben.island.RESTORE";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LayoutModel motion = new LayoutModel();
    private WindowManager wm;
    private Context visual;
    private SharedPreferences prefs;
    private CapsuleWindow clock;
    private IndicatorView indicator;
    private TopLayer host, iconHost;
    private WindowManager islandManager, iconManager;
    private boolean immersive, ended, locked, observing;
    private final OverlayRecovery windows=new OverlayRecovery(300,1200,3500,10_000,30_000);
    private final OverlayRecovery top=new OverlayRecovery(1200,5000,20_000);
    private final OverlayRecovery unlock=new OverlayRecovery(250,900,2700);
    private boolean checkingUnlock;
    private final Runnable retryWindows=()->{ windows.beginAttempt(); checkingUnlock=true; queue(); };
    private final Runnable retryTop=()->{ top.beginAttempt(); queue(); };
    private final Runnable retryUnlock=()->{ unlock.beginAttempt(); queue(); };
    private final View.OnAttachStateChangeListener attachment=new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View v) {}
        @Override public void onViewDetachedFromWindow(View v) {
            // Intentional removal unregisters this callback first. Wait until
            // ViewRoot has finished detaching before rebuilding the window.
            main.post(()->{
                if(!ended && (v==indicator || v==clock) && !v.isAttachedToWindow())
                    lostWindow(v,"悬浮窗口意外断开");
            });
        }
    };
    static String lastInterruption(Context c) {
        SharedPreferences p=Hub.prefs(c);
        long stamp=p.getLong("interruptTime",0);
        if(stamp==0)return "暂未记录到悬浮窗中断";
        return android.text.format.DateFormat.format("MM-dd HH:mm:ss",stamp)+" · "+
                p.getString("interruptReason","悬浮窗中断");
    }
    // Called only by a visible, user-initiated settings action. Never turn a
    // module back on or alter any display, notification or accessibility settings.
    static boolean restore(Context c) {
        if(!Hub.run(c))return false;
        try {
            c.startForegroundService(new Intent(c,OverlayService.class).setAction(RESTORE));
            return true;
        } catch(RuntimeException denied) {return false;}
    }
    private void record(String reason) {
        // One local diagnostic only. No package names, error payloads or content.
        long now=System.currentTimeMillis();
        long elapsed=now-prefs.getLong("interruptTime",0);
        if(elapsed>=0 && elapsed<60_000 && reason.equals(prefs.getString("interruptReason",null)))return;
        prefs.edit().putString("interruptReason",reason).putLong("interruptTime",now).apply();
    }
    private View insetSource;
    private final Runnable confirmFullscreen=()->{
        if(ended || insetSource==null || Build.VERSION.SDK_INT<30)return;
        WindowInsets latest=insetSource.getRootWindowInsets();
        if(latest!=null && !latest.isVisible(WindowInsets.Type.statusBars())) {
            immersive=true;
            if(!locked && clock!=null && prefs.getBoolean("fullscreenIsland",false))
                record("按全屏隐藏设置暂时收起");
            queue();
        }
    };
    private int safeTop;
    private final Runnable move = new Runnable() {
        @Override public void run() {
            if (!motion.moving() || ended) return;
            motion.tick();
            render();
            if(motion.moving() && !ended) main.postDelayed(this, LayoutModel.STEP_MS);
        }
    };
    private final Runnable renderLater = this::render;
    private final BroadcastReceiver power = new BroadcastReceiver() {
        public void onReceive(Context c, Intent event) {
            if (Intent.ACTION_SCREEN_OFF.equals(event.getAction())) {
                cancelRetries();
                main.removeCallbacks(renderLater);
                observeContent(false);
                clearWindows();
            } else {
                if(Intent.ACTION_SCREEN_ON.equals(event.getAction()) ||
                        Intent.ACTION_USER_PRESENT.equals(event.getAction())) {
                    cancelRetries();
                    checkingUnlock=true;
                }
                queue();
            }
        }
    };
    private void cancelRetries() {
        main.removeCallbacks(retryWindows);
        main.removeCallbacks(retryTop);
        main.removeCallbacks(retryUnlock);
        windows.reset();
        top.reset();
        unlock.reset();
        checkingUnlock=false;
    }
    private void hostChanged() {
        if(ended)return;
        if(iconHost!=null)removeIndicator();
        // A reconnect may renew the token on the very same service instance.
        if(host!=null) {
            if(!TopLayer.connected())record("顶层服务断开，尝试普通悬浮窗");
            removeClock();
        }
        main.removeCallbacks(retryTop);
        top.reset();
        main.removeCallbacks(retryWindows);
        windows.reset();
        checkingUnlock=true;
        queue();
    }
    private void observeContent(boolean active) {
        if(observing==active)return;
        observing=active;
        IslandListener.observe(active?this::queue:null);
        if(active)checkingUnlock=true;
    }
    private void sceneChanged() {
        if(ended)return;
        main.removeCallbacks(retryWindows);
        windows.reset();
        queue();
    }
    private Notification persistent() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL,"悬浮显示",NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this,0,new Intent(this,Home.class),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this,1,new Intent(this,OverlayService.class).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.status)
            .setContentTitle("浮岛正在运行").setContentText("点按调整灵动岛与三合一图标")
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,"全部关闭",stop).build()).build();
    }
    private void prepareDisplay() {
        visual=this;
        if (Build.VERSION.SDK_INT>=30) {
            Display display=getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            if(display!=null) {
                try {
                    visual=createDisplayContext(display).createWindowContext(
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
                } catch(RuntimeException e) {
                    Log.w("Island","Using default display context",e);
                }
            }
        }
        wm=visual.getSystemService(WindowManager.class);
    }
    @Override public void onCreate() {
        super.onCreate();
        prefs=Hub.prefs(this);
        startForeground(NOTIFICATION_ID,persistent());
        IntentFilter events = new IntentFilter(Intent.ACTION_SCREEN_ON);
        events.addAction(Intent.ACTION_SCREEN_OFF);
        events.addAction(Intent.ACTION_USER_PRESENT);
        events.addAction(Intent.ACTION_TIME_CHANGED);
        events.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        events.addAction(Intent.ACTION_DATE_CHANGED);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(power, events, RECEIVER_NOT_EXPORTED);
        else registerReceiver(power,events);
        TopLayer.watch(this::hostChanged);
        TopLayer.watchHome(this::sceneChanged);
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if(intent!=null && STOP.equals(intent.getAction())) {
            prefs.edit().putBoolean("island",false).putBoolean("icon",false).apply();
        }
        if(intent==null)record("系统重新启动悬浮服务");
        TopLayer.configureHome(this);
        cancelRetries();
        if(intent!=null && RESTORE.equals(intent.getAction())) {
            clearWindows();
            wm=null;
            visual=null;
        }
        checkingUnlock=true;
        render();
        return Hub.run(this) ? START_STICKY : START_NOT_STICKY;
    }
    private void queue() {
        if (ended || windows.waiting()) return;
        main.removeCallbacks(renderLater);
        main.post(renderLater);
    }
    private int dp(float d) {return Hub.dp(visual,d);}
    private void drawWindow(View view, int x,int y,int width,int height,boolean island,boolean visible) {
        boolean controls=island && ScenePolicy.allowInteraction(locked,visible,clock.interactive());
        boolean privacy=island && clock.privatePage();
        boolean elevated=island?host!=null:iconHost!=null;
        WindowManager target=island?islandManager:iconManager;
        final boolean attached = view.getParent()!=null;
        WindowManager.LayoutParams lp;
        if (attached) {
            lp = (WindowManager.LayoutParams)view.getLayoutParams();
        } else {
            int flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
            if (!controls) flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp = new WindowManager.LayoutParams(width,height,elevated?WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY:
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    flags, PixelFormat.TRANSLUCENT);
            if (Build.VERSION.SDK_INT>=30) {
                lp.setFitInsetsTypes(0);
                lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else {
                lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            lp.gravity=Gravity.TOP|Gravity.LEFT;
            view.setOnApplyWindowInsetsListener(this::onInsets);
            view.addOnAttachStateChangeListener(attachment);
        }
        // The system owns touch handling in the status bar. Keep passive overlays
        // transparent enough for Android 12+ input pass-through below it.
        float opacity=1f;
        if (!controls && !elevated && Build.VERSION.SDK_INT>=31 && y+height>(safeTop>0?safeTop:dp(24))) {
            opacity=Math.min(0.8f,getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch());
        }
        if(!visible || (island && !controls && !locked))opacity=0f;
        int flags=lp.flags;
        if(controls && clock.isExpanded())flags|=WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        else flags&=~WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        if(controls) flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if(privacy) flags|=WindowManager.LayoutParams.FLAG_SECURE;
        else flags&=~WindowManager.LayoutParams.FLAG_SECURE;
        if(attached && flags==lp.flags && lp.x==x && lp.y==y && lp.width==width && lp.height==height && lp.alpha==opacity) return;
        lp.flags=flags;
        lp.x=x; lp.y=y; lp.width=width; lp.height=height; lp.alpha=opacity;
        if (attached) target.updateViewLayout(view,lp); else target.addView(view,lp);
    }
    private WindowInsets onInsets(View v, WindowInsets in) {
        if (Build.VERSION.SDK_INT >= 30 && v==insetSource) {
            if(in.isVisible(WindowInsets.Type.statusBars())) {
                main.removeCallbacks(confirmFullscreen);
                if(immersive) {immersive=false;queue();}
            } else if(!immersive && !main.hasCallbacks(confirmFullscreen)) {
                main.postDelayed(confirmFullscreen,350);
            }
            try {
                if(wm!=null && safeTop!=systemBarHeight())queue();
            } catch(RuntimeException unavailable) {queue();}
        }
        return in;
    }
    private void observeBars(View source) {
        if(insetSource==source)return;
        main.removeCallbacks(confirmFullscreen);
        insetSource=source;
        if(source!=null) source.requestApplyInsets();
    }
    private int systemBarHeight() {
        if (Build.VERSION.SDK_INT<30) return dp(32);
        int height=wm.getCurrentWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top;
        return height>0?height:dp(32);
    }
    private void setMotion(boolean active) {
        if(motion.setMotion(active)) {
            main.removeCallbacks(move);
            if(active) main.postDelayed(move,LayoutModel.STEP_MS);
        }
    }
    private void render() {
        if(ended || windows.waiting()) return;
        if(!Hub.run(this)) {
            cancelRetries();
            clearWindows();
            stopSelf();
            return;
        }
        if(!getSystemService(PowerManager.class).isInteractive()) {
            observeContent(false);
            clearWindows();
            retryKeyguard();
            return;
        }
        boolean keyguard=getSystemService(KeyguardManager.class).isKeyguardLocked();
        if(keyguard!=locked) {
            // Never recycle a card containing unlocked data as a lock-screen view.
            clearWindows();
            locked=keyguard;
        }
        if(locked)retryKeyguard();
        String scene=ScenePolicy.scene(locked,Hub.separateHome(prefs),TopLayer.atHome());
        int profile=Hub.profile(prefs,scene);
        boolean merged=(profile&ScenePolicy.MERGED)!=0;
        boolean showIcon=(profile&ScenePolicy.ICON)!=0 && !merged;
        boolean showIsland=(profile&ScenePolicy.ISLAND)!=0;
        observeContent(!locked && showIsland);
        if(!showIsland && !showIcon) {
            clearWindows();
            return;
        }
        try {
            if(!locked && checkingUnlock) {
                checkingUnlock=false;
                main.removeCallbacks(retryUnlock);
                unlock.reset();
                try { if(observing)IslandListener.sync(this); }
                catch(RuntimeException unavailable) {
                    Log.w("Island","Listener sync unavailable during unlock",unavailable);
                }
            }
            if(wm==null)prepareDisplay();
            Point s=Hub.screen(visual);
            if(s.x<=0 || s.y<=0)throw new IllegalStateException("Display not ready");
            safeTop=systemBarHeight();
            boolean islandVisible=ScenePolicy.visible(locked,immersive,prefs.getBoolean("fullscreenIsland",false));
            boolean iconVisible=ScenePolicy.visible(locked,immersive,prefs.getBoolean("fullscreenIcon",
                    prefs.getBoolean("fullscreen",false)));
            setMotion((merged?islandVisible:showIcon && iconVisible) && prefs.getBoolean("shift",false));
            int size=Hub.iconSize(visual);
            LayoutModel.Position pos=motion.position(s.x,s.y,size,prefs.getBoolean("left",false),
                    Hub.margin(visual),Hub.iconTop(visual));
            if(showIcon) {
                TopLayer layer=locked && !top.waiting()?TopLayer.host():null;
                try { showIndicator(layer,pos,size,iconVisible); }
                catch(RuntimeException denied) {
                    if(layer==null)throw denied;
                    removeIndicator();
                    topFailure("锁屏顶层图标暂不可用");
                    showIndicator(null,pos,size,iconVisible);
                }
            } else removeIndicator();
            if(showIsland) {
                TopLayer desired=TopLayer.host();
                if(top.waiting() || (host==null && clock!=null && clock.isExpanded()))desired=null;
                // Keep the regular window alive while probing a recovered top
                // layer. A denied retry must not restart the visible carousel.
                CapsuleWindow fallback=desired!=null && host==null?clock:null;
                if(fallback!=null)clock=null;
                try {
                    showIsland(desired,s,islandVisible,merged,showIcon && iconVisible?pos:null);
                    if(desired!=null)top.success(SystemClock.uptimeMillis());
                    if(fallback!=null) {
                        fallback.release();
                        remove(fallback);
                    }
                } catch (RuntimeException denied) {
                    if(desired==null) throw denied;
                    Log.w("Island","Preferred layer unavailable, using regular overlay",denied);
                    topFailure("顶层窗口暂不可用");
                    if(fallback!=null) {
                        clock=fallback;
                        islandManager=wm;
                    }
                    showIsland(null,s,islandVisible,merged,showIcon && iconVisible?pos:null);
                }
            } else removeClock();
            observeBars(indicator!=null?indicator:clock);
            windows.success(SystemClock.uptimeMillis());
        } catch (RuntimeException ex) {
            Log.e("Island","Overlay unavailable",ex);
            windowFailure("悬浮窗口创建或更新失败");
        }
    }
    // USER_PRESENT can arrive before the final keyguard state change.
    private void retryKeyguard() {
        if(!checkingUnlock)return;
        long delay=unlock.failed(SystemClock.uptimeMillis());
        if(delay>=0)main.postDelayed(retryUnlock,delay);
    }
    private void showIndicator(TopLayer next,LayoutModel.Position pos,int size,boolean visible) {
        if(next!=iconHost)removeIndicator();
        if(indicator==null) {
            iconHost=next;
            iconManager=next==null?wm:next.getSystemService(WindowManager.class);
            indicator=new IndicatorView(next==null?visual:next);
        }
        indicator.configure(Hub.ink(this),prefs.getBoolean("percent",true));
        drawWindow(indicator,pos.x,pos.y,size,size,false,visible);
        if(next!=null)top.success(SystemClock.uptimeMillis());
    }
    private void removeIndicator() {
        remove(indicator);
        indicator=null;
        iconHost=null;
        iconManager=null;
    }
    private void topFailure(String reason) {
        record(reason+"，尝试普通悬浮窗");
        long delay=top.failed(SystemClock.uptimeMillis());
        if(delay>=0)main.postDelayed(retryTop,delay);
        removeClock();
    }
    private void lostWindow(View view,String reason) {
        if((view==clock && host!=null) || (view==indicator && iconHost!=null)) {
            if(view==indicator)removeIndicator();
            topFailure(reason);
            queue();
        } else windowFailure(reason);
    }
    private void windowFailure(String reason) {
        if(ended || windows.waiting())return;
        long delay=windows.failed(SystemClock.uptimeMillis());
        record(delay>=0?reason:reason+"，等待解锁或手动刷新");
        main.removeCallbacks(renderLater);
        clearWindows();
        wm=null;
        visual=null;
        if(delay>=0)main.postDelayed(retryWindows,delay);
    }
    // Only change the geometry during a transition. No polling, listener rebuilds
    // or new WindowManager instances on animation frames.
    private void resizeIsland() {
        if(ended || clock==null || !clock.isAttachedToWindow())return;
        try {drawWindow(clock,clock.x,clock.y,clock.w,clock.h,true,true);}
        catch(RuntimeException unavailable) {
            // updateViewLayout may already have mutated LayoutParams. A normal
            // redraw could then skip the failed resize as apparently unchanged.
            CapsuleWindow failed=clock;
            main.post(()->{ if(failed==clock)lostWindow(failed,"悬浮窗口调整大小失败"); });
        }
    }
    private void showIsland(TopLayer next,Point screen,boolean visible,boolean merged,LayoutModel.Position icon) {
        if(next!=host) removeClock();
        if(clock==null) {
            host=next;
            Context context=host==null?visual:host;
            islandManager=host==null?wm:host.getSystemService(WindowManager.class);
            clock=new CapsuleWindow(context,this::queue,this::resizeIsland);
        }
        Hub.Pill pill=new Hub.Pill(visual,screen,safeTop,host!=null || locked,merged);
        int cap=pill.limitForIcon(icon,Hub.iconSize(visual));
        clock.bind(prefs,pill,screen.x,screen.y,safeTop,host!=null,visible,motion.dx(),motion.dy(),cap,locked);
        drawWindow(clock,clock.x,clock.y,clock.w,clock.h,true,visible);
        TopLayer.setAttached(host!=null);
    }
    private void removeClock() {
        TopLayer.setAttached(false);
        if(clock!=null)clock.release();
        remove(clock);clock=null;host=null;islandManager=null;
    }
    private void remove(View v) {
        if(v==null)return;
        v.removeOnAttachStateChangeListener(attachment);
        v.setOnApplyWindowInsetsListener(null);
        if(v.getParent()==null)return;
        try { (v==clock?islandManager:v==indicator?iconManager:wm).removeViewImmediate(v); } catch (RuntimeException ignored) {}
    }
    private void clearWindows() {
        observeBars(null);
        setMotion(false);
        removeClock();
        removeIndicator();
        immersive=false; safeTop=0;
    }
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        safeTop=0;
        main.removeCallbacks(retryWindows);
        windows.reset();
        queue();
    }
    @Override public void onDestroy() {
        ended=true;
        TopLayer.watch(null);
        TopLayer.watchHome(null);
        IslandListener.observe(null);
        main.removeCallbacksAndMessages(null);
        unregisterReceiver(power);
        clearWindows();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
