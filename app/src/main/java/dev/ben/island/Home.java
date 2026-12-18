package dev.ben.island;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

public final class Home extends Page {
    private String pending;
    private int tab;
    private final int[] offsets = new int[2];
    private float startX, startY;
    private boolean tracking, swiping;
    private TextView track, previous, play, next;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if(saved!=null) {
            pending=saved.getString("waiting");
            tab=saved.getInt("tab",0);
            offsets[0]=saved.getInt("islandY",0);
            offsets[1]=saved.getInt("iconY",0);
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        offsets[tab]=scroll.getScrollY();
        out.putString("waiting",pending);
        out.putInt("tab",tab);
        out.putInt("islandY",offsets[0]);
        out.putInt("iconY",offsets[1]);
    }
    @Override protected void onResume() {
        super.onResume();
        if(pending!=null) {
            boolean ok=isExtra(pending)?Hub.canListen(this):Settings.canDrawOverlays(this);
            if(ok) p.edit().putBoolean(pending,true).apply();
            else message("尚未授权，已保持关闭");
            pending=null;
        }
        Hub.sync(this);
        rebuildAt(offsets[tab]);
        watchTransport();
        requestStatusNotice();
    }
    private void watchTransport() {
        IslandListener.watchMedia(tab==0?this::syncTransport:null);
    }
    @Override protected void onPause() {
        offsets[tab]=scroll.getScrollY();
        IslandListener.watchMedia(null);
        super.onPause();
    }
    private void requestStatusNotice() {
        if(Hub.run(this) && Build.VERSION.SDK_INT>=33 && !p.getBoolean("asked",false) &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0) {
            p.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},4);
        }
    }
    private boolean isExtra(String key) {return "music".equals(key)||"alerts".equals(key);}
    private void setFeature(String key, boolean enabled) {
        if(!enabled) {change(key,false);return;}
        boolean extra=isExtra(key);
        if(extra?!Hub.canListen(this):!Settings.canDrawOverlays(this)) {
            rebuild();
            new AlertDialog.Builder(this)
                .setTitle(extra?"允许使用通知？":"允许悬浮显示")
                .setMessage(extra
                    ?"音乐控制和应用通知共用通知使用权。系统授权范围包括其他应用的通知内容。浮岛只在灵动岛开启且已解锁时处理所选功能，不联网或保存通知历史。\n\n请在下一页选择「浮岛」。"
                    :"请在下一页找到「浮岛」并允许在其他应用上层显示。返回后将开启所选功能。")
                .setPositiveButton("去设置",(d,w)->{
                    pending=key;
                    try { startActivity(extra?Permissions.listenerIntent():Permissions.overlayIntent(this)); }
                    catch(RuntimeException unavailable) {
                        pending=null;
                        message("请在系统设置中搜索相应权限");
                    }
                }).setNegativeButton("取消",null).show();
            return;
        }
        change(key,true);
        if(!extra) requestStatusNotice();
        if(extra && !p.getBoolean("island",false)) message("已记住设置，打开灵动岛后生效");
    }
    private void options() {
        startActivity(new Intent(this,Options.class).putExtra("indicator",tab==1));
    }
    private void permissions() { startActivity(new Intent(this,Permissions.class)); }
    private void scenes(LinearLayout card) {
        forward(card,"分场景显示",Scenes.summary(p),()->startActivity(new Intent(this,Scenes.class)));
    }

    private void tabs() {
        LinearLayout strip=line();
        strip.setBackground(round(Hub.dark(this)?0xff202e2b:0xffdfe9e5,18));
        strip.setPadding(dp(4),dp(4),dp(4),dp(4));
        for(int i=0;i<2;i++) {
            final int target=i;
            boolean selected=tab==i;
            TextView t=link(i==0?"灵动岛":"三合一",()->switchTab(target));
            t.setSelected(selected);
            t.setMinHeight(dp(41));
            t.setTextSize(16);
            t.setTextColor(selected?accent:muted);
            if(selected) {
                t.setBackground(round(Hub.dark(this)?0xff304a42:surface,15));
                t.setElevation(dp(1));
            }
            strip.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        }
        toolbar.addView(strip);
    }
    private void switchTab(int target) {
        if(target==tab) return;
        offsets[tab]=scroll.getScrollY();
        tab=target;
        rebuildAt(offsets[tab]);
        watchTransport();
        body.animate().cancel();
        body.setAlpha(.7f);
        body.setTranslationX(dp(tab==1?24:-24));
        body.animate().alpha(1f).translationX(0).setDuration(180).start();
    }
    // Leave horizontal drags on switch thumbs and Android's back gesture edges alone.
    private boolean onSwitch(View v,int x,int y) {
        if(!v.isShown()) return false;
        if(v instanceof Switch) {
            Rect area=new Rect();
            return v.getGlobalVisibleRect(area)&&area.contains(x,y);
        }
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) if(onSwitch(g.getChildAt(i),x,y))return true;
        }
        return false;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) {
            startX=event.getX(); startY=event.getY();
            swiping=false;
            tracking=startX>dp(24) && startX<getWindow().getDecorView().getWidth()-dp(24)
                    && !onSwitch(body,(int)startX,(int)startY);
        }
        float dx=event.getX()-startX, dy=event.getY()-startY;
        if(tracking && event.getPointerCount()>1) tracking=false;
        if(tracking && !swiping && action==MotionEvent.ACTION_MOVE) {
            int slop=ViewConfiguration.get(this).getScaledTouchSlop();
            if(Math.abs(dy)>slop && Math.abs(dy)>=Math.abs(dx)) tracking=false;
            else if(Math.abs(dx)>Math.max(dp(14),slop) && Math.abs(dx)>1.6f*Math.abs(dy)
                    && (tab==0?dx<0:dx>0)) {
                swiping=true;
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
        }
        if(swiping) {
            if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                swiping=false;
                if(tracking && action==MotionEvent.ACTION_UP && (tab==0?-dx:dx)>dp(46))
                    switchTab(1-tab);
            }
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private void preview(LinearLayout card,boolean icon) {
        FrameLayout pad=new FrameLayout(this);
        int[] colors=icon && Hub.ink(this)==Color.WHITE
                ?new int[]{0xff1b3936,0xff2a4843}:new int[]{0xffb8e2d6,0xff9acabd};
        pad.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors));
        if(icon) {
            IndicatorView sample=new IndicatorView(this);
            sample.configure(Hub.ink(this),p.getBoolean("percent",true));
            int size=Hub.iconSize(this);
            pad.addView(sample,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        } else {
            IslandView sample=new IslandView(this);
            Hub.Pill pill=Hub.preview(this);
            sample.refresh(p,pill,0,0);
            sample.setTranslationX(pill.compact?(dp(p.getInt("width",158))-pill.w)/2f:0);
            pad.addView(sample,new FrameLayout.LayoutParams(pill.w,pill.h,Gravity.CENTER));
        }
        pad.setContentDescription(icon?"预览三合一图标，点按调整位置":"预览时钟与日期，点按调整位置");
        tap(pad,this::options);
        card.addView(pad,new LinearLayout.LayoutParams(-1,dp(70)));
    }
    private void interval(LinearLayout card) {
        divider(card);
        TextView label=text("主画面停留时间",14,muted,false);
        label.setPadding(dp(17),dp(12),0,dp(6));
        card.addView(label);
        LinearLayout r=line();
        r.setPadding(dp(12),0,dp(12),dp(12));
        card.addView(r);
        int cycle=IslandRotation.interval(p.getInt("cycle",10));
        for(int seconds:new int[]{10,60,300}) {
            boolean selected=cycle==seconds;
            String name=seconds<60?seconds+" 秒":seconds/60+" 分钟";
            TextView t=link(name,()->{
                if(selected)return;
                p.edit().putInt("cycle",seconds).apply();
                Hub.sync(this);
                rebuild();
            });
            t.setContentDescription("主画面停留时间 "+name);
            t.setSelected(selected);
            if(selected)t.setBackground(round(tint,14)); else t.setTextColor(muted);
            r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    private void island() {
        boolean enabled=p.getBoolean("island",false);
        boolean music=p.getBoolean("music",false);
        boolean alerts=p.getBoolean("alerts",false);
        boolean rotate=p.getBoolean("autoRotate",false);
        LinearLayout hero=card();
        preview(hero,false);
        toggle(hero,"开启灵动岛",null,true,enabled,on->setFeature("island",on));
        scenes(hero);
        pref(hero,"自动轮播",rotate?"优先显示正在播放的音乐，其次是最新活动。每次插播时钟或其他活动 4 秒":
                "保持当前主画面，新消息仍可临时显示",
                "autoRotate",false);
        if(rotate)interval(hero);
        else pref(hero,"固定时间和日期",Hub.fixedClock(p)?"保留时钟布局，下拉仍可控制正在播放的音乐":
                "优先固定正在播放的音乐或最新活动，结束后恢复时钟","fixedClock",false);
        forward(hero,"内容与位置","设置基础宽度、最大宽度、提醒与位置",this::options);
        pref(hero,"动态宽度","音乐和通知出现时向两侧展开，回到时钟时收窄","dynamicWidth",true);
        MergeControls.add(this,hero);
        boolean below=p.getBoolean("belowBar",false);
        boolean grip=p.getBoolean("grip",false);
        boolean top=TopLayer.inUse();
        if(!Hub.merged(this) && !below && (top || grip))toggle(hero,"避让左侧胶囊","在前摄右侧显示，给 One UI 留出空间",false,
                Hub.compact(this),on->change("compact",on));
        pref(hero,"移到状态栏下方",below?"已手动下移，关闭可恢复保存的顶距":top?"顶层显示已连接，点按可展开":
                grip?"点底部短线展开卡片":"保持保存的顶距，点按胶囊露出状态栏的下沿","belowBar",false);
        if(!below && !top)
            pref(hero,"点按手柄","显示可点按的短线。关闭时保留黑色下沿供点按。","grip",false);
        title("音乐与通知");
        LinearLayout live=card();
        toggle(live,"音乐控制",Hub.fixedClock(p)?"从胶囊下拉控制正在播放的音乐":"播放时优先显示音乐，下拉控制，音乐页横滑切歌",
                false,music,on->setFeature("music",on));
        if(music && enabled && Hub.canListen(this) && (Hub.profile(p,ScenePolicy.APP)&ScenePolicy.ISLAND)!=0) {
            transport(live);
            forward(live,"播放器通知类别","查看切歌前后的频道和系统显示设置",
                    ()->PlayerChannels.open(this));
        }
        toggle(live,"应用通知","新消息立即显示约 5 秒，点按可展开",false,alerts,on->setFeature("alerts",on));
        if(alerts) {
            pref(live,"通知自动下拉",!p.getBoolean("dropNotice",false)?"在胶囊内紧凑显示，开启后向下展开":
                    p.getBoolean("details",false)?"在胶囊下方显示新消息，点按卡片查看详情":
                    "在胶囊下方显示来源，开启「显示通知详情」后可直接看正文","dropNotice",false);
            int count=p.getStringSet("excludedApps",java.util.Collections.emptySet()).size();
            forward(live,"通知来源",count==0?"所有可接收的应用":"已排除 "+count+" 个应用",
                    ()->startActivity(new Intent(this,SourceApps.class)));
            pref(live,"显示通知详情","显示标题和正文。投屏时含详情的整条浮岛可能被遮黑。","details",false);
            if(!p.getBoolean("details",false))pref(live,"仅展开时显示详情",
                    "收起只显示来源，点开后可阅读正文","expandedDetails",false);
            pref(live,"包含静默通知",null,"quiet",true);
            if(!Hub.fixedClock(p))pref(live,"持续活动","没有音乐播放时，优先显示最新的导航、录音、计时或下载","ongoing",true);
        }
        if((music || alerts) && !Hub.canListen(this))
            forward(live,"需要通知使用权","前往权限页管理",this::permissions);
        title("时钟与日历");
        LinearLayout clock=card();
        pref(clock,"显示时间",null,"time",true);
        if(p.getBoolean("time",true)) pref(clock,"显示秒数",null,"seconds",false);
        pref(clock,"显示日期",null,"date",true);
        pref(clock,"显示星期",null,"week",false);
    }
    private void transport(LinearLayout card) {
        LinearLayout r=line();
        r.setPadding(dp(17),0,dp(12),dp(6));
        track=text("",13,muted,false);
        track.setSingleLine();
        track.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(track,new LinearLayout.LayoutParams(0,-2,1));
        previous=link("上首",IslandListener::previous);
        play=link("播放",IslandListener::toggle);
        next=link("下首",IslandListener::next);
        previous.setContentDescription("上一首");
        next.setContentDescription("下一首");
        r.addView(previous);r.addView(play);r.addView(next);
        card.addView(r);
        syncTransport();
    }
    private void available(TextView key,boolean on) {
        key.setEnabled(on);
        key.setAlpha(on?1f:.42f);
    }
    // Only player callbacks and rebuilding the controls refresh this row.
    private void syncTransport() {
        if(track==null)return;
        IslandListener.Media m=IslandListener.media();
        String label=m==null?"暂无播放":m.title;
        String action=m!=null && m.playing?"暂停":"播放";
        if(!TextUtils.equals(track.getText(),label)) track.setText(label);
        if(!TextUtils.equals(play.getText(),action)) play.setText(action);
        available(previous,m!=null && m.canPrev);
        available(next,m!=null && m.canNext);
        available(play,m!=null);
    }
    private void indicator() {
        boolean enabled=p.getBoolean("icon",false);
        boolean shift=p.getBoolean("shift",false);
        LinearLayout hero=card();
        boolean merging=Hub.merged(this) && !Hub.standaloneIcon(p);
        preview(hero,!merging);
        toggle(hero,"开启三合一图标",null,true,enabled,on->setFeature("icon",on));
        scenes(hero);
        MergeControls.add(this,hero);
        forward(hero,"位置、大小与颜色",merging?"圆环 "+Hub.iconSize(this)+" px · 合并时跟随灵动岛":
            (p.getBoolean("left",false)?"靠左":"靠右")+"   ·   边距 "+Hub.margin(this)
            +" px   ·   顶距 "+Hub.iconTop(this)+" px",this::options);
        LinearLayout display=card();
        pref(display,"显示电量数字",null,"percent",true);
        toggle(display,"Pixel Shifting",shift?"每分钟移动一次，每轴最多 1 px":"固定在保存的位置",false,
                shift,on->change("shift",on));
        hint("外圈长弧表示电量，底部五点显示蜂窝信号，中央图案显示 Wi-Fi 信号。");
    }
    @Override void populate() {
        track=previous=play=next=null;
        header("浮岛",null,false,this::permissions,"权限");
        tabs();
        if(!Settings.canDrawOverlays(this)) {
            LinearLayout access=card();
            access.setBackground(round(tint,22));
            forward(access,"允许悬浮显示","前往权限页开启",this::permissions);
        }
        if(tab==0) island(); else indicator();
    }
}
