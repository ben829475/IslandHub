package dev.ben.island;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Locale;

/** Controls laid out below the camera area inside the same island window. */
final class ExpandedContent extends LinearLayout {
    private static final int MINT=0xff78efc9, SECONDARY=0xffb6c6c0;
    private static final int UP=0, PREV=1, NEXT=2, PLAY=3, PAUSE=4, SOUND=5;
    private final Runnable collapse, renew;
    private int kind;
    private Object source;
    private ImageView artwork;
    private Object coverVersion;
    private SeekBar seek;
    private TextView elapsed, noticeTitle, noticeBody;
    private ProgressBar progress;
    private boolean dragging, visible;
    private final Runnable tick=this::updatePosition;
    private static final int STEPS=10000;

    ExpandedContent(Context context, Runnable collapse, Runnable renew) {
        super(context);
        this.collapse=collapse;
        this.renew=renew;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(15),dp(2),dp(12),dp(12));
        setFocusable(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }

    void bind(int which, IslandListener.Media media, IslandListener.Notice n) {
        Object next=which==IslandRotation.MUSIC?media:n;
        if(next!=null && kind==which && source==next) {
            if(kind==IslandRotation.MUSIC)updateCover(media);
            return;
        }
        // Keep the scroll position and the actual button under the user's finger
        // when a timer, progress report or message updates under the same key.
        if(kind==which && source instanceof IslandListener.Notice
                && IslandListener.same((IslandListener.Notice)source,n)) {
            source=n;
            updateNotification(n);
            return;
        }
        removeCallbacks(tick);
        dragging=false;
        removeAllViews();
        artwork=null;coverVersion=null;seek=null;elapsed=null;
        progress=null;noticeTitle=null;noticeBody=null;
        source=next;
        kind=next==null?IslandRotation.EMPTY:which;
        if(next==null)return;
        if(kind==IslandRotation.MUSIC)music(media);
        else notification(n);
    }

