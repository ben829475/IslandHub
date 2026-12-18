package dev.ben.island;

import android.app.AlertDialog;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.HashSet;

public final class Permissions extends Page {
    static Intent overlayIntent(Context c) {
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+c.getPackageName()));
    }
    static Intent listenerIntent() { return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS); }
    @Override protected void onResume() {
        super.onResume();
        IslandListener.watchConnection(this::rebuild);
        Hub.sync(this);
        rebuild();
    }
    @Override protected void onPause() {
        IslandListener.watchConnection(null);
        super.onPause();
    }
    private void launch(Intent intent) {
        try { startActivity(intent); }
        catch(RuntimeException e) {message("请在系统设置中搜索对应项目");}
    }
    private void explain(String title,String detail,Intent intent) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(detail)
                .setNegativeButton("取消",null)
                .setPositiveButton("去设置",(d,w)->launch(intent)).show();
    }
    private void listener(boolean granted) {
        if(granted) launch(listenerIntent());
        else explain("通知使用权","音乐控制与应用通知需要此权限。授权范围包括其他应用的通知内容。浮岛仅在灵动岛开启且已解锁时处理所选内容，不联网，不保存通知历史。\n\n在下一页选择「浮岛」。",listenerIntent());
    }
    private void top(boolean connected) {
        Intent settings=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        if(connected) launch(settings);
        else explain("顶层显示（可选）",
                "在「已安装的应用程序」中选择「浮岛 · 顶层显示」，可尝试让灵动岛显示在系统状态栏上方。\n\n此服务不读取窗口内容、不截图、不发送手势。仅当桌面与应用的显示规则不同时，使用窗口切换事件识别桌面，不记录应用使用历史。",settings);
    }
    private void sources(boolean promoted) {
        PackageManager pm=getPackageManager();
        java.util.List<ResolveInfo> items=new ArrayList<>(pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0));
        items.sort(new ResolveInfo.DisplayNameComparator(pm));
        ArrayList<String> names=new ArrayList<>(), packages=new ArrayList<>();
        HashSet<String> seen=new HashSet<>();
        for(ResolveInfo item:items) {
            if(item.activityInfo==null)continue;
            String name=item.activityInfo.packageName;
            if(name.equals(getPackageName()) || !seen.add(name))continue;
            names.add(item.loadLabel(pm).toString());
            packages.add(name);
        }
        if(names.isEmpty()) {launch(new Intent(Settings.ACTION_SETTINGS));return;}
        new AlertDialog.Builder(this).setTitle("选择通知来源")
            .setItems(names.toArray(new String[0]),(d,index)->{
                String pkg=packages.get(index);
                if(promoted) {
                    // Android 16+. Some builds expose only the app settings page.
                    try {
                        startActivity(new Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
                                .putExtra(Settings.EXTRA_APP_PACKAGE,pkg));
                        return;
                    } catch(RuntimeException unavailable) {
                        message("系统未提供单独的实时通知页面，已改用应用通知设置");
                    }
                }
                PlayerChannels.settings(this,pkg,null);
            })
            .setNegativeButton("取消",null).show();
    }
    private void liveTips() {
        explain("左上角的音乐和计时胶囊","在「设置 → 锁定屏幕和息屏提醒 → 实时窗 → 实时通知 → 查看全部」里，关闭「媒体播放器」或对应应用。不同机型的项目可能不同。\n\n保留应用的「允许通知」。关闭实时通知也可能移除锁屏与通知面板里的实时控件。系统投屏指示仍会保留。",new Intent(Settings.ACTION_SETTINGS));
    }
    private void restore() {
        if(!Hub.run(this)) {
            message("请先允许悬浮显示并开启至少一个模块");
            return;
        }
        message(OverlayService.restore(this)?"正在重建悬浮窗口":"系统暂未允许恢复，请检查浮岛的后台运行设置");
    }
    // Only read our own most recent system record when the user requests it.
    // Do not retain process descriptions, traces, or any other apps' data.
    private void showLastExit() {
        String detail="系统没有提供浮岛的退出记录";
        try {
            java.util.List<ApplicationExitInfo> records=getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(getPackageName(),0,1);
            if(!records.isEmpty()) {
                ApplicationExitInfo last=records.get(0);
                String reason;
                switch(last.getReason()) {
                    case ApplicationExitInfo.REASON_LOW_MEMORY: reason="系统内存不足";break;
                    case ApplicationExitInfo.REASON_CRASH:
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: reason="应用崩溃";break;
                    case ApplicationExitInfo.REASON_ANR: reason="应用无响应";break;
                    case ApplicationExitInfo.REASON_PACKAGE_UPDATED: reason="安装更新";break;
                    case ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE: reason="应用或组件状态改变";break;
                    case ApplicationExitInfo.REASON_USER_REQUESTED: reason="停止应用或系统更新应用";break;
                    case ApplicationExitInfo.REASON_USER_STOPPED: reason="用户会话已停止";break;
                    case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: reason="资源使用过多";break;
                    default: reason="其他原因（系统代码 "+last.getReason()+"）";
                }
                detail=android.text.format.DateFormat.format("MM-dd HH:mm:ss",last.getTimestamp())+" · "+reason;
            }
        } catch(RuntimeException unavailable) {detail="当前系统无法读取退出原因";}
        info("浮岛上次退出",detail+"\n\n请对照灵动岛消失的时间。安装更新也可能产生记录。窗口被隐藏时，应用进程可能仍在运行。");
    }
    private void help() {
        info("浮岛  1.8","左右滑动标签分别设置两个模块。两项都开启时默认合并。选择居中圆环会保留顶距，可能与前摄重叠。\n\n"
                +"开启自动轮播后，播放中的音乐或最新的持续活动为主画面。每隔 10 秒、1 分钟或 5 分钟插播一页，4 秒后返回。新消息立即显示约 5 秒。\n\n"
                +"关闭轮播后默认固定音乐或最新活动，活动结束后恢复时钟。开启「固定时间和日期」可沿用原来的时钟布局。开启「通知自动下拉」可在胶囊下方阅读新通知。\n\n"
                +"开启音乐控制后，从收起的胶囊向下滑可直接控制播放。关闭轮播时仍能下拉。没有音乐时下拉可查看进行中的活动或当前内容。\n\n"
                +"动态宽度会根据当前内容自动伸缩。点胶囊展开卡片，点上箭头或外部收起。普通悬浮窗贴顶时可点下沿。\n\n"
                +"想减少系统弹窗时，请保留来源应用的通知权限，在系统里仅调整弹出方式。关闭来源通知后，浮岛也可能收不到内容。One UI 的左侧活动胶囊由系统控制。\n\n"
                +"三合一图标从左下方开始显示电量。底部五点显示蜂窝信号，灰色表示弱信号或读数不可用。关闭 Pixel Shifting 可固定位置。");
    }
    @Override void populate() {
        header("权限与设置",null,true,this::help,"帮助");
        boolean overlays=Settings.canDrawOverlays(this);
        boolean listener=Hub.canListen(this);
        boolean topLayer=TopLayer.connected();
        boolean post=getSystemService(NotificationManager.class).areNotificationsEnabled();
        LinearLayout access=card();
        forward(access,"悬浮窗",overlays?"已允许在其他应用上层显示":"未开启 · 两个模块均需此权限",
                ()->launch(overlayIntent(this)));
        forward(access,"通知使用权",listener?(IslandListener.connected()?"已授权 · 监听服务已连接":"已授权 · 等待监听服务连接"):"未授权 · 用于音乐控制和应用通知",
                ()->listener(listener));
        forward(access,"辅助功能 · 顶层显示",TopLayer.description(this),
                ()->top(topLayer));
        forward(access,"常驻通知",post?"已允许发送通知":"未开启 · 用于显示运行提示",
                ()->launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        title("减少 One UI 重复提示");
        LinearLayout duplicate=card();
        forward(duplicate,"普通通知横幅","保留「允许通知」，点进通知类别，只关闭「显示为弹出窗口」",()->sources(false));
        forward(duplicate,"三星实时窗","调整左上角音乐、录音和计时等胶囊",this::liveTips);
        if(Build.VERSION.SDK_INT>=36)
            forward(duplicate,"按应用调整实时通知","打开系统的实时通知设置。三星音乐控件另见「三星实时窗」",()->sources(true));
        forward(duplicate,"播放器通知类别","对比切歌前后的播放频道",()->PlayerChannels.open(this));
        forward(duplicate,"调整左侧留白","当前 "+p.getInt("reserveLeft",0)+" px · 在「One UI 状态栏」中调整贴顶宽度",
                ()->startActivity(new Intent(this,Options.class).putExtra("reserveSettings",true)));
        hint("隐藏左上角小图标可在系统「通知 → 状态栏」里将通知风格设为「无」。保留来源应用的通知权限，浮岛才能收到消息。投屏、录屏指示由系统管理。");
        title("运行方式");
        LinearLayout general=card();
        forward(general,"分场景显示",Scenes.summary(p),()->startActivity(new Intent(this,Scenes.class)));
        forward(general,"重新显示浮岛",OverlayService.lastInterruption(this),this::restore);
        if(Build.VERSION.SDK_INT>=30)
            forward(general,"浮岛上次退出","查看系统记录的进程退出时间和原因",this::showLastExit);
        pref(general,"开机恢复","解锁后恢复上次开启的模块","boot",false);
        if(Build.VERSION.SDK_INT>=30) {
            pref(general,"全屏时隐藏灵动岛","合并显示时，圆环随灵动岛一起隐藏","fullscreenIsland",false);
            pref(general,"全屏时隐藏三合一","仅在单独显示时生效","fullscreenIcon",p.getBoolean("fullscreen",false));
        }
        hint("点「重新显示浮岛」可重建窗口，不改变已保存的设置。仅在本机保留最近一次检测到的中断时间和原因。系统限制悬浮窗或投屏隐藏通知详情时，可能没有记录。");
        forward(card(),"浮岛应用信息","查看系统对本应用的限制和权限",
                ()->launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
    }
}
