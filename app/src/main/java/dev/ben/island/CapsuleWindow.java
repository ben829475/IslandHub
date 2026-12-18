package dev.ben.island;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import static dev.ben.island.IslandRotation.*;

/** A single managed window. Its touch region follows the visible capsule. */
final class CapsuleWindow extends FrameLayout {
    private final IslandView header;
    private final View grip;
    private final Runnable redraw;
    private final Runnable resized;
    private final WidthMotion motion=new WidthMotion(this::widthFrame);
    private Hub.Pill geometry;
    private final Runnable timeout=this::collapse;
    private final GradientDrawable surface=new GradientDrawable();
    private ExpandedContent content;
    private ClockCard clockCard;
    private NoticeDrop drop;
    private IslandListener.Notice expandedItem;
    private int expanded;
    private boolean trackingPull, consumedPull, locked;
    private float startX,startY;
    int x,y,w,h;
    private int dp(int n){return Hub.dp(getContext(),n);}

    CapsuleWindow(Context context,Runnable callback,Runnable resized) {
        super(context);
        redraw=callback;
        this.resized=resized;
        header=new IslandView(context);
        header.listen(redraw);
        header.onExpand(this::toggle);
        addView(header);
        setOnClickListener(v->toggle());
        setContentDescription("打开灵动岛");
        grip=new View(context);
        GradientDrawable mark=new GradientDrawable();
        mark.setCornerRadius(dp(2));mark.setColor(0xff85e8cf);
        grip.setBackground(mark);
        grip.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(grip);
        setBackground(surface);
        setClipToOutline(true);
    }
    boolean privatePage() {return header.privatePage() || (drop!=null && drop.privatePage()) || (expandedItem!=null &&
            (!expandedItem.longText.isEmpty() || !expandedItem.title.isEmpty() || !expandedItem.text.isEmpty()
             || expandedItem.indeterminate || expandedItem.progressMax>0));}
    boolean interactive() {return !locked && (header.interactive() || drop!=null || expanded!=EMPTY);}
    boolean isExpanded() {return expanded!=EMPTY;}
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if(locked)return false;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_OUTSIDE) {
            trackingPull=consumedPull=false;
            collapse();
            return true;
        }
        if(action==MotionEvent.ACTION_DOWN) {
            consumedPull=false;
            // The preview is wider than the header. Don't treat the transparent
            // corners of its window as a tap or pull on the capsule.
            if(drop!=null && e.getY()<drop.getTop() && (e.getX()<header.getLeft() ||
                    e.getX()>=header.getRight() || e.getY()>=header.getBottom()))return false;
            trackingPull=!isExpanded();
            startX=e.getRawX();
            startY=e.getRawY();
            if(isExpanded())renew();
        }
        // Handle the entire closed window, including the optional grip. Never
        // intercept scrolling or seeking inside an already expanded card.
        if(consumedPull)return true;
        if(action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_POINTER_DOWN || isExpanded())
            trackingPull=false;
        if(trackingPull && (action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP)) {
            float dx=e.getRawX()-startX, dy=e.getRawY()-startY;
            if(Math.abs(dx)>dp(20) && Math.abs(dx)>Math.abs(dy))trackingPull=false;
            else if(downward(dx,dy,dp(22))) {
                trackingPull=false;
                consumedPull=true;
                MotionEvent cancel=MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                boolean music=IslandListener.beginPull()!=null;
                int kind=pull(header.target(),music,IslandListener.ongoing()!=null,IslandListener.notice()!=null);
                expand(kind);
                return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }
    private void toggle() {
        if(locked)return;
        int kind=header.target();
        if(expanded!=EMPTY) {
            if(kind!=NOTICE || expanded==NOTICE) {collapse();return;}
            resetPanel();
        }
        expand(kind);
    }
    private void expand(int kind) {
        if(locked || kind==EMPTY)return;
        if(kind==MUSIC && IslandListener.media()==null)return;
        if(kind==NOTICE || kind==ACTIVITY) {
            expandedItem=kind==NOTICE?IslandListener.notice():IslandListener.ongoing();
            if(expandedItem==null)return;
        }
        if(kind==NOTICE) IslandListener.holdNotice(true);
        expanded=kind;
        header.pin(kind);
        renew();
        redraw.run();
    }
    private void renew() {
        removeCallbacks(timeout);
        postDelayed(timeout,expanded==MUSIC?12000:20000);
    }
    private void collapse() {
        if(expanded==EMPTY)return;
        resetPanel();
        header.pin(EMPTY);
        redraw.run();
    }
    private void resetPanel() {
        removeCallbacks(timeout);
        if(expanded==NOTICE) IslandListener.holdNotice(false);
        if(expanded==MUSIC) IslandListener.endPull();
        expanded=EMPTY;
        expandedItem=null;
        if(content!=null) { removeView(content);content=null; }
        if(clockCard!=null) { removeView(clockCard);clockCard=null; }
    }
    private void removeDrop() {
        if(drop!=null) {removeView(drop);drop=null;}
    }
    private void openDrop() {
        if(!isExpanded() && drop!=null)expand(NOTICE);
    }
    void release() {
        motion.stop();
        geometry=null;
        header.listen(null);
        header.onExpand(null);
        removeDrop();
        resetPanel();
    }
    private static void position(View view,int width,int height,int x,int y) {
        LayoutParams lp=(LayoutParams)view.getLayoutParams();
        if(lp.width==width && lp.height==height && lp.leftMargin==x && lp.topMargin==y)return;
        LayoutParams p=new LayoutParams(width,height,Gravity.TOP|Gravity.LEFT);
        p.leftMargin=x;p.topMargin=y;view.setLayoutParams(p);
    }
    private void widthFrame(int width) {
        if(geometry==null || isExpanded() || drop!=null || !isAttachedToWindow())return;
        x=geometry.widths.x(width);
        w=width;
        header.arrange(geometry.ringAt(width));
        position(header,w,geometry.h,0,0);
        if(grip.getVisibility()==VISIBLE)position(grip,dp(28),dp(3),(w-dp(28))/2,h-dp(9));
        resized.run();
    }
    void bind(SharedPreferences p,Hub.Pill pill,int sw,int sh,int bar,
              boolean elevated,boolean visible,int dx,int dy,int limit,boolean lockScreen) {
        if(locked!=lockScreen) {
            locked=lockScreen;
            trackingPull=consumedPull=false;
            setImportantForAccessibility(locked?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:
                    IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            if(locked) {
                resetPanel();
                removeDrop();
            }
        }
        int top=pill.y,height=pill.h;
        IslandListener.Notice message=!locked && p.getBoolean("alerts",false)?IslandListener.notice():null;
        IslandListener.Notice activity=locked?null:IslandListener.ongoing();
        IslandListener.Media media=locked?null:IslandListener.media();
        boolean automatic=p.getBoolean("dropNotice",false);
        if(expanded!=EMPTY && (!visible || (message!=null && expanded==CLOCK && !automatic) ||
            (expanded==MUSIC && media==null) ||
            (expanded==NOTICE && !IslandListener.same(message,expandedItem)) ||
            (expanded==ACTIVITY && (Hub.fixedClock(p) || !IslandListener.same(activity,expandedItem))))) collapse();
        boolean open=expanded!=EMPTY;
        // Do not interrupt a manual card or reset a held banner's original timeout.
        boolean beneath=NoticePreview.show(automatic,visible,locked,open,message!=null);
        if(!beneath)removeDrop();
        header.setVisibility(visible?VISIBLE:INVISIBLE);
        header.refresh(p,pill,dx,dy,locked,beneath);
        if(expanded==ACTIVITY) expandedItem=activity;
        if(expanded==NOTICE) expandedItem=message;
        boolean wide=open || beneath;
        geometry=pill;
        int goal=Math.min(limit,header.desiredWidth(pill));
        int width=motion.move(pill.widths,goal,visible && !wide && !locked && isAttachedToWindow());
        int left=pill.widths.x(width);
        header.arrange(pill.ringAt(width));
        boolean showGrip=!wide && LayoutModel.needGrip(header.interactive(),elevated,
                p.getBoolean("grip",false),top+height,bar,dp(16));
        // System status bars own the top touch region in ordinary overlay mode.
        int offset=Math.max(0,bar-top);
        int targetHeight=showGrip?Math.max(height+dp(10),offset+dp(21)):height;
        int head=wide?Math.max(height,offset):height;
        int rows=dp(expanded==MUSIC?176:expanded==CLOCK?150:196);
        if(open)targetHeight=head+rows;
        w=wide?Math.max(width,Math.min(sw-dp(16),dp(320))):width;
        if(beneath) {
            if(drop==null) {
                drop=new NoticeDrop(getContext(),this::openDrop);
                addView(drop);
            }
            drop.bind(message,p.getBoolean("details",false));
            head+=dp(2);
            drop.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(1,sh-head),MeasureSpec.AT_MOST));
            targetHeight=head+drop.getMeasuredHeight();
            position(drop,w,drop.getMeasuredHeight(),0,head);
        }
        h=Math.min(sh,targetHeight);
        x=wide?LayoutModel.limit(left+(width-w)/2,sw-w):left;
        y=LayoutModel.limit(top,sh-h);
        surface.setColor(open || showGrip?0xff000000:0x00000000);
        surface.setCornerRadius(open?dp(25):height*.5f);
        setClipToOutline(open || showGrip);
        position(header,width,height,left-x,0);
        grip.setVisibility(showGrip?VISIBLE:GONE);
        if(showGrip)position(grip,dp(28),dp(3),(width-dp(28))/2,h-dp(9));
        if(expanded==CLOCK) {
            if(clockCard==null) {
                clockCard=new ClockCard(getContext(),this::collapse);
                reveal(clockCard);
            }
            position(clockCard,w,rows,0,head);
            clockCard.bind(p);
        } else if(open) {
            if(content==null) {
                content=new ExpandedContent(getContext(),this::collapse,this::renew);
                reveal(content);
            }
            position(content,w,rows,0,head);
            content.bind(expanded,media,expandedItem);
        }
    }
    private void reveal(View panel) {
        addView(panel);
        panel.setAlpha(0f);
        panel.setTranslationY(-dp(6));
        panel.animate().alpha(1f).translationY(0).setDuration(160).start();
    }
}
