package dev.ben.island;

public final class PanelPolicyTest {
    private static int checks;
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Panel policy check " + (checks+1));
        checks++;
    }
    public static void main(String[] args) {
        for(int mask=0;mask<16;mask++) {
            boolean eligible=PanelPolicy.requested((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0);
            check(eligible==(mask==13||mask==14||mask==15));
        }
        check(!PanelPolicy.showText(false,false));
        check(!PanelPolicy.showText(false,true));
        check(!PanelPolicy.showText(true,true));
        check(PanelPolicy.showText(true,false));
        check(PanelPolicy.freshMessage(true,true,false,100,5000));
        check(!PanelPolicy.freshMessage(true,true,true,100,5000));
        check(PanelPolicy.freshMessage(true,false,true,100,5000));
        check(!PanelPolicy.freshMessage(true,false,true,100,100));
        check(!PanelPolicy.freshMessage(false,true,false,100,5000));
        java.util.Set<String> excluded=new java.util.HashSet<>();
        check(PanelPolicy.sourceAllowed("map","island",true,excluded));
        check(!PanelPolicy.sourceAllowed("island","island",true,excluded));
        check(!PanelPolicy.sourceAllowed("map","island",false,excluded));
        excluded.add("map");
        check(!PanelPolicy.sourceAllowed("map","island",true,excluded));
        check(PanelPolicy.sourceAllowed("music","island",true,excluded));
        excluded.clear();
        check(PanelPolicy.sourceAllowed("map","island",true,excluded));
        check(PanelPolicy.transferPercent("正在下载 23%")==23);
        check(PanelPolicy.transferPercent("上传进度 40.8％")==40);
        check(PanelPolicy.transferPercent("Transfer 0 %")==0);
        check(PanelPolicy.transferPercent("Downloading — 99.99%")==99);
        check(PanelPolicy.transferPercent("备份中 100%")==100);
        check(PanelPolicy.transferPercent("下载 101%")==-1);
        check(PanelPolicy.transferPercent("下载 1000%")==-1);
        check(PanelPolicy.transferPercent("电量 20%，暂停上传")==-1);
        check(PanelPolicy.transferPercent("下载享受优惠 50%")==-1);
        check(PanelPolicy.transferPercent("Download today 50% off")==-1);
        check(PanelPolicy.transferPercent("周末降雨概率 30%")==-1);
        check(PanelPolicy.transferPercent("42%")==-1);
        for(int rank=0;rank<=3;rank++)check(PanelPolicy.activePlayback(rank)==(rank==3));
        check(PanelPolicy.playbackNotice(true,false,null,null));
        check(PanelPolicy.playbackNotice(false,true,null,null));
        check(PanelPolicy.playbackNotice(false,false,"android.app.Notification$MediaStyle",null));
        check(PanelPolicy.playbackNotice(false,false,"android.app.Notification$DecoratedMediaCustomViewStyle",null));
        check(PanelPolicy.playbackNotice(false,false,null,"PLAY_SERVICE_CHANNEL"));
        check(!PanelPolicy.playbackNotice(false,false,"android.app.Notification$MessagingStyle","message"));
        check(!PanelPolicy.playbackNotice(false,false,null,null));
        check(PanelPolicy.progressing(true,0,0));
        check(PanelPolicy.progressing(false,50,100));
        check(!PanelPolicy.progressing(false,100,100));
        check(!PanelPolicy.progressing(false,0,0));
        // An empty/background service, a static status and a finished sticky
        // download must never provide a rotating page.
        check(!PanelPolicy.liveActivity(true,false,false,false,false,0,0));
        check(!PanelPolicy.liveActivity(false,true,false,false,false,0,0));
        check(PanelPolicy.liveActivity(false,true,true,false,false,0,0));
        check(!PanelPolicy.liveActivity(true,false,false,true,false,0,0));
        check(!PanelPolicy.liveActivity(true,false,true,false,false,0,0));
        check(!PanelPolicy.liveActivity(false,false,true,true,false,0,0));
        check(!PanelPolicy.liveActivity(true,false,true,true,false,100,100));
        check(PanelPolicy.liveActivity(true,false,true,true,false,0,0));
        check(PanelPolicy.liveActivity(false,true,false,true,false,0,0));
        check(PanelPolicy.liveActivity(false,false,false,false,true,0,0));
        check(PanelPolicy.liveActivity(false,false,false,false,false,0,100));
        PanelPolicy.Groups groups=new PanelPolicy.Groups();
        check(groups.summary("summary","g"));
        check("summary".equals(groups.child("msg-1","g")));
        check(!groups.summary("summary","g"));
        check(groups.child("msg-2","g")==null);
        groups.remove("msg-1");
        check(!groups.summary("summary","g"));
        check(groups.summary("other","h"));
        check("other".equals(groups.child("msg-2","h")));
        check(groups.summary("summary","g"));
        groups.clear();
        check(groups.summary("other","h"));
        Object token=new Object();
        check(PanelPolicy.playbackChannel(token,token,false));
        check(PanelPolicy.playbackChannel(token,token,true));
        check(!PanelPolicy.playbackChannel(token,new Object(),true));
        check(PanelPolicy.playbackChannel(token,null,true));
        check(!PanelPolicy.playbackChannel(token,null,false));
        check(PanelPolicy.prefer(3,0,1,900));
        check(PanelPolicy.prefer(2,0,1,900));
        check(!PanelPolicy.prefer(2,0,3,0));
        check(!PanelPolicy.prefer(0,0,0,0));
        check(PanelPolicy.prefer(1,10,1,0));
        check(!PanelPolicy.prefer(1,10,1,11));
        check(!PanelPolicy.prefer(3,10,3,1));
        for(int mask=0;mask<32;mask++){
            boolean allowed=PanelPolicy.allowNotification((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,
                    (mask&8)!=0,(mask&16)!=0);
            // A suspended notification, or one blocked by DND, is never promoted.
            boolean blocked=(mask&1)==0 || (mask&10)==2 || (mask&20)==4;
            check(allowed!=blocked);
        }
        PanelPolicy.Banners<String> q = new PanelPolicy.Banners<>();
        check(q.first()==null);
        q.put("A","a",null); q.put("B","b",null); q.put("C","c",null);
        check(q.keys().size()==3);
        for(String key:q.keys())q.put(key,q.get(key),null);
        q.clear();
        q.put("A","a",null); q.put("B","b",null); q.put("C","c",null);
        check(q.first().equals("c"));
        q.put("D","d","C"); q.put("E","e","C");
        check(q.first().equals("c"));
        q.put("C","c2","C");
        check(q.first().equals("c2"));
        q.remove("C");
        check(q.first().equals("e"));
        q.put("B","b2",null);
        check(q.first().equals("b2"));
        q.remove("B"); q.remove("E");
        check(q.first().equals("d"));
        q.remove("D");
        check(q.first().equals("a"));
        q.remove("A");
        check(q.first()==null);
        q.put("A","a",null);
        q.clear();
        check(q.first()==null);

        boolean[] music={false};
        PanelPolicy.Activities<Integer> live=new PanelPolicy.Activities<>(v -> !music[0] || v!=11);
        live.advance();
        check(live.current()==null && live.count()==0);
        for(int i=0;i<12;i++) live.put("k"+i,i);
        check(live.count()==12 && live.current()==11);
        for (int i=11;i>=0;i--) {
            live.advance();
            check(live.current()==i);
        }
        live.advance();
        check(live.current()==11);
        live.put("k3",33); live.put("k12",12);
        check(live.current()==11);
        live.advance();
        check(live.current()==10);
        live.remove("k10");
        check(live.current()==9);
        live.put("k9",99);
        check(live.current()==99);
        live.remove("k1");
        check(live.current()==99);
        live.advance();
        check(live.current()==8);
        music[0]=true;
        check(live.count()==10);
        for(int i=0;i<10;i++){
            live.advance();
            check(live.current()!=11);
        }
        check(live.current()==8);
        music[0]=false;
        check(live.count()==11);
        live.clear();
        live.put("media",11);
        live.advance(); live.advance();
        check(live.current()==11);
        music[0]=true;
        check(live.current()==null && live.count()==0);
        live.remove("media");
        check(live.isEmpty());
        live.put("other",12);
        check(live.focus("other"));
        live.put("media",11);
        check(!live.focus("media"));
        check(!live.focus("invalid"));
        check(live.current()==12);
        live.put("nav",13);
        check(live.focus("nav"));
        check(live.current()==13);
        live.put("other",14);
        check(live.current()==13);
        check(live.keys().size()==3);
        live.advance();
        check(live.current()==14);
        live.selectNewest(0);
        check(live.current()==13);
        live.selectNewest(1);
        check(live.current()==14);
        live.put("other",15);
        live.selectNewest(0);
        check(live.current()==13);
        live.remove("nav");
        live.selectNewest(0);
        check(live.current()==15);
        System.out.println("Panel policies: " + checks + " checks passed");
    }
}
