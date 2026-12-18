package dev.ben.island;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.icu.text.BreakIterator;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.view.MotionEvent;
import android.text.TextUtils;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import static dev.ben.island.IslandRotation.*;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One content slot. Measurement for resizing is independent of the animated bounds. */
public final class IslandView extends FrameLayout {
    private static final int MINT = 0xff71f1cb, WHITE = 0xfffafcff, GOLD = 0xffffce7b;
    private final Paint shell = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final ValueAnimator enter = ValueAnimator.ofFloat(0f, 1f);
    private final PowerManager power;
    private final List<String> pages = new ArrayList<>();
    private final Runnable tick = () -> update(true);
    private final Runnable reflow = () -> {
        pages.clear();
        update(false);
    };
    private IslandClock clock = new IslandClock(true, "", 0, null);
    private IslandClock.Reading current;
    private String right = "";
    private float progress = 1f;
    private boolean fadeLeft, fadeRight;
    private long pageStart;
    private int bannerIndex=-1;
    private boolean listening, compact;
    private MergedLayout merged;
    private IndicatorView ring;
    private final IslandRotation rotation=new IslandRotation();
    private int page, secondsPerPage=10;
    private boolean autoRotate,livePages,locked;
    private IslandListener.Media song;
    private IslandListener.Notice notice, ongoing;
    private long activitySerial;
    private boolean pressed, secure, touch;
    private float downX, downY;
    private int downPage;
    private Object downSource;
    private Runnable stateChanged;
    private Runnable onExpand;
    private int pinned;
    void onExpand(Runnable click) {
        onExpand=click;
        setOnClickListener(click==null?null:v->click.run());
        setClickable(click!=null);
    }
    void pin(int slot) {
        if(locked)return;
        if (pinned==slot) return;
        pinned=slot;
        if(slot==MUSIC)song=IslandListener.media();
        if(slot==NOTICE)notice=IslandListener.notice();
        if(pinned==0) rotation.resume();
        update(false);
    }
    int target() {
        return locked?EMPTY:IslandRotation.card(page,song!=null,ongoing!=null,notice!=null);
    }
    void listen(Runnable cb) { stateChanged=cb; }
    boolean interactive() { return touch; }
    boolean privatePage() { return secure; }
    private IslandListener.Notice shownNotice() { return page==NOTICE ? notice : page==ACTIVITY ? ongoing : null; }
    private Object source() { return page==MUSIC?song:shownNotice(); }
    // Synthetic content is confined to the settings preview. It never reaches
    // the notification listener, media sessions or the system notification tray.
    void demo(int kind) {
        if(stateChanged!=null) return;
        song=null;notice=ongoing=null;
        pinned=kind==CLOCK?EMPTY:kind;
        if(kind==MUSIC) {
            song=new IslandListener.Media();
            song.title="海风吹过的午后";
            song.artist="浮岛";
            song.playing=song.canNext=song.canPrev=true;
        } else if(kind==NOTICE || kind==ACTIVITY) {
            IslandListener.Notice n=new IslandListener.Notice();
            n.preview=true;
            n.icon=getContext().getDrawable(R.mipmap.hub);
            if(kind==NOTICE) {
                n.app="消息";n.title="周末出行";n.text="明早九点在地铁站见，记得带相机。";
                notice=n;
            } else {
                n.app="文件";n.title="正在下载";n.text="";
                n.progressMax=100;n.progress=68;
                ongoing=n;
            }
        }
    }
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) pause();
            else update(false);
        }
    };

    public IslandView(Context context) {
        super(context);
        setWillNotDraw(false);
        power = context.getSystemService(PowerManager.class);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextAlign(Paint.Align.CENTER);
        label.setFontFeatureSettings("tnum");
        enter.setDuration(210);
        enter.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
    }

    void arrange(MergedLayout m) {
        if(merged==null ? m!=null : m==null || m.rightStart!=merged.rightStart || m.rightEnd!=merged.rightEnd)
            scheduleReflow();
        merged=m;
        if(m!=null) {
            if(ring==null) {
                ring=new IndicatorView(getContext());
                ring.setClickable(false);
                addView(ring);
            }
            LayoutParams lp=(LayoutParams)ring.getLayoutParams();
            if(lp.width!=m.size || lp.leftMargin!=m.ringX || lp.topMargin!=m.ringY) {
                lp=new LayoutParams(m.size,m.size,Gravity.LEFT|Gravity.TOP);
                lp.leftMargin=m.ringX;lp.topMargin=m.ringY;ring.setLayoutParams(lp);
            }
        } else if(ring!=null) {
            removeView(ring);
            ring=null;
        }
    }
    void refresh(SharedPreferences prefs,Hub.Pill pill,int dx,int dy) {
        refresh(prefs,pill,dx,dy,false,false);
    }
    void refresh(SharedPreferences prefs,Hub.Pill pill,int dx,int dy,boolean lockScreen,boolean drop) {
        if(lockScreen!=locked) {
            locked=lockScreen;
            pressed=false;
            downSource=null;
            pinned=EMPTY;
            rotation.resume();
            pages.clear();
            bannerIndex=-1;
            enter.cancel();
            progress=1f;
        }
        if(compact!=pill.compact) {compact=pill.compact;pages.clear();}
        arrange(pill.ringAt(Math.max(pill.w,getWidth())));
        if(ring!=null) {
            ring.configure(WHITE,prefs.getBoolean("percent",true));
            ring.setTranslationX(dx);
            ring.setTranslationY(dy);
        }
        boolean rotate=!locked && prefs.getBoolean("autoRotate",false);
        livePages=!locked && !Hub.fixedClock(prefs);
        int interval=IslandRotation.interval(prefs.getInt("cycle",10));
        if(rotate!=autoRotate || interval!=secondsPerPage) {
            pages.clear();
            bannerIndex=-1;
        }
        autoRotate=rotate;
        secondsPerPage=interval;
        if(stateChanged!=null) {
            song=!locked && (livePages || pinned==MUSIC) && prefs.getBoolean("music",false)?IslandListener.media():null;
            notice=!locked && !drop && prefs.getBoolean("alerts",false)?IslandListener.notice():null;
            ongoing=livePages && prefs.getBoolean("alerts",false) && prefs.getBoolean("ongoing",true)
                    ?IslandListener.ongoing():null;
            long serial=IslandListener.activitySerial();
            if(serial!=activitySerial && ongoing!=null)rotation.prefer(ACTIVITY);
            activitySerial=serial;
        }
        boolean date=prefs.getBoolean("date",true),week=prefs.getBoolean("week",false);
        boolean time=prefs.getBoolean("time",true) || (locked && !date && !week);
        clock = new IslandClock(time,prefs.getBoolean("seconds",false),date,week,
                locked?"":prefs.getString("slogan", ""),locked?0L:prefs.getLong("deadline", 0L),
                locked?null:prefs.getStringSet("daily", Collections.emptySet()));
        update(!locked);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            getContext().registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            getContext().registerReceiver(receiver, filter);
        }
        listening = true;
        update(false);
    }

    @Override protected void onDetachedFromWindow() {
        pause();
        if (listening) getContext().unregisterReceiver(receiver);
        listening = false;
        super.onDetachedFromWindow();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) update(false);
        else pause();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        scheduleReflow();
    }

    // A long slogan needs a new pagination timer after its first real measurement.
    // Wait for the end of a resize burst instead of segmenting text every frame.
    private void scheduleReflow() {
        if(current==null || current.banner==IslandClock.DATE)return;
        removeCallbacks(reflow);
        if(listening && isShown())postDelayed(reflow,65);
        else pages.clear();
    }

    private void pause() {
        removeCallbacks(reflow);
        removeCallbacks(tick);
        enter.cancel();
        progress = 1f;
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
    private float padding() { return Math.min(dp(9f), getHeight() * .285f); }

    // The empty area in the center has the full capsule height as its diameter.
    private float lane() {
        if(merged!=null)return Math.max(1,merged.leftEnd-merged.leftStart);
        return Math.max(1f,(getWidth()-getHeight())/(compact?1f:2f)-padding());
    }
    private float rightLane() {return merged==null?lane():Math.max(1,merged.rightEnd-merged.rightStart);}
    private float fontSize() { return Math.min(dp(13f), getHeight() * .43f); }

    private int measureLabel(String text,float size) {
        if(TextUtils.isEmpty(text))return 0;
        label.setTextSize(size);
        return (int)Math.ceil(label.measureText(text)+dp(4));
    }
    private String primaryText(IslandListener.Notice n) {
        String value=n.preview?(TextUtils.isEmpty(n.title)?n.text:n.title):"";
        if(!TextUtils.isEmpty(value))return value;
        return page==NOTICE?"新通知":"进行中";
    }
    private boolean doubleLine(IslandListener.Notice n,float height) {
        return n.preview && !TextUtils.isEmpty(n.title) && !TextUtils.isEmpty(n.text)
                && !n.title.equals(n.text) && height>=dp(28);
    }
    private String progressText(IslandListener.Notice n) {
        if(!n.preview || n.progressMax<=0 || n.indeterminate)return null;
        return Math.min(100,Math.max(0,Math.round(n.progress*100f/n.progressMax)))+"%";
    }
    int desiredWidth(Hub.Pill pill) {
        if(pill.widths.maximum==pill.w)return pill.w;
        float h=pill.h, font=Math.min(dp(13),h*.43f);
        int l,r,extra;
        IslandListener.Notice n=shownNotice();
        if(page==MUSIC && song!=null) {
            l=measureLabel(song.title,font*.94f);
            r=(int)dp(72);
            if(compact){l+=(int)dp(22);r=0;}
            extra=32;
        } else if(n!=null) {
            String percent=progressText(n);
            float size=doubleLine(n,h)?Math.min(dp(12),h*.325f):font*.91f;
            l=measureLabel(n.app,font*.9f)+(n.icon==null||compact?0:(int)dp(20));
            r=measureLabel(primaryText(n),size);
            if(percent!=null)r=Math.max((int)dp(80),Math.min(r,(int)dp(100))+measureLabel("100%",font*.82f));
            else if(doubleLine(n,h))r=Math.max(r,measureLabel(n.text,size));
            extra=page==NOTICE?32:24;
        } else if(page==CLOCK && current!=null &&
                (current.banner!=IslandClock.DATE || current.mode!=IslandClock.TIME)) {
            l=measureLabel(current.left,font);
            r=measureLabel(current.right,font*.94f);
            extra=16;
        } else return pill.w;
        return pill.fit(l,r,(int)dp(compact?extra/2:extra),Math.round(dp(8)));
    }

    /** Page long banners at grapheme boundaries so a single emoji never gets split. */
    private void paginate(IslandClock.Reading next) {
        pages.clear();
        String text = next.right;
        label.setTextSize(fontSize() * .81f);
        if (next.banner == IslandClock.DATE || getWidth() <= 0 || label.measureText(text) <= rightLane()) {
            pages.add(text);
            return;
        }
        if(!autoRotate) {
            pages.add(TextUtils.ellipsize(text,new android.text.TextPaint(label),rightLane(),
                    TextUtils.TruncateAt.END).toString());
            return;
        }
        BreakIterator glyphs = BreakIterator.getCharacterInstance();
        glyphs.setText(text);
        int start = glyphs.first(), end = start;
        for (int p = glyphs.next(); p != BreakIterator.DONE; p = glyphs.next()) {
            if (end > start && label.measureText(text, start, p) > rightLane()) {
                pages.add(text.substring(start, end));
                start = end;
            }
            end = p;
        }
        pages.add(text.substring(start));
    }

    private void update(boolean animate) {
        removeCallbacks(tick);
        boolean active=listening && isShown() && getWindowVisibility()==VISIBLE && power.isInteractive();
        long wall=System.currentTimeMillis();
        IslandClock.Reading next=clock.at(wall, ZoneId.systemDefault());
        long now=SystemClock.uptimeMillis();
        int lastPage=page;
        int beforeTurn=rotation.turns();
        boolean playing=livePages && song!=null && song.activePlayback;
        int activities=livePages && ongoing!=null?IslandListener.ongoingCount():0;
        boolean hasDefault=!next.left.isEmpty() || !next.right.isEmpty() ||
                (merged!=null && !playing && activities==0);
        // A short message can use the header without tearing down playback
        // controls while a user is seeking or changing tracks.
        if(pinned!=EMPTY)page=notice!=null && stateChanged!=null?NOTICE:pinned;
        else page=rotation.select(now,secondsPerPage,autoRotate,hasDefault,playing,activities,
                    notice!=null,next.mode==IslandClock.FINISHED || next.banner==IslandClock.REMINDER);
        if(page==ACTIVITY && beforeTurn!=rotation.turns() && stateChanged!=null) {
            IslandListener.selectOngoing(rotation.activityIndex());
            ongoing=IslandListener.ongoing();
        }
        IslandListener.Notice n=shownNotice();
        boolean isPrivate=n!=null && n.preview && (!TextUtils.isEmpty(n.title)||!TextUtils.isEmpty(n.text)
                || n.progressMax>0 || n.indeterminate);
        boolean interactive=target()!=EMPTY;
        boolean pageChanged=lastPage!=page || beforeTurn!=rotation.turns();
        boolean clockChanged=page==CLOCK && current!=null && (next.mode!=current.mode ||
                next.banner!=current.banner || !TextUtils.equals(current.right,next.right));
        if(secure!=isPrivate || touch!=interactive || pageChanged || clockChanged) {
            secure=isPrivate;
            touch=interactive;
            if(stateChanged!=null) stateChanged.run();
        }
        boolean bannerChanged=current==null || current.banner!=next.banner || !current.right.equals(next.right);
        if(bannerChanged || pages.isEmpty())paginate(next);
        if(bannerChanged)bannerIndex=-1;
        // Advance one segment per visible clock slot. Resizing and time spent
        // showing other cards must not reset or skip parts of a long slogan.
        long pageMs=secondsPerPage*1000L;
        if(page==CLOCK && (bannerIndex<0 || lastPage!=CLOCK || (pages.size()>1 && now-pageStart>=pageMs))) {
            bannerIndex++;
            pageStart=now;
        }
        String text=pages.get(Math.max(0,bannerIndex)%pages.size());
        boolean newPage=lastPage!=page || page==ACTIVITY && pageChanged && activities>1;
        boolean leftChanged=newPage || current!=null && current.mode!=next.mode;
        boolean rightChanged=newPage || current!=null && (current.banner!=next.banner || !right.equals(text));
        current=next;
        right=text;
        if(active && animate && (newPage || page==CLOCK && (leftChanged||rightChanged))) {
            enter.cancel(); fadeLeft=leftChanged; fadeRight=rightChanged;enter.start();
        }
        invalidate();
        if(active) {
            long delay=clock.nextDelay(wall,next,page==CLOCK);
            if(pinned==EMPTY && autoRotate)delay=Math.min(delay,rotation.delay(now));
            if(autoRotate && page==CLOCK && pages.size()>1)delay=Math.min(delay,pageMs-(now-pageStart));
            if(delay!=Long.MAX_VALUE)postDelayed(tick,Math.max(1,delay));
        }
    }
    @Override protected void onDraw(Canvas c) {
        float w=getWidth(),h=getHeight(),r=h/2f;
        if(current==null || w<=h || page==EMPTY) return;
        shell.setStyle(Paint.Style.FILL);shell.setColor(0xff000000);
        c.drawRoundRect(0,0,w,h,r,r,shell);
        shell.setStyle(Paint.Style.STROKE);
        shell.setStrokeWidth(dp(.7f));
        shell.setColor(page==CLOCK && current.mode==IslandClock.FINISHED?GOLD:0x30ffffff);
        float inset=shell.getStrokeWidth()/2;
        c.drawRoundRect(inset,inset,w-inset,h-inset,r-inset,r-inset,shell);
        float center=merged==null?padding()+lane()/2f:merged.leftCenter();
        float second=merged==null?w-center:merged.rightCenter();
        if(compact) {
            compactPage(c,w-center,h);
            return;
        }
        if(page==MUSIC && song!=null) {
            c.save();c.translate(0,dp(2.5f)*(1-progress));
            fit(c,song.title,center,WHITE,progress,fontSize()*.94f,lane());
            float step=rightLane()/3f;
            float mid=second;
            if(song.canPrev) skip(c,mid-step,-1);
            if(song.canNext) skip(c,mid+step,1);
            shell.setStyle(Paint.Style.FILL);
            shell.setColor(MINT);
            float radius=Math.min(h*.32f,step*.49f);
            c.drawCircle(mid,r,radius,shell);
            shell.setColor(0xff001612);
            if(song.playing) {
                for(float x:new float[]{-.31f,.10f}) {
                    c.drawRoundRect(mid+x*radius,r-radius*.4f,mid+(x+.21f)*radius,r+radius*.4f,
                        dp(.6f),dp(.6f),shell);
                }
            } else triangle(c,mid+radius*.06f,r,radius*.49f);
            c.restore();
            return;
        }
        IslandListener.Notice n=shownNotice();
        if(n!=null) {
            float iconW=0;
            Drawable icon=n.icon;
            if(icon!=null) {
                int s=Math.round(Math.min(h*.56f,lane()*.32f));
                int x=Math.round(center-lane()/2),y=(getHeight()-s)/2;
                icon.setBounds(x,y,x+s,y+s);icon.draw(c);
                iconW=s+dp(3);
            }
            fit(c,n.app,center+iconW/2,WHITE,progress,fontSize()*.9f,lane()-iconW);
            String primary=primaryText(n);
            String percent=progressText(n);
            if(percent!=null) {
                float room=rightLane(),start=second-room/2;
                float badge=Math.min(dp(32),room*.48f);
                c.save();c.translate(0,-h*.10f);
                fit(c,primary,second-badge/2,WHITE,progress,fontSize()*.82f,room-badge);
                fit(c,percent,start+room-badge/2,MINT,progress,fontSize()*.82f,badge);
                c.restore();
                float y=h*.72f, radius=dp(1.2f);
                shell.setStyle(Paint.Style.FILL);
                shell.setColor(0xff31413c);
                c.drawRoundRect(start,y,start+room,y+2*radius,radius,radius,shell);
                shell.setColor(MINT);
                float done=Math.min(1f,Math.max(0f,(float)n.progress/n.progressMax));
                if(done>0)c.drawRoundRect(start,y,start+room*done,y+2*radius,radius,radius,shell);
            } else if(doubleLine(n,h)) {
                float size=Math.min(dp(12),h*.325f);
                c.save(); c.translate(0,-h*.194f);
                fit(c,primary,second,MINT,progress,size,rightLane());
                c.translate(0,h*.388f);
                fit(c,n.text,second,WHITE,progress,size,rightLane()); c.restore();
            } else fit(c,primary,second,MINT,progress,fontSize()*.91f,rightLane());
            return;
        }
        int primary=current.mode==IslandClock.TIME?WHITE:current.mode==IslandClock.TIMER?MINT:GOLD;
        int secondary=current.banner==IslandClock.REMINDER || current.banner==IslandClock.ALERT
             ?GOLD:current.mode==IslandClock.TIMER?WHITE:MINT;
        drawLabel(c,current.left,center,primary,fadeLeft?progress:1f,fontSize());
        drawLabel(c,right,second,secondary,fadeRight?progress:1f,fontSize()*.94f,rightLane());
    }
    private void compactPage(Canvas c,float mid,float h) {
        if(page==MUSIC && song!=null) {
            float r=Math.min(h*.265f,lane()*.17f);
            float cx=mid+lane()/2-r;
            float available=lane()-2*r-dp(2);
            fit(c,song.title,mid-r-dp(1),WHITE,progress,fontSize()*.9f,available);
            shell.setStyle(Paint.Style.FILL);
            shell.setColor(MINT);c.drawCircle(cx,h/2,r,shell);
            shell.setColor(0xff001612);
            if(song.playing) {
                c.drawRoundRect(cx-r*.32f,h/2-r*.4f,cx-r*.1f,h/2+r*.4f,1,1,shell);
                c.drawRoundRect(cx+r*.1f,h/2-r*.4f,cx+r*.32f,h/2+r*.4f,1,1,shell);
            } else triangle(c,cx+r*.06f,h/2,r*.49f);
            return;
        }
        IslandListener.Notice n=shownNotice();
        String first=current.left, second=right;
        int color=current.mode==IslandClock.FINISHED || current.banner==IslandClock.REMINDER?GOLD:MINT;
        if(n!=null) {
            first=n.app;
            second=primaryText(n);
            if(progressText(n)!=null)second=progressText(n);
            else if(doubleLine(n,h)) {
                first=n.title;second=n.text;
            }
        }
        if(TextUtils.isEmpty(first)||TextUtils.isEmpty(second)) {
            drawLabel(c,first.isEmpty()?second:first,mid,first.isEmpty()?color:WHITE,progress,fontSize());
        } else {
            c.save();c.translate(0,-h*.194f);
            fit(c,first,mid,WHITE,progress,Math.min(h*.365f,dp(13)),lane());
            c.translate(0,h*.39f);
            fit(c,second,mid,color,progress,Math.min(h*.322f,dp(12)),lane());c.restore();
        }
    }
    private void fit(Canvas canvas,String text,float x,int color,float amount,float size,float max) {
        if(text==null || max<=0) return;
        label.setTextSize(size);
        if(label.measureText(text)>max) label.setTextSize(size*.87f);
        String out=TextUtils.ellipsize(text,new android.text.TextPaint(label),max,TextUtils.TruncateAt.END).toString();
        drawLabel(canvas,out,x,color,amount,label.getTextSize(),max);
    }
    private void triangle(Canvas canvas,float x,float y,float size) {
        Path path=new Path();
        path.moveTo(x-size*.7f,y-size);
        path.lineTo(x+size,y);
        path.lineTo(x-size*.7f,y+size);
        path.close(); canvas.drawPath(path,shell);
    }
    private void skip(Canvas c,float x,int direction) {
        float s=Math.min(dp(4),rightLane()*.07f);
        c.save();c.translate(x,getHeight()/2f);c.scale(direction,1);
        shell.setStyle(Paint.Style.FILL);shell.setColor(WHITE);
        triangle(c,-s*.27f,0,s);
        c.drawRoundRect(s*.62f,-s,s, s,dp(.5f),dp(.5f),shell);
        c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if(!interactive() || stateChanged==null) return false;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN) {
            downX=e.getRawX();downY=e.getRawY();downPage=page;downSource=source();pressed=true;
            rotation.keep(SystemClock.uptimeMillis(),650);
            return true;
        }
        if(e.getActionMasked()==MotionEvent.ACTION_CANCEL || e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN) {
            pressed=false;downSource=null;return true;
        }
        if(e.getActionMasked()!=MotionEvent.ACTION_UP || !pressed) return true;
        pressed=false;
        Object before=downSource;downSource=null;
        if(downPage!=page) return true;
        float delta=e.getRawX()-downX;
        if(Math.abs(e.getRawY()-downY)>dp(20))return true;
        if(Math.abs(delta)<=dp(20)) {
            if(onExpand!=null) performClick();
        } else if(page==MUSIC && song!=null && song==before) {
            rotation.keep(SystemClock.uptimeMillis(),secondsPerPage*1000);
            if(delta<0) IslandListener.next(); else IslandListener.previous();
        } else if(page==NOTICE && before==source()) IslandListener.dismiss();
        return true;
    }
    private void drawLabel(Canvas canvas, String text, float x, int color, float amount, float size) {
        drawLabel(canvas,text,x,color,amount,size,lane());
    }
    private void drawLabel(Canvas canvas, String text, float x, int color, float amount, float size,float max) {
        label.setTextSize(size);
        float width = label.measureText(text);
        if (width > max) label.setTextSize(size * max / width);
        label.setColor(color);
        label.setAlpha(Math.round(255 * amount));
        float baseline = (getHeight() - label.descent() - label.ascent()) / 2f + dp(2.5f) * (1f - amount);
        canvas.save();
        canvas.clipRect(x - max / 2f, 0f, x + max / 2f, getHeight());
        canvas.drawText(text, x, baseline, label);
        canvas.restore();
    }
}
