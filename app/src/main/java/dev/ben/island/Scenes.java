package dev.ben.island;

import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.LinearLayout;
import android.widget.TextView;

import static dev.ben.island.ScenePolicy.*;

/** The two Home switches always take precedence over a saved scene. */
public final class Scenes extends Page {
    private static String label(int mode) {
        switch(mode) {
            case ISLAND: return "仅灵动岛";
            case ICON: return "仅三合一";
            case BOTH: return "分开显示";
            case BOTH|MERGED: return "合并显示";
            default: return "隐藏";
        }
    }
    static String summary(SharedPreferences p) {
        return "锁屏"+label(Hub.profile(p,LOCK))+" · 桌面"+label(Hub.profile(p,HOME))
                +" · 应用"+label(Hub.profile(p,APP));
    }

    @Override protected void onResume() {
        super.onResume();
        rebuild();
    }

    @Override void populate() {
        header("分场景显示",null,true,null,null);
        int master=Hub.masters(p);
        hint(master==BOTH?"两个模块的总开关都已开启。各场景可单独隐藏一个模块或调整合并方式。":
                master==0?"请先在首页开启需要的模块。这里的选择会保留。":
                "首页的"+(master==ISLAND?"三合一":"灵动岛")+"总开关已关闭，该模块在所有场景中隐藏。");
        hint("仅当桌面与应用规则不同时，顶层显示服务会根据窗口切换事件识别桌面。不读取窗口文字，不保存使用记录。");
        if(Hub.separateHome(p) && !TopLayer.connected())
            forward(card(),"启用桌面识别","请到「权限」开启「辅助功能 · 顶层显示」。未连接时桌面沿用应用设置。",
                    ()->startActivity(new Intent(this,Permissions.class)));
        profile(LOCK,"亮屏锁屏");
        hint("锁屏只显示时钟日期或圆环，不展示通知、音乐、标语或提醒，不能点按。息屏时全部隐藏。部分系统会限制锁屏悬浮窗。");
        profile(HOME,"桌面");
        profile(APP,"应用内");
        hint("仅显示三合一时沿用它的独立位置和颜色。双开时可跟随首页设置，也可为这个场景单独选择布局。全屏隐藏设置仍适用于解锁后的页面。");
    }
    private void profile(String scene,String title) {
        boolean unlocked=!LOCK.equals(scene);
        int allowed=Hub.allowed(p,scene);
        int actual=Hub.profile(p,scene);
        LinearLayout c=card();
        LinearLayout heading=line();
        heading.setPadding(dp(17),dp(14),dp(16),dp(12));
        heading.addView(text(title,18,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView status=text(label(actual),13,actual==0?muted:accent,true);
        status.setPadding(dp(10),dp(5),dp(10),dp(5));
        if(actual!=0)status.setBackground(round(tint,14));
        heading.addView(status);
        c.addView(heading);
        pref(c,"灵动岛",null,scene+"Island",unlocked);
        pref(c,"三合一图标",null,scene+"Icon",unlocked);
        if(allowed!=BOTH)return;
        String[] modes={"跟随首页","合并","分开"};
        int mode=p.getInt(scene+"Layout",FOLLOW);
        LinearLayout choices=line();
        choices.setPadding(dp(12),0,dp(12),dp(12));
        for(int i=0;i<modes.length;i++) {
            int next=i;
            TextView option=link(modes[i],()->{
                if(mode==next)return;
                p.edit().putInt(scene+"Layout",next).apply();
                Hub.sync(this);
                rebuild();
            });
            option.setSelected(i==mode);
            option.setContentDescription(title+"双开时"+modes[i]);
            if(i==mode)option.setBackground(round(tint,14)); else option.setTextColor(muted);
            choices.addView(option,new LinearLayout.LayoutParams(0,-2,1));
        }
        c.addView(choices);
    }
}
