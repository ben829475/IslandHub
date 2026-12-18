package dev.ben.island;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.TreeSet;

/** Compare the visible media channels with the first sample in this screen only. */
public final class PlayerChannels extends Page {
    private String owner;
    private TreeSet<String> first;
    private final Runnable update=()->{pending=false;rebuild();};
    private boolean active,pending;

    static void open(Context c) {
        try {c.startActivity(new Intent(c,PlayerChannels.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(RuntimeException ignored) { Toast.makeText(c,"请从浮岛首页查看播放器通知类别",Toast.LENGTH_SHORT).show(); }
    }
    static void settings(Context c,String pkg,String id) {
        if(!TextUtils.isEmpty(id))try {
            c.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,pkg)
                    .putExtra(Settings.EXTRA_CHANNEL_ID,id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        } catch(RuntimeException ignored) {}
        try {
            c.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch(RuntimeException ignored) {
            Toast.makeText(c,"请在系统通知设置中选择对应应用",Toast.LENGTH_SHORT).show();
        }
    }
    @Override protected void onResume() {
        super.onResume();
        active=true;
        IslandListener.watchChannels(()->{
            if(active && !pending){pending=true;scroll.postDelayed(update,450);}
        });
        rebuild();
    }
    @Override protected void onPause() {
        active=pending=false;
        IslandListener.watchChannels(null);
        scroll.removeCallbacks(update);
        super.onPause();
    }
    @Override protected void onStop() {
        owner=null;first=null;
        super.onStop();
    }
    @Override void populate() {
        header("播放通知",null,true,this::rebuild,"刷新");
        IslandListener.PlayerInfo info=IslandListener.playerInfo();
        if(info==null) {
            row(card(),"没有可用的播放器","请开启灵动岛和音乐控制，并在播放器中播放音乐。",false);
        } else {
            LinearLayout app=card();
            LinearLayout track=row(app,info.label,info.track,true);
            IslandListener.Media current=IslandListener.media();
            if(current!=null && current.canNext)track.addView(link("下一首",()->{
                if(current==IslandListener.media())IslandListener.next();
            }));
            forward(app,"应用通知设置","查看实时通知或全部通知类别",()->settings(this,info.pkg,null));
            title("当前可识别的播放频道");
            LinearLayout live=card();
            if(info.unavailable) {
                row(live,"暂时无法查询","请确认通知使用权和监听服务已连接",false);
            } else {
                if(!info.pkg.equals(owner)) {
                    owner=info.pkg;
                    first=new TreeSet<>(info.channels);
                }
                if(info.channels.isEmpty())
                    row(live,"未找到匹配的播放通知","媒体会话仍可用。系统胶囊仍可能显示。",false);
                for(String id:info.channels)
                    forward(live,id,"查看此频道的系统设置",()->settings(this,info.pkg,id));
                String baseline=first.isEmpty()?"未找到匹配频道":TextUtils.join("、",first);
                String result=first.equals(info.channels)?"与首次检测一致":"与首次检测不同";
                row(live,result,"首次检测为 "+baseline,false);
            }
            hint("保持本页打开，切换歌曲后观察频道是否改变。比较结果只在本页临时保留。");
        }
        title("One UI 左上角音乐胶囊");
        row(card(),"单独检查实时通知","到「设置 → 锁定屏幕和息屏提醒 → 实时窗 → 实时通知 → 查看全部」调整媒体播放器或对应应用，保留「允许通知」。这也可能影响锁屏。",false);
        hint("音乐卡使用系统媒体会话。切歌时系统可能重新显示胶囊。关闭普通通知频道会影响该类通知，无法保证隐藏系统胶囊。");
    }
}
