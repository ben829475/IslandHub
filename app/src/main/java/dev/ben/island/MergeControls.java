package dev.ben.island;

import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared by both modules. The merge preference never changes either master switch. */
final class MergeControls {
    private MergeControls() {}

    static void add(Page page, LinearLayout card) {
        boolean merge=page.p.getBoolean("merge",true);
        boolean both=page.p.getBoolean("island",false) && page.p.getBoolean("icon",false);
        String description="将三合一圆环放进灵动岛";
        if(merge) description=both?"黑框居中，圆环大小沿用三合一设置"
                :"开启灵动岛和三合一图标后生效";
        page.toggle(card,"合并显示",description,false,merge,on->page.change("merge",on));
        if(!merge)return;

        String[] labels={"左侧","居中","右侧"};
        int saved=page.p.getInt("ringSide",MergedLayout.CENTER);
        int selected=saved>=0 && saved<labels.length?saved:MergedLayout.CENTER;
        page.row(card,"圆环位置",selected==1?"居中时保留顶距，允许与前摄重叠":null,false);

        // Use a separate full-width row so the label never competes with the buttons.
        LinearLayout strip=page.line();
        strip.setBackground(page.round(page.bg,18));
        int pad=page.dp(4);
        strip.setPadding(pad,pad,pad,pad);
        for(int i=0;i<labels.length;i++) {
            final int side=i;
            TextView button=page.link(labels[i],()->{
                if(side==selected)return;
                page.p.edit().putInt("ringSide",side).apply();
                Hub.sync(page);
                page.rebuild();
            });
            button.setContentDescription("圆环"+labels[i]);
            button.setSelected(side==selected);
            button.setMinHeight(page.dp(48));
            button.setPadding(page.dp(2),pad,page.dp(2),pad);
            if(side==selected)button.setBackground(page.round(page.tint,14));
            else button.setTextColor(page.muted);
            strip.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        }
        LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-1,-2);
        bounds.setMargins(page.dp(17),0,page.dp(16),page.dp(14));
        card.addView(strip,bounds);
    }
}