    private int dp(float d) {return Hub.dp(getContext(),d);}
    private LinearLayout row(int height) {
        LinearLayout l=new LinearLayout(getContext());
        l.setGravity(Gravity.CENTER);
        l.setOrientation(HORIZONTAL);
        addView(l,new LayoutParams(-1,dp(height)));
        return l;
    }
    private TextView text(String label,int size,int color,boolean bold) {
        TextView t=new TextView(getContext());
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setFocusable(false);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    private Object current() {
        if(kind==IslandRotation.MUSIC)return IslandListener.media();
        if(kind==IslandRotation.ACTIVITY)return IslandListener.ongoing();
        if(kind==IslandRotation.NOTICE)return IslandListener.notice();
        return null;
    }
    private boolean sameSource(Object a,Object b) {
        return a==b || (a instanceof IslandListener.Notice && b instanceof IslandListener.Notice
                && IslandListener.same((IslandListener.Notice)a,(IslandListener.Notice)b));
    }
    private void action(View v,Runnable click) {
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(Color.WHITE); mask.setCornerRadius(dp(22));
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x30ffffff),null,mask));
        // Recheck the object both across the gesture and against the live listener.
        // A notification may be removed or replaced between touch-down and click.
        v.setOnTouchListener((button,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)button.setTag(source);
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL)button.setTag(null);
            return false;
        });
        v.setOnClickListener(button->{
            Object down=button.getTag();
            button.setTag(null);
            if(!button.isAttachedToWindow() || source==null || !sameSource(source,current())
                    || down!=null && !sameSource(down,source))return;
            click.run();
        });
        v.setFocusable(false);
    }
    private void close(LinearLayout header) {
        Glyph up=new Glyph(UP,"收起");
        up.setOnClickListener(v->collapse.run());
        header.addView(up,new LayoutParams(dp(40),dp(40)));
    }
    private void open() {
        if(kind==IslandRotation.MUSIC) IslandListener.openPlayer();
        else if(kind==IslandRotation.NOTICE) IslandListener.openNotice();
        else if(kind==IslandRotation.ACTIVITY) IslandListener.openOngoing();
        collapse.run();
    }
    private void openButton(LinearLayout header) {
        TextView channel=text("类别",13,SECONDARY,false);
        channel.setContentDescription("通知类别");
        channel.setGravity(Gravity.CENTER);
        action(channel,()->{
            if(kind==IslandRotation.MUSIC)PlayerChannels.open(getContext());
            else if(source instanceof IslandListener.Notice) {
                IslandListener.Notice n=(IslandListener.Notice)source;
                PlayerChannels.settings(getContext(),n.pkg,n.channel);
            }
            collapse.run();
        });
        header.addView(channel,new LayoutParams(dp(42),dp(42)));
        TextView open=text("打开",14,MINT,true);
        open.setGravity(Gravity.CENTER);
        action(open,this::open);
        header.addView(open,new LayoutParams(dp(48),dp(42)));
    }
    private void music(IslandListener.Media m) {
        LinearLayout header=row(60);
        artwork=new ImageView(getContext());
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(0xff193b32);mask.setCornerRadius(dp(11));
        artwork.setBackground(mask);
        artwork.setClipToOutline(true);
        header.addView(artwork,new LayoutParams(dp(50),dp(50)));
        updateCover(m);
        LinearLayout labels=new LinearLayout(getContext());
        labels.setOrientation(VERTICAL);
        labels.setPadding(dp(9),0,dp(4),0);
        String name=TextUtils.isEmpty(m.title)?"媒体播放":m.title;
        labels.addView(text(name,16,Color.WHITE,true));
        TextView by=text(TextUtils.isEmpty(m.artist)?(m.playing?"播放中":"已暂停"):m.artist,
                12,SECONDARY,false);
        by.setPadding(0,dp(4),0,0);
        labels.addView(by);
        header.addView(labels,new LayoutParams(0,-2,1));
        openButton(header);
        close(header);
        timeline(m);
        LinearLayout controls=row(58);
        key(controls,PREV,"上一首",m.canPrev,IslandListener::previous);
        key(controls,m.playing?PAUSE:PLAY,m.playing?"暂停":"播放",true,IslandListener::toggle);
        key(controls,NEXT,"下一首",m.canNext,IslandListener::next);
    }
    private void updateCover(IslandListener.Media m) {
        if(coverVersion==m.coverVersion)return;
        coverVersion=m.coverVersion;
        Bitmap bitmap=IslandListener.cover(m);
        artwork.setImageBitmap(bitmap);
        artwork.setForeground(bitmap==null?new android.graphics.drawable.BitmapDrawable(
                getResources(),fallbackArt()):null);
    }
    private Bitmap fallbackArt() {
        Glyph icon=new Glyph(SOUND,null);
        int size=dp(50);
        Bitmap art=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        icon.layout(0,0,size,size);
        icon.draw(new Canvas(art));
        return art;
    }
    private static String time(long ms) {
        if(ms<0)return "--:--";
        long s=ms/1000;
        return s<3600?String.format(Locale.ROOT,"%d:%02d",s/60,s%60)
                :String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60);
    }
    private void timeline(IslandListener.Media m) {
        LinearLayout line=row(42);
        elapsed=text("--:--",11,SECONDARY,false);
        int slot=dp(m.durationMs>=3600000?53:37);
        line.addView(elapsed,new LayoutParams(slot,-2));
        seek=new SeekBar(getContext());
        seek.setContentDescription("播放进度");
        seek.setMax(STEPS);
        seek.setProgressTintList(ColorStateList.valueOf(MINT));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0xff36413e));
        seek.setThumbTintList(ColorStateList.valueOf(MINT));
        seek.setEnabled(m.canSeek);
        if(!m.canSeek)seek.setThumb(null);
        seek.setOnTouchListener((bar,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_CANCEL)dragging=false;
            return false;
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private long target(int progress) {
                return Math.round(m.durationMs*(progress/(double)STEPS));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {
                dragging=bar==seek && m==current();
                renew.run();
            }
            @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser) {
                if(fromUser && dragging && bar==seek)elapsed.setText(time(target(value)));
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if(dragging && bar==seek && isShown() && m==current()) {
                    IslandListener.seek(m,target(bar.getProgress()));
                    renew.run();
                }
                dragging=false;
            }
        });
        line.addView(seek,new LayoutParams(0,-1,1));
        TextView total=text(m.durationMs>0?time(m.durationMs):"--:--",11,SECONDARY,false);
        total.setGravity(Gravity.END);
        line.addView(total,new LayoutParams(slot,-2));
        updatePosition();
    }
    private void updatePosition() {
        removeCallbacks(tick);
        if(!visible || seek==null || !isShown() || source!=IslandListener.media())return;
        IslandListener.Media m=(IslandListener.Media)source;
        if(!dragging) {
            long ms=IslandListener.positionMs(m);
            elapsed.setText(time(ms));
            seek.setProgress(ms<0 || m.durationMs<=0?0:(int)Math.round(STEPS*(ms/(double)m.durationMs)));
        }
        postDelayed(tick,500);
    }
    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible=shown;
        updatePosition();
    }
    @Override protected void onDetachedFromWindow() {
        visible=false;dragging=false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
    private void key(LinearLayout group,int shape,String label,boolean enabled,Runnable control) {
        Glyph glyph=new Glyph(shape,label);
        if(enabled) action(glyph,()->{renew.run();control.run();});
        else {glyph.setEnabled(false);glyph.setAlpha(.32f);}
        group.addView(glyph,new LayoutParams(dp(68),dp(52)));
    }
    private void notification(IslandListener.Notice n) {
        LinearLayout header=row(42);
        if(n.icon!=null) {
            ImageView icon=new ImageView(getContext());
            android.graphics.drawable.Drawable.ConstantState state=n.icon.getConstantState();
            if(state!=null)icon.setImageDrawable(state.newDrawable(getResources()).mutate());
            else icon.setImageResource(android.R.drawable.sym_def_app_icon);
            LayoutParams slot=new LayoutParams(dp(23),dp(23));
            slot.rightMargin=dp(8);
            header.addView(icon,slot);
        }
        header.addView(text(n.app,14,Color.WHITE,true),new LayoutParams(0,-2,1));
        openButton(header);
        close(header);
        progress=new ProgressBar(getContext(),null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(MINT));
        progress.setIndeterminateTintList(ColorStateList.valueOf(MINT));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(0xff36413e));
        addView(progress,new LayoutParams(-1,dp(12)));
        ScrollView scroll=new ScrollView(getContext());
        scroll.setFocusable(false);
        scroll.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN
                    || event.getActionMasked()==MotionEvent.ACTION_UP)renew.run();
            return false;
        });
        LinearLayout column=new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        column.setPadding(dp(2),dp(4),dp(10),dp(6));
        noticeTitle=text("",16,Color.WHITE,true);
        noticeTitle.setMaxLines(Integer.MAX_VALUE);noticeTitle.setEllipsize(null);
        noticeTitle.setPadding(0,0,0,dp(5));
        column.addView(noticeTitle);
        noticeBody=text("",14,SECONDARY,false);
        noticeBody.setMaxLines(Integer.MAX_VALUE);noticeBody.setEllipsize(null);
        noticeBody.setLineSpacing(dp(4),1f);
        column.addView(noticeBody);
        updateNotification(n);
        scroll.addView(column,new ScrollView.LayoutParams(-1,-2));
        addView(scroll,new LayoutParams(-1,0,1));
    }
    private void updateNotification(IslandListener.Notice n) {
        boolean hasProgress=n.indeterminate || n.progressMax>0;
        progress.setVisibility(hasProgress?VISIBLE:GONE);
        progress.setIndeterminate(n.indeterminate);
        if(hasProgress && !n.indeterminate) {
            progress.setMax(n.progressMax);
            progress.setProgress(n.progress);
        }
        String body=TextUtils.isEmpty(n.longText)?n.text:n.longText;
        if(TextUtils.equals(body,n.title))body="";
        if(TextUtils.isEmpty(body) && TextUtils.isEmpty(n.title) && !hasProgress)
            body="通知详情已隐藏或不可用";
        noticeTitle.setVisibility(TextUtils.isEmpty(n.title)?GONE:VISIBLE);
        noticeBody.setVisibility(TextUtils.isEmpty(body)?GONE:VISIBLE);
        if(!TextUtils.equals(noticeTitle.getText(),n.title))noticeTitle.setText(n.title);
        if(!TextUtils.equals(noticeBody.getText(),body))noticeBody.setText(body);
    }
    private final class Glyph extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int shape;
        private final Path triangle=new Path();
        Glyph(int shape,String desc) {
            super(ExpandedContent.this.getContext());
            this.shape=shape;
            setContentDescription(desc);
            paint.setStrokeCap(Paint.Cap.ROUND);
            triangle.moveTo(-5,-8);triangle.lineTo(8,0);triangle.lineTo(-5,8);triangle.close();
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            c.translate(getWidth()/2f,getHeight()/2f);
            float scale=dp(20)/20f;
            c.scale(scale,scale);
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(2.1f);
            if(shape==UP) {
                paint.setColor(SECONDARY);
                c.drawLine(-6,3,0,-3,paint);c.drawLine(0,-3,6,3,paint);
            } else if(shape==SOUND) {
                paint.setColor(0xff193b32);
                c.drawRoundRect(-19,-19,19,19,10,10,paint);
                paint.setColor(MINT);paint.setStrokeWidth(2.9f);
                c.drawLine(-8,-3,-8,3,paint);c.drawLine(-3,-9,-3,9,paint);
                c.drawLine(3,-5,3,5,paint);c.drawLine(8,-7,8,7,paint);
            } else if(shape==NEXT || shape==PREV) {
                if(shape==PREV)c.scale(-1,1);
                c.drawRoundRect(6,-8,9,8,1.5f,1.5f,paint);
                c.translate(-3,0);c.drawPath(triangle,paint);
            } else {
                paint.setColor(MINT);c.drawCircle(0,0,23,paint);
                paint.setColor(0xff05231b);
                if(shape==PLAY)c.drawPath(triangle,paint);
                else {
                    c.drawRoundRect(-6,-8,-1.8f,8,1.4f,1.4f,paint);
                    c.drawRoundRect(1.8f,-8,6,8,1.4f,1.4f,paint);
                }
            }
        }
    }
}
