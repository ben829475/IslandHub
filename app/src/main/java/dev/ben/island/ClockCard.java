package dev.ben.island;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Expanded clock page. The parent owns the capsule, timeout and dismissal. */
final class ClockCard extends LinearLayout {
    private static final int MINT=0xff78efc9, SECONDARY=0xffb6c6c0, GOLD=0xffffce7b;
    private static final DateTimeFormatter MINUTE=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT);
    private final TextView primary, date, timer, slogan;
    private final LinearLayout reminders;
    private final Runnable tick=this::update;
    private IslandClock wall, countdown;
    private Set<String> entries=Collections.emptySet();
    private String shownMinute;
    private boolean visible;

    ClockCard(Context c,Runnable close) {
        super(c);
        setOrientation(VERTICAL);
        setPadding(dp(15),dp(2),dp(12),dp(12));
        setFocusable(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        LinearLayout header=new LinearLayout(c);
        header.setGravity(Gravity.CENTER_VERTICAL);
        addView(header,new LayoutParams(-1,dp(46)));
        primary=label(28,Color.WHITE,true);
        primary.setFontFeatureSettings("tnum");
        primary.setMaxLines(1);
        primary.setAutoSizeTextTypeUniformWithConfiguration(16,28,1,TypedValue.COMPLEX_UNIT_DIP);
        header.addView(primary,new LayoutParams(0,-2,1));
        date=label(14,MINT,true);
        header.addView(date,new LayoutParams(-2,-2));
        View up=new View(c) {
            private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(SECONDARY);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(dp(2.1f));
                float x=getWidth()/2f,y=getHeight()/2f;
                canvas.drawLine(x-dp(6),y+dp(3),x,y-dp(3),paint);
                canvas.drawLine(x,y-dp(3),x+dp(6),y+dp(3),paint);
            }
        };
        up.setContentDescription("收起");
        up.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30ffffff),null,round(Color.WHITE,22)));
        up.setOnClickListener(v->close.run());
        header.addView(up,new LayoutParams(dp(42),dp(42)));

        ScrollView scroll=new ScrollView(c);
        scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setFillViewport(true);
        addView(scroll,new LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(c);
        body.setOrientation(VERTICAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setPadding(0,0,dp(3),0);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        timer=label(16,MINT,true);
        timer.setFontFeatureSettings("tnum");
        body.addView(timer,new LayoutParams(-1,dp(26)));
        slogan=label(14,SECONDARY,false);
        slogan.setMinHeight(dp(26));
        slogan.setPadding(0,0,0,dp(3));
        body.addView(slogan,new LayoutParams(-1,-2));
        reminders=new LinearLayout(c);
        reminders.setOrientation(VERTICAL);
        reminders.setBackground(round(0xff142520,13));
        reminders.setPadding(dp(10),dp(4),dp(10),dp(4));
        body.addView(reminders,new LayoutParams(-1,-2));
    }

    private int dp(float value) {return Hub.dp(getContext(),value);}
    private GradientDrawable round(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
    private TextView label(int size,int color,boolean bold) {
        TextView t=new TextView(getContext());
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,size);
        t.setIncludeFontPadding(false);
        t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private static void show(TextView t,String text) {
        if(!TextUtils.equals(t.getText(),text))t.setText(text);
        t.setVisibility(text.isEmpty()?GONE:VISIBLE);
    }

    void bind(SharedPreferences p) {
        // Read these separately so an active timer or slogan never replaces the date.
        wall=new IslandClock(p.getBoolean("time",true),p.getBoolean("seconds",false),
                p.getBoolean("date",true),p.getBoolean("week",false),"",0,null);
        countdown=new IslandClock(false,false,false,false,"",p.getLong("deadline",0),null);
        show(slogan,p.getString("slogan","").trim());
        Set<String> daily=p.getStringSet("daily",Collections.emptySet());
        if(!daily.equals(entries)) {
            entries=new TreeSet<>(daily);
            shownMinute=null;
        }
        update();
    }

    private void update() {
        removeCallbacks(tick);
        if(wall==null)return;
        long now=System.currentTimeMillis();
        ZoneId zone=ZoneId.systemDefault();
        IslandClock.Reading time=wall.at(now,zone), remaining=countdown.at(now,zone);
        boolean single=time.left.isEmpty();
        show(primary,single?(time.right.isEmpty()?"浮岛":time.right):time.left);
        show(date,single?"":time.right);
        timer.setTextColor(remaining.mode==IslandClock.FINISHED?GOLD:MINT);
        show(timer,remaining.mode==IslandClock.TIMER?"倒计时   "+remaining.left:
                remaining.mode==IslandClock.FINISHED?remaining.right:"");
        String minute=MINUTE.format(Instant.ofEpochMilli(now).atZone(zone));
        if(!minute.equals(shownMinute)) {
            shownMinute=minute;
            showReminders(minute);
        }
        if(visible)postDelayed(tick,Math.max(1,Math.min(time.nextMs,remaining.nextMs)));
    }

    private void showReminders(String minute) {
        reminders.removeAllViews();
        // Lead with the current or next reminder, keeping earlier entries scrollable.
        for(boolean past:new boolean[]{false,true}) {
            for(String entry:entries) {
                if(entry.length()<=6 || entry.indexOf('|')!=5)continue;
                String at=entry.substring(0,5);
                if((at.compareTo(minute)<0)!=past)continue;
                String message=entry.substring(6).trim();
                if(message.isEmpty())continue;
                boolean current=at.equals(minute);
                reminderRow((current?"正在提醒":past?"已过":"今日提醒")+"  "+at,
                        current?GOLD:past?SECONDARY:MINT,message,past?SECONDARY:Color.WHITE);
            }
        }
        if(reminders.getChildCount()==0)reminderRow("今日提醒",MINT,"暂无提醒",SECONDARY);
    }

    private void reminderRow(String title,int color,String message,int textColor) {
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(26));
        TextView heading=label(12,color,true);
        heading.setText(title);
        heading.setPadding(0,0,dp(10),0);
        row.addView(heading,new LayoutParams(-2,-2));
        TextView detail=label(14,textColor,false);
        detail.setText(message);
        detail.setPadding(0,dp(3),0,dp(3));
        row.addView(detail,new LayoutParams(0,-2,1));
        reminders.addView(row,new LayoutParams(-1,-2));
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible=shown;
        if(shown)update();
        else removeCallbacks(tick);
    }
    @Override protected void onDetachedFromWindow() {
        visible=false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
}
