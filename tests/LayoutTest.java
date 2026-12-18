package dev.ben.island;

public final class LayoutTest {
    private static int checks;
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Check " + checks);
        checks++;
    }
    public static void main(String[] args) {
        for(int mask=0; mask<8; mask++) {
            boolean allowed=(mask&4)!=0, island=(mask&2)!=0, icon=(mask&1)!=0;
            check(LayoutModel.shouldRun(allowed,island,icon)==(mask>=5));
        }
        LayoutModel m=new LayoutModel();
        for(boolean left : new boolean[]{true,false}) {
            for(int w:new int[]{720,1080,1440}) {
                int anchor=left?32:w-64-32;
                for(int t=0;t<300;t++) {
                    m.tick();
                    LayoutModel.Position pos=m.position(w,2400,64,left,32,11);
                    check(pos.x==anchor && pos.y==11);
                }
                check(m.setMotion(true));
                for(int t=0;t<9;t++) {
                    LayoutModel.Position pos=m.position(w,2400,64,left,32,11);
                    check(Math.abs(pos.x-anchor)<=1 && Math.abs(pos.y-11)<=1);
                    check((pos.x==anchor && pos.y==11)==(t==0));
                    check(!m.setMotion(true));
                    m.tick();
                }
                check(m.position(w,2400,64,left,32,11).x==anchor);
                m.tick();
                check(m.setMotion(false));
                check(m.position(w,2400,64,left,32,11).x==anchor);
                check(!m.moving());
            }
        }
        m.setMotion(true);
        for(int i=0;i<100;i++) {
            LayoutModel.Position pos=m.position(1080,2400,65,false,0,0);
            check(pos.x>=0 && pos.x<=1015 && pos.y>=0 && pos.y<=2335);
            m.tick();
        }
        for(int width:new int[]{132,158,235,250,396,444,645}) {
            for(int height:new int[]{26,30,42,45,74,90}) {
                int x=(1080-width)/2;
                int cut=LayoutModel.leftTrim(width,height,true);
                check(LayoutModel.leftTrim(width,height,false)==0);
                check(x+cut+width-cut==x+width);
                check(Math.abs(x+cut+height/2-540)<=1);
                check(width-cut-height>0);
            }
        }
        check(LayoutModel.top(5,98,6,2300,false)==5);
        check(LayoutModel.top(5,98,6,2300,true)==104);
        check(LayoutModel.top(120,98,6,2300,true)==120);
        for(int bits=0;bits<8;bits++) {
            boolean manual=(bits&1)!=0, elevated=(bits&2)!=0, grip=(bits&4)!=0;
            int top=LayoutModel.top(5,98,6,2300,manual);
            int height=LayoutModel.touchHeight(90,top,98,elevated,grip,32);
            boolean handle=LayoutModel.needGrip(true,elevated,grip,top+height,98,40);
            check(elevated || top+height>=130 || handle);
            check(top==(manual?104:5));
            check(!handle || grip && !elevated && !manual);
            check(grip || !handle);
            check(height==(manual || elevated || grip?90:125));
            check(!LayoutModel.needGrip(false,elevated,grip,95,98,40));
        }
        check(LayoutModel.visible(true,false));
        check(LayoutModel.visible(false,true));
        check(!LayoutModel.visible(true,true));
        check(LayoutModel.visible(false,false));
        for(int side=0;side<3;side++) for(int size:new int[]{15,22,34,50}) {
            int h=MergedLayout.height(26,size,3);
            check(h>=26 && h>=size+6);
            for(int camera:new int[]{0,side==1?0:Math.max(h,36)}) {
                int width=MergedLayout.width(132,size,side,4,4,39,camera);
                check(width>=132);
                MergedLayout r=MergedLayout.calculate(width,h,size,side,4,4,camera);
                check(r.leftEnd-r.leftStart>=39 && r.rightEnd-r.rightStart>=39);
                check(r.ringX>1 && r.ringX+r.size+1<width);
                check(r.ringY>1 && r.ringY+r.size+1<h);
            }
        }
        check(LayoutModel.leftTrim(234,44,true)+189==284);
        System.out.println("Layout + toggles: " + checks + " assertions passed");
    }
}
