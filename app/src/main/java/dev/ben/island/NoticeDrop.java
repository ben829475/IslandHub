package dev.ben.island;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Transient child of the existing capsule. Expiry belongs to IslandListener. */
final class NoticeDrop extends LinearLayout {
    private static final int MINT=0xff71f1cb;
    private final ValueAnimator reveal=ValueAnimator.ofFloat(0,1);
    private final ImageView icon;
    private final TextView app,title,body;
    private IslandListener.Notice current,pressed;
    private float startX,startY,fraction=1f;
    private boolean sensitive;
    private int dp(int n) {return Hub.dp(getContext(),n);}

    NoticeDrop(Context c,Runnable expand) {
        super(c);
        setOrientation(VERTICAL);
        setPadding(dp(17),dp(11),dp(17),dp(14));
        GradientDrawable shell=new GradientDrawable();
        shell.setColor(0xff030505);
        shell.setCornerRadius(dp(22));
        shell.setStroke(Math.max(1,dp(1)),0x303c7b6b);
        setBackground(shell);
        setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View v,Outline out) {
                int inset=(int)(getWidth()*.15f*(1-fraction));
                out.setRoundRect(inset,0,getWidth()-inset,Math.max(1,Math.round(fraction*getHeight())),dp(22));
            }
        });
        setClipToOutline(true);
        reveal.setDuration(225);
        reveal.setInterpolator(new DecelerateInterpolator(1.5f));
        reveal.addUpdateListener(a->{
            fraction=(float)a.getAnimatedValue();
            setAlpha(Math.min(1,fraction*2));
            invalidateOutline();
        });
        LinearLayout line=new LinearLayout(c);
        line.setGravity(Gravity.CENTER_VERTICAL);
        icon=new ImageView(c);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams slot=new LayoutParams(dp(23),dp(23));
        slot.rightMargin=dp(9);
        line.addView(icon,slot);
        app=label(13,MINT,1,true);
        line.addView(app,new LayoutParams(0,-2,1));
        View arrow=new View(c) {
            private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(0xffb0c4c1);
                paint.setStrokeWidth(dp(2));
                paint.setStrokeCap(Paint.Cap.ROUND);
                float x=getWidth()*.5f,y=getHeight()*.5f;
                canvas.drawLine(x-dp(5),y-dp(2),x,y+dp(2),paint);
                canvas.drawLine(x,y+dp(2),x+dp(5),y-dp(2),paint);
            }
        };
        line.addView(arrow,new LayoutParams(dp(20),dp(20)));
        addView(line,new LayoutParams(-1,-2));
        title=label(15,0xfffafcff,1,true);
        title.setPadding(0,dp(6),0,0);
        body=label(14,0xffccd6d5,2,false);
        body.setPadding(0,dp(4),0,0);
        body.setLineSpacing(dp(2),1);
        addView(title,new LayoutParams(-1,-2));
        addView(body,new LayoutParams(-1,-2));
        setFocusable(true);
        setOnClickListener(v->{
            if(current!=null && current==IslandListener.notice())expand.run();
        });
    }
    private TextView label(int size,int color,int lines,boolean medium) {
        TextView t=new TextView(getContext());
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP,size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);
        if(medium)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    boolean privatePage() {return sensitive;}
    void bind(IslandListener.Notice item,boolean allowPreview) {
        if(current==item && allowPreview==previewEnabled)return;
        boolean newKey=!IslandListener.same(item,current);
        current=item;
        previewEnabled=allowPreview;
        NoticePreview preview=new NoticePreview(item.app,allowPreview && item.preview,item.title,item.text);
        sensitive=preview.sensitive;
        app.setText(preview.app);
        title.setText(preview.title);
        title.setVisibility(preview.title.isEmpty()?GONE:VISIBLE);
        body.setText(preview.body);
        body.setVisibility(preview.body.isEmpty()?GONE:VISIBLE);
        Drawable.ConstantState copy=item.icon==null?null:item.icon.getConstantState();
        if(copy==null)icon.setImageResource(android.R.drawable.sym_def_app_icon);
        else icon.setImageDrawable(copy.newDrawable(getResources()).mutate());
        if(newKey && ValueAnimator.areAnimatorsEnabled()) {
            reveal.cancel();
            reveal.start();
        }
    }
    private boolean previewEnabled;
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(!isClickable())return false;
        switch(event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed=current;
                startX=event.getRawX();
                startY=event.getRawY();
                break;
            case MotionEvent.ACTION_UP:
                IslandListener.Notice prior=pressed;
                pressed=null;
                if(prior!=null && prior==current && prior==IslandListener.notice()) {
                    float dx=event.getRawX()-startX,dy=event.getRawY()-startY;
                    if(NoticePreview.horizontal(dx,dy,dp(28)))IslandListener.dismiss();
                    else if(Math.abs(dx)<=dp(18) && Math.abs(dy)<=dp(18))performClick();
                }
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                pressed=null;
                break;
        }
        return true;
    }
    @Override protected void onDetachedFromWindow() {
        reveal.cancel();
        pressed=current=null;
        super.onDetachedFromWindow();
    }
}
