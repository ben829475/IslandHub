package dev.ben.island;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Toast;

final class Hub {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("hub", 0); }
    static int dp(Context c, float n) { return Math.round(n * c.getResources().getDisplayMetrics().density); }
    static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }
    static boolean canListen(Context c) {
        return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
            new ComponentName(c, IslandListener.class));
    }
    static boolean run(Context c) {
        SharedPreferences p = prefs(c);
        return LayoutModel.shouldRun(Settings.canDrawOverlays(c),p.getBoolean("island",false),p.getBoolean("icon",false));
    }
    static void sync(Context c) {
        Intent i = new Intent(c, OverlayService.class);
        if (run(c)) {
            try { c.startForegroundService(i); }
            catch (RuntimeException e) {
                Log.w("Island", "Service start unavailable", e);
                if (c instanceof Activity) Toast.makeText(c, "系统未允许启动，请检查后台运行权限", Toast.LENGTH_LONG).show();
            }
        } else {
            c.stopService(i);
        }
        IslandListener.sync(c.getApplicationContext());
    }
    static Point screen(Context c) {
        WindowManager w = c.getSystemService(WindowManager.class);
        if(Build.VERSION.SDK_INT >= 30) {
            Rect b = w.getCurrentWindowMetrics().getBounds();
            return new Point(b.width(), b.height());
        }
        Point p = new Point();
        w.getDefaultDisplay().getRealSize(p);
        return p;
    }
    static int iconSize(Context c) { return prefs(c).getInt("size", dp(c,22)); }
    static boolean fixedClock(SharedPreferences p) {
        return !p.getBoolean("autoRotate",false) && p.getBoolean("fixedClock",false);
    }
    static int masters(SharedPreferences p) {
        return ScenePolicy.mask(p.getBoolean("island",false),p.getBoolean("icon",false));
    }
    static int allowed(SharedPreferences p,String scene) {
        boolean on=!ScenePolicy.LOCK.equals(scene);
        return ScenePolicy.mask(p.getBoolean(scene+"Island",on),p.getBoolean(scene+"Icon",on));
    }
    static int profile(SharedPreferences p,String scene) {
        return ScenePolicy.resolve(masters(p),allowed(p,scene),
                p.getInt(scene+"Layout",ScenePolicy.FOLLOW),p.getBoolean("merge",true));
    }
    static boolean separateHome(SharedPreferences p) {
        return profile(p,ScenePolicy.HOME)!=profile(p,ScenePolicy.APP);
    }
    static boolean standaloneIcon(SharedPreferences p) {
        for(String scene:new String[]{ScenePolicy.LOCK,ScenePolicy.HOME,ScenePolicy.APP}) {
            int mode=profile(p,scene);
            if((mode&ScenePolicy.ICON)!=0 && (mode&ScenePolicy.MERGED)==0)return true;
        }
        return false;
    }
    static boolean merged(Context c) {
        SharedPreferences p=prefs(c);
        return p.getBoolean("merge",true) && p.getBoolean("island",false) && p.getBoolean("icon",false);
    }
    static boolean compact(Context c) {
        return prefs(c).getBoolean("compact", "samsung".equalsIgnoreCase(Build.MANUFACTURER)
                && !TopLayer.connected());
    }
    static final class Pill {
        final int w,h,x,y;
        final boolean compact;
        final int side,diameter,space,camera;
        final PillWidth widths;
        final MergedLayout ring;
        Pill(Context c,Point s,int bar,boolean elevated,boolean merge) {
            SharedPreferences p=prefs(c);
            int offset=p.getInt("islandX",0);
            int top=p.getInt("islandTop",dp(c,2));
            side=LayoutModel.limit(p.getInt("ringSide",MergedLayout.CENTER),2);
            diameter=Math.min(iconSize(c),dp(c,50));
            space=dp(c,4);
            int height=dp(c,p.getInt("height",30));
            if(merge)height=MergedLayout.height(height,diameter,dp(c,3));
            boolean below=p.getBoolean("belowBar",false);
            y=LayoutModel.top(top,bar,dp(c,2),s.y-height,below);
            h=LayoutModel.touchHeight(height,y,bar,elevated,p.getBoolean("grip",false),dp(c,12));
            compact=!merge && !below && y<bar && Hub.compact(c);
            int width=dp(c,p.getInt("width",158));
            camera=y<bar && side!=MergedLayout.CENTER?Math.max(h,bar):0;
            int minimum=merge?MergedLayout.width(0,diameter,side,space,space,dp(c,39),camera):dp(c,112);
            int reserve=!below && !compact && y<bar?p.getInt("reserveLeft",0):0;
            if(merge)width=Math.max(minimum,width);
            width=Math.min(s.x,width);
            width=PillWidth.reserveLeft(s.x,width,offset,minimum,reserve);
            int trim=LayoutModel.leftTrim(width,h,compact);
            x=LayoutModel.limit((s.x-width)/2+offset,s.x-width)+trim;
            w=width-trim;
            ring=merge?MergedLayout.calculate(w,h,diameter,side,space,space,camera):null;
            int cap=p.getBoolean("dynamicWidth",true)?dp(c,p.getInt("maxWidth",300)):w;
            widths=new PillWidth(s.x,w,x,compact,cap,dp(c,8),reserve);
        }
        MergedLayout ringAt(int width) {
            return ring==null || width==w?ring:
                    MergedLayout.calculate(width,h,diameter,side,space,space,camera);
        }
        int fit(int left,int right,int extra,int quantum) {
            int lane=Math.max(1,(w-h)/(compact?1:2)-Math.min(2*space,Math.round(h*.285f)));
            int l=ring==null?lane:ring.leftEnd-ring.leftStart;
            int r=ring==null?lane:ring.rightEnd-ring.rightStart;
            return widths.fit(left,right,l,r,extra,quantum);
        }
        int limitForIcon(LayoutModel.Position pos,int size) {
            return ring==null && pos!=null && pos.y+size>y && pos.y<y+h
                    ?widths.respectIndicator(pos.x,size,2*space):widths.maximum;
        }
        int previewLimit(Context context) {
            if(ring!=null || !prefs(context).getBoolean("icon",false))return widths.maximum;
            Point s=screen(context);
            int size=iconSize(context);
            LayoutModel.Position pos=new LayoutModel().position(s.x,s.y,size,
                    prefs(context).getBoolean("left",false),margin(context),iconTop(context));
            return limitForIcon(pos,size);
        }
    }
    static Pill preview(Context c) {
        return preview(c,merged(c));
    }
    static Pill preview(Context c,boolean merge) {
        int bar=dp(c,32);
        if(Build.VERSION.SDK_INT>=30) {
            android.view.WindowInsets i=c.getSystemService(WindowManager.class).getCurrentWindowMetrics().getWindowInsets();
            int b=i.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars()|
                    android.view.WindowInsets.Type.displayCutout()).top;
            if(b>0)bar=b;
        }
        return new Pill(c,screen(c),bar,TopLayer.inUse(),merge);
    }
    static int margin(Context c) { return prefs(c).getInt("edge",dp(c,14)); }
    static int iconTop(Context c) { return prefs(c).getInt("top",dp(c,6)); }
    static int ink(Context c) {
        int mode = prefs(c).getInt("ink",0);
        if(mode == 0) return dark(c) ? 0xffffffff : 0xff121718;
        return mode == 1 ? 0xffffffff : 0xff090909;
    }
}
