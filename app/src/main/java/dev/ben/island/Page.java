package dev.ben.island;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

abstract class Page extends Activity {
    SharedPreferences p;
    int bg, surface, ink, muted, accent, hair, tint;
    LinearLayout body, toolbar;
    ScrollView scroll;
    private final Runnable displayChanged=this::rebuild;
    @Override protected void onResume() {
        super.onResume();
        TopLayer.observeStatus(()->{
            scroll.removeCallbacks(displayChanged);
            scroll.post(displayChanged);
        });
    }
    @Override protected void onPause() {
        TopLayer.observeStatus(null);
        scroll.removeCallbacks(displayChanged);
        super.onPause();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        p=Hub.prefs(this);
        boolean dark=Hub.dark(this);
        bg=dark?0xff101615:0xffeff3f2;
        surface=dark?0xff1c2524:0xffffffff;
        ink=dark?0xffedf5f1:0xff132321;
        muted=dark?0xffaec2bc:0xff536762;
        accent=dark?0xff70e7c7:0xff006c58;
        tint=dark?0xff183c34:0xffd4f6ea;
        hair=dark?0xff30413c:0xffe8eeec;
        if (Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        LinearLayout frame=column();
        frame.setBackgroundColor(bg);
        scroll=new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        if(Build.VERSION.SDK_INT>=30) frame.setOnApplyWindowInsetsListener((v,in)->{
            Insets e=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(e.left,e.top,e.right,e.bottom);
            return in;
        });
        body=column();
        toolbar=column();
        int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(560))/2);
        toolbar.setPadding(side,dp(3),side,dp(4));
        body.setPadding(side,dp(4),side,dp(28));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        frame.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
        frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(frame);
    }
    abstract void populate();
    void rebuild() {
        rebuildAt(scroll.getScrollY());
    }
    void rebuildAt(int y) {
        toolbar.removeAllViews();
        body.removeAllViews();
        // Don't put the app's own title and permissions button under the pill.
        int clearance=0;
        int appProfile=Hub.profile(p,ScenePolicy.APP);
        if((appProfile&ScenePolicy.ISLAND)!=0 && android.provider.Settings.canDrawOverlays(this)) {
            Hub.Pill pill=Hub.preview(this,(appProfile&ScenePolicy.MERGED)!=0);
            int bar=dp(32);
            if(Build.VERSION.SDK_INT>=30) {
                bar=getWindowManager().getCurrentWindowMetrics().getWindowInsets()
                        .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()|WindowInsets.Type.displayCutout()).top;
            }
            if(pill.y<=bar+dp(54)) clearance=Math.max(0,pill.y+pill.h-bar);
            if(LayoutModel.needGrip(true,TopLayer.inUse(),p.getBoolean("grip",false),pill.y+pill.h,bar,dp(16)))
                clearance=Math.max(clearance+dp(10),dp(21));
        }
        toolbar.setPadding(toolbar.getPaddingLeft(),dp(3)+clearance,toolbar.getPaddingRight(),dp(4));
        populate();
        scroll.post(()->scroll.scrollTo(0,y));
    }
    int dp(float n) { return Hub.dp(this,n); }
    LinearLayout column() {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout line() {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    TextView text(CharSequence value,int size,int color,boolean strong) {
        TextView t=new TextView(this);
        t.setTextColor(color); t.setTextSize(size); t.setText(value);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2),1f);
        if(strong)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    GradientDrawable round(int color,int radius) {
        GradientDrawable r=new GradientDrawable();
        r.setColor(color); r.setCornerRadius(dp(radius)); return r;
    }
    void tap(View v,Runnable action) {
        v.setForeground(new RippleDrawable(ColorStateList.valueOf((accent&0xffffff)|0x24000000),
                null,round(Color.WHITE,16)));
        v.setFocusable(true);
        v.setOnClickListener(b->action.run());
    }
    TextView link(String title,Runnable action) {
        TextView a=text(title,14,accent,true);
        a.setGravity(Gravity.CENTER);
        a.setMinHeight(dp(44)); a.setMinWidth(dp(44));
        a.setPadding(dp(9),0,dp(9),0);
        tap(a,action);
        return a;
    }
    void header(String title,String caption,boolean back,Runnable extra,String extraTitle) {
        LinearLayout h=line();
        h.setPadding(dp(3),dp(7),0,dp(7));
        if(back) {
            TextView t=link("‹",this::finish);
            t.setTextSize(34);t.setContentDescription("返回");
            h.addView(t);
        }
        TextView titleView=text(title,back?23:31,ink,true);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        if(!back)titleView.setPadding(dp(3),0,0,0);
        h.addView(titleView,new LinearLayout.LayoutParams(0,-2,1));
        if(extra!=null) {
            TextView button=link(extraTitle,extra);
            if (!back) {
                button.setBackground(round(tint,18));
                button.setPadding(dp(18),dp(7),dp(18),dp(7));
                button.setMinHeight(dp(37));
            }
            h.addView(button);
        }
        toolbar.addView(h);
        if(caption!=null) {
            TextView sub=text(caption,14,muted,false);
            sub.setPadding(dp(7),0,dp(7),dp(4)); toolbar.addView(sub);
        }
    }
    void hint(String msg) {
        TextView h=text(msg,13,muted,false);
        h.setPadding(dp(8),dp(9),dp(8),0);
        body.addView(h);
    }
    void title(String s) {
        TextView h=text(s,14,accent,true);
        h.setPadding(dp(7),dp(20),0,0); body.addView(h);
    }
    LinearLayout card() {
        LinearLayout c=column();
        c.setBackground(round(surface,22));
        c.setClipToOutline(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(11);
        body.addView(c,lp);
        return c;
    }
    void divider(LinearLayout parent) {
        View d=new View(this); d.setBackgroundColor(hair);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,1);
        lp.leftMargin=lp.rightMargin=dp(17); parent.addView(d,lp);
    }
    LinearLayout row(LinearLayout parent,String name,String desc,boolean primary) {
        if(parent.getChildCount()>0) divider(parent);
        LinearLayout r=line();
        r.setPadding(dp(17),dp(primary?16:12),dp(16),dp(primary?16:12));
        r.setMinimumHeight(dp(primary?72:54));
        LinearLayout col=column();
        col.setPadding(0,0,dp(9),0);
        TextView label=text(name,primary?19:16,ink,primary);
        if(primary) label.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(label);
        if(desc!=null&&!desc.isEmpty()) {
            TextView detail=text(desc,13,muted,false);
            detail.setPadding(0,dp(4),0,0);
            col.addView(detail);
        }
        r.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        parent.addView(r);
        return r;
    }
    void forward(LinearLayout c,String name,String detail,Runnable action) {
        LinearLayout r=row(c,name,detail,false);
        TextView a=text("›",24,muted,false);
        a.setPadding(dp(4),0,dp(2),0);
        a.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(a);
        tap(r,action);
    }
    interface Change { void change(boolean on); }
    void toggle(LinearLayout parent,String label,String sub,boolean master,boolean state,Change cb) {
        LinearLayout r=row(parent,label,sub,master);
        Switch s=new Switch(this);
        s.setShowText(false); s.setSwitchMinWidth(dp(47));
        s.setContentDescription(label);
        s.setThumbTintList(ColorStateList.valueOf(0xffffffff));
        s.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{Hub.dark(this)?0xff1bbb96:0xff00856c,Hub.dark(this)?0xff526361:0xffadbcb9}));
        s.setChecked(state);
        s.setOnCheckedChangeListener((button,checked)->cb.change(checked));
        r.addView(s);tap(r,()->s.performClick());
    }
    void pref(LinearLayout c,String label,String sub,String key,boolean def) {
        toggle(c,label,sub,false,p.getBoolean(key,def),value->change(key,value));
    }
    void change(String k,boolean v) {
        p.edit().putBoolean(k,v).apply();
        Hub.sync(this); rebuild();
    }
    void info(String name,String msg) {
        new AlertDialog.Builder(this).setTitle(name).setMessage(msg).setPositiveButton("知道了",null).show();
    }
    void message(String s) {Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
