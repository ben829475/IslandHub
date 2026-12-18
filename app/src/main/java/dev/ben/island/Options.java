package dev.ben.island;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public final class Options extends Page {
    private boolean icon;
    private FrameLayout sample;
    private IndicatorView indicator;
    private IslandView clock;
    private NoticeDrop previewDrop;
    private int demo=IslandRotation.CLOCK;
    private Hub.Pill previewPill;
    private final WidthMotion resize=new WidthMotion(this::sizePreview);
    private final Runnable update=()->Hub.sync(this);
    private final Runnable deadlineUpdate=this::rebuild;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        icon=getIntent().getBooleanExtra("indicator",false);
    }
    @Override protected void onResume() {
        super.onResume();
        rebuild();
        if(!icon && getIntent().getBooleanExtra("reserveSettings",false)) {
            getIntent().removeExtra("reserveSettings");
            scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        }
    }
    @Override protected void onPause() {
        resize.stop();
        scroll.removeCallbacks(deadlineUpdate);
        scroll.removeCallbacks(update);
        Hub.sync(this);
        super.onPause();
    }
    private void syncAll() {
        Hub.sync(this);
        rebuild();
    }
    private void sizePreview(int width) {
        if(clock==null || previewPill==null)return;
        Hub.Pill pill=previewPill;
        clock.arrange(pill.ringAt(width));
        clock.setTranslationX(pill.compact?(width-pill.h)*.5f:0);
        FrameLayout.LayoutParams header=new FrameLayout.LayoutParams(width,pill.h,
                previewDrop==null?Gravity.CENTER:Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        if(previewDrop!=null)header.topMargin=dp(12);
        clock.setLayoutParams(header);
    }
    private void examples() {
        LinearLayout strip=line();
        strip.setPadding(0,dp(6),0,0);
        String[] titles={"时钟","音乐","消息","进度"};
        int[] kinds={IslandRotation.CLOCK,IslandRotation.MUSIC,IslandRotation.NOTICE,IslandRotation.ACTIVITY};
        for(int i=0;i<titles.length;i++) {
            final int kind=kinds[i];
            TextView button=link(titles[i],()->{
                if(demo==kind)return;
                demo=kind;
                for(int j=0;j<kinds.length;j++) {
                    View item=strip.getChildAt(j);
                    item.setSelected(demo==kinds[j]);
                    item.setBackground(demo==kinds[j]?round(tint,15):null);
                }
                redraw();
            });
            button.setContentDescription("预览"+titles[i]+"宽度");
            button.setSelected(kind==demo);
            if(kind==demo)button.setBackground(round(tint,15));
            strip.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(strip);
        hint(p.getBoolean("dropNotice",false)?"点「消息」预览自动下拉效果。预览遵循通知详情设置，使用示例内容。":
                "轻点上方选项预览伸缩效果。消息和进度使用示例内容。");
    }
    private void previewNotification(Hub.Pill pill,int room) {
        boolean show=!icon && demo==IslandRotation.NOTICE && p.getBoolean("dropNotice",false);
        int height=dp(74);
        if(show) {
            if(previewDrop==null) {
                previewDrop=new NoticeDrop(this,()->{});
                previewDrop.setFocusable(false);
                previewDrop.setClickable(false);
                IslandListener.Notice item=new IslandListener.Notice();
                item.app="消息";item.title="周末出行";item.text="明早九点在地铁站见，记得带相机。";
                item.preview=true;
                item.icon=getDrawable(R.mipmap.hub);
                sample.addView(previewDrop);
                previewDrop.bind(item,p.getBoolean("details",false));
            }
            int width=Math.max(1,Math.min(room-dp(16),dp(320)));
            previewDrop.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width,previewDrop.getMeasuredHeight(),
                    Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            lp.topMargin=pill.h+dp(14);
            previewDrop.setLayoutParams(lp);
            height=lp.topMargin+lp.height+dp(12);
        } else if(previewDrop!=null) {
            sample.removeView(previewDrop);
            previewDrop=null;
        }
        if(sample.getLayoutParams().height!=height)sample.setLayoutParams(new LinearLayout.LayoutParams(-1,height));
    }
    private void redraw() {
        if(indicator!=null) {
            int size=Hub.iconSize(this);
            sample.setBackground(round(Hub.ink(this)==Color.WHITE?0xff233133:0xffd9e4e2,20));
            indicator.configure(Hub.ink(this),p.getBoolean("percent",true));
            indicator.setLayoutParams(new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        } else {
            sample.setBackground(round(0xffaccfc6,20));
            Hub.Pill pill=previewPill=Hub.preview(this);
            int room=sample.getWidth()>0?sample.getWidth():Hub.screen(this).x-2*body.getPaddingLeft();
            previewNotification(pill,room);
            if(!icon)clock.demo(previewDrop!=null?IslandRotation.CLOCK:demo);
            clock.refresh(p,pill,0,0);
            int target=Math.min(pill.previewLimit(this),clock.desiredWidth(pill));
            int max=pill.compact?(room+pill.h)/2:room;
            sizePreview(resize.move(pill.widths,Math.min(target,max-dp(6)),clock.isAttachedToWindow()));
        }
    }
    @Override void populate() {
        scroll.removeCallbacks(deadlineUpdate);
        resize.stop();
        header(icon?"三合一图标":"灵动岛",null,true,this::reset,"重置位置");
        sample=new FrameLayout(this);
        sample.setClipToOutline(true);
        body.addView(sample,new LinearLayout.LayoutParams(-1,dp(74)));
        clock=null;indicator=null;previewDrop=null;
        if(icon && (!Hub.merged(this) || Hub.standaloneIcon(p))) {
            indicator=new IndicatorView(this);sample.addView(indicator);
        } else {
            clock=new IslandView(this);sample.addView(clock);
        }
        redraw();
        if(!icon)examples();
        if(!p.getBoolean(icon?"icon":"island",false))
            hint("当前仅预览外观。返回首页开启后，可在屏幕顶部实时校准位置。");
        if(icon) iconSettings(); else islandSettings();
    }
    private void reset() {
        String[] keys=icon?new String[]{"left","edge","top","size"}:
                new String[]{"islandTop","islandX","width","maxWidth","height","reserveLeft"};
        SharedPreferences.Editor edit=p.edit();
        for(String k:keys)edit.remove(k);
        edit.apply(); syncAll();message("已恢复默认位置与大小");
    }
    private void choices(LinearLayout c,String label,String key,String[] values,boolean bool) {
        int selected=bool?(p.getBoolean(key,false)?1:0):p.getInt(key,0);
        LinearLayout r=row(c,label,null,false);
        for(int i=0;i<values.length;i++) {
            final int index=i;
            TextView a=link(values[i],()->{
                if(bool) p.edit().putBoolean(key,index==1).apply();
                else p.edit().putInt(key,index).apply();
                syncAll();
            });
            a.setSelected(selected==i);
            a.setMinHeight(dp(38));
            if(i==selected)a.setBackground(round(tint,14));else a.setTextColor(muted);
            r.addView(a);
        }
    }
    private void iconSettings() {
        MergeControls.add(this,card());
        LinearLayout pos=card();
        choices(pos,"独立时靠边","left",new String[]{"右侧","左侧"},true);
        Point screen=Hub.screen(this);
        control(pos,"距侧边","edge",Hub.margin(this),0,screen.x-Hub.iconSize(this),"px");
        control(pos,"距顶部","top",Hub.iconTop(this),0,Math.min(screen.y-Hub.iconSize(this),dp(160)),"px");
        control(pos,"图标大小","size",Hub.iconSize(this),dp(15),dp(50),"px");
        hint(Hub.standaloneIcon(p)?"这里预览独立圆环。只显示三合一的场景也使用这个位置和颜色，合并时圆环跟随胶囊。":
                Hub.merged(this)?"合并时调整图标大小即可。圆环用浅色显示，靠边、边距和颜色设置会在独立时恢复。":
                "点按加减键每次调整 1 个物理像素，也可以点数值直接输入。");
        LinearLayout style=card();
        choices(style,"颜色","ink",new String[]{"主题","白色","黑色"},false);
        pref(style,"显示电量数字",null,"percent",true);
        boolean move=p.getBoolean("shift",false);
        toggle(style,"Pixel Shifting",move?"围绕设定位置每分钟移动 1 px":"已固定。长时间静止显示可能增加残影风险。",false,move,x->change("shift",x));
        hint("「主题」跟随系统深浅模式。与壁纸颜色接近时，手动选择黑色或白色。");
    }
    private void islandSettings() {
        MergeControls.add(this,card());
        LinearLayout content=card();
        String slogan=p.getString("slogan","");
        forward(content,"自定义标语",slogan.isEmpty()?"未填写时显示日期和星期":slogan,()->editText("自定义标语",slogan,"清空可恢复日期",s->{
            p.edit().putString("slogan",s).apply();syncAll();
        }));
        long deadline=p.getLong("deadline",0);
        long now=System.currentTimeMillis();
        String timerText=deadline>now?new SimpleDateFormat("M 月 d 日  HH:mm:ss",Locale.CHINA).format(new Date(deadline))+" 结束":"选择时长或指定日期";
        forward(content,"倒计时",timerText,this::timerDialog);
        if(deadline>now) scroll.postDelayed(deadlineUpdate,deadline-now+100);
        title("每日提醒");
        LinearLayout reminders=card();
        for(String entry:daily()) if(entry.length()>6)
            forward(reminders,entry.substring(0,5),entry.substring(6),()->editReminder(entry));
        forward(reminders,"＋  添加提醒",null,()->editReminder(null));
        hint("每日提醒在设定的那一分钟显示。倒计时和提醒都不会响铃或唤醒屏幕。");
        title("位置与大小");
        LinearLayout pos=card();
        control(pos,"距顶部","islandTop",p.getInt("islandTop",dp(2)),0,dp(150),"px");
        int max=Math.max(0,(Hub.screen(this).x-dp(p.getInt("width",158)))/2);
        control(pos,"水平偏移","islandX",p.getInt("islandX",0),-max,max,"px");
        control(pos,"基础宽度","width",p.getInt("width",158),132,250,"dp");
        pref(pos,"动态宽度","播放音乐、收到通知或显示提醒时自动调整","dynamicWidth",true);
        if(p.getBoolean("dynamicWidth",true))
            control(pos,"最大宽度","maxWidth",p.getInt("maxWidth",300),180,380,"dp");
        control(pos,"高度","height",p.getInt("height",30),26,42,"dp");
        hint("水平偏移为 0 时黑框居中。选择居中圆环不会改变顶距。最大宽度应大于基础宽度，实际伸展范围受屏幕边缘限制。普通悬浮窗贴顶且无手柄时，会向下加高到可点按的高度。");
        title("One UI 状态栏");
        control(card(),"左侧留白","reserveLeft",p.getInt("reserveLeft",0),0,Hub.screen(this).x/2,"px");
        hint("左侧系统胶囊与浮岛重叠时，逐步增加留白，0 表示关闭。贴顶时会尽量缩窄黑框并保持中心位置，圆环与文字的最小宽度优先。移到状态栏下方或启用单侧布局时不生效。");
    }
    private void control(LinearLayout card,String title,String key,int current,int low,int high,String unit) {
        if(card.getChildCount()>0)divider(card);
        LinearLayout group=column();
        group.setPadding(dp(16),dp(6),dp(10),dp(8));
        card.addView(group);
        LinearLayout head=line();
        group.addView(head);
        head.addView(text(title,15,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        SeekBar bar=new SeekBar(this);
        bar.setMin(low);bar.setMax(Math.max(low,high));
        bar.setProgress(current);
        bar.setPadding(dp(10),0,dp(15),0);
        bar.setContentDescription(title);
        TextView value=link(bar.getProgress()+" "+unit,()->numberInput(title,bar,unit));
        TextView less=link("−",()->bar.incrementProgressBy(-1));
        TextView more=link("+",()->bar.incrementProgressBy(1));
        less.setContentDescription(title+"减一");more.setContentDescription(title+"加一");
        less.setTextSize(22);more.setTextSize(22);
        head.addView(less);head.addView(value);head.addView(more);
        group.addView(bar,new LinearLayout.LayoutParams(-1,dp(34)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar seek,int v,boolean fromUser) {
                p.edit().putInt(key,v).apply();
                value.setText(v+" "+unit);
                redraw();
                scroll.removeCallbacks(update);
                scroll.postDelayed(update,40);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {
                scroll.removeCallbacks(update);
                Hub.sync(Options.this);
            }
        });
    }
    private void numberInput(String title,SeekBar bar,String unit) {
        EditText value=new EditText(this);
        value.setInputType(InputType.TYPE_CLASS_NUMBER|(bar.getMin()<0?InputType.TYPE_NUMBER_FLAG_SIGNED:0));
        value.setText(String.valueOf(bar.getProgress()));value.selectAll();
        AlertDialog d=new AlertDialog.Builder(this).setTitle(title+" ("+unit+")")
            .setMessage("范围  "+bar.getMin()+" 至 "+bar.getMax()).setView(spaced(value))
            .setPositiveButton("确定",null).setNegativeButton("取消",null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                int x=Integer.parseInt(value.getText().toString());
                if(x>=bar.getMin()&&x<=bar.getMax()){bar.setProgress(x);d.dismiss();return;}
            } catch(NumberFormatException ignored){}
            value.setError("请输入范围内的整数");
        });
    }
    private View spaced(View inner) {
        FrameLayout f=new FrameLayout(this);
        f.setPadding(dp(22),dp(4),dp(22),0);
        f.addView(inner,new FrameLayout.LayoutParams(-1,-2));
        return f;
    }
    interface Accept { void value(String s); }
    private void editText(String title,String initial,String hint,Accept accept) {
        EditText input=new EditText(this);
        input.setSingleLine();
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        input.setHint(hint);
        input.setText(initial); input.setSelection(initial.length());
        new AlertDialog.Builder(this).setTitle(title).setView(spaced(input))
            .setPositiveButton("保存",(d,i)->accept.value(input.getText().toString().trim()))
            .setNegativeButton("取消",null).show();
    }
    private Set<String> daily() {return new TreeSet<>(p.getStringSet("daily",Collections.emptySet()));}
    private void editReminder(String old) {
        if(old==null) {pickTime(null);return;}
        new AlertDialog.Builder(this).setTitle(old.substring(0,5)+"  "+old.substring(6))
            .setItems(new String[]{"修改时间和内容","删除提醒"},(d,i)->{
                if(i==0)pickTime(old);
                else {Set<String> all=daily();all.remove(old);p.edit().putStringSet("daily",all).apply();syncAll();}
            }).setNegativeButton("取消",null).show();
    }
    private void pickTime(String old) {
        Calendar date=Calendar.getInstance();
        date.add(Calendar.MINUTE,1);
        int hour=old==null?date.get(Calendar.HOUR_OF_DAY):Integer.parseInt(old.substring(0,2));
        int minute=old==null?date.get(Calendar.MINUTE):Integer.parseInt(old.substring(3,5));
        new TimePickerDialog(this,(picker,h,m)->{
            String time=String.format(Locale.US,"%02d:%02d",h,m);
            editText("每天 "+time,old==null?"":old.substring(6),"提醒内容",s->{
                if(s.isEmpty()){ message("内容为空，未保存");return;}
                Set<String> times=daily();
                if(old!=null)times.remove(old);
                for(String entry:times)if(entry.startsWith(time+"|")){
                    message("这个时间已有提醒，请编辑已有项目");return;
                }
                times.add(time+"|"+s);
                p.edit().putStringSet("daily",times).apply();syncAll();
            });
        },hour,minute,true).show();
    }
    private void setDeadline(long time){
        if(time!=0 && time<=System.currentTimeMillis()){message("请选择将来的时间");return;}
        p.edit().putLong("deadline",time).apply();syncAll();
    }
    private void timerDialog() {
        String[] items={"1 分钟","5 分钟","15 分钟","25 分钟","自定义时长","指定日期和时间","停止倒计时"};
        new AlertDialog.Builder(this).setTitle("倒计时").setItems(items,(d,i)->{
            if(i<4) {setDeadline(System.currentTimeMillis()+new int[]{1,5,15,25}[i]*60000L);return;}
            if(i==6){setDeadline(0);return;}
            if(i==4){
                LinearLayout duration=line();
                NumberPicker minutes=new NumberPicker(this),seconds=new NumberPicker(this);
                minutes.setMaxValue(180);seconds.setMaxValue(59);
                minutes.setValue(10);
                duration.setGravity(Gravity.CENTER);
                duration.addView(minutes);duration.addView(text(" 分     ",16,ink,false));
                duration.addView(seconds);duration.addView(text(" 秒",16,ink,false));
                new AlertDialog.Builder(this).setTitle("自定义时长").setView(duration)
                    .setPositiveButton("开始",(dialog,w)->{
                        duration.clearFocus();
                        int s=minutes.getValue()*60+seconds.getValue();
                        if(s>0)setDeadline(System.currentTimeMillis()+s*1000L);
                    }).setNegativeButton("取消",null).show();
                return;
            }
            Calendar t=Calendar.getInstance();
            new DatePickerDialog(this,(view,y,mo,day)->new TimePickerDialog(this,(clock,h,m)->{
                t.set(y,mo,day,h,m,0);t.set(Calendar.MILLISECOND,0);
                setDeadline(t.getTimeInMillis());
            },t.get(Calendar.HOUR_OF_DAY),t.get(Calendar.MINUTE),true).show(),
            t.get(Calendar.YEAR),t.get(Calendar.MONTH),t.get(Calendar.DAY_OF_MONTH)).show();
        }).setNegativeButton("取消",null).show();
    }
}
