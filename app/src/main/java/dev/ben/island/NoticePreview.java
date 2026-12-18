package dev.ben.island;

/** Only the collapsed notification's permitted fields can reach the automatic panel. */
final class NoticePreview {
    final String app,title,body;
    final boolean sensitive;

    static boolean show(boolean enabled,boolean visible,boolean locked,boolean manual,boolean message) {
        return enabled && visible && !locked && !manual && message;
    }
    NoticePreview(String app,boolean allow,String heading,String summary) {
        this.app=app==null || app.isEmpty()?"通知":app;
        String head=allow && heading!=null ? heading : "";
        String line=allow && summary!=null ? summary : "";
        if(head.equals(line))line="";
        if(head.equals(this.app))head="";
        if(line.equals(this.app))line="";
        sensitive=!head.isEmpty() || !line.isEmpty();
        title=sensitive ? head : "收到一条新通知";
        body=line;
    }
    static boolean horizontal(float dx,float dy,float threshold) {
        return Math.abs(dx)>=threshold && Math.abs(dx)>1.35f*Math.abs(dy);
    }
}
