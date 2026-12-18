package dev.ben.island;

/** All bounds in these checks are physical pixels, with exclusive end coordinates. */
public final class MergedLayoutTest {
    private static int checks;
    private static String scenario;

    private static void check(boolean ok,String reason) {
        if(!ok)throw new AssertionError(reason+" ("+scenario+")");
        checks++;
    }

    private static MergedLayout verify(int w,int h,int size,int side,int gap,int edge,int camera) {
        scenario=w+"x"+h+", size="+size+", side="+side+", gap="+gap+", edge="+edge+", camera="+camera;
        MergedLayout m=MergedLayout.calculate(w,h,size,side,gap,edge,camera);
        int end=m.ringX+m.size;
        check(m.size==size,"valid ring size changed");
        check(m.ringX>=0 && end<=w && m.ringY>=0 && m.ringY+m.size<=h,"ring outside capsule");
        check(Math.abs(2*m.ringY+m.size-h)<=1,"ring off vertical center");
        check(m.leftStart>=0 && m.leftStart<m.leftEnd,"left column empty or clipped");
        check(m.rightStart<m.rightEnd && m.rightEnd<=w,"right column empty or clipped");
        check(m.rightStart-m.leftEnd>=gap,"text columns overlap or lack separation");
        if(camera==0) {
            int leftWidth=m.leftEnd-m.leftStart,rightWidth=m.rightEnd-m.rightStart;
            check(Math.abs(leftWidth-rightWidth)<=1,"uneven split of free space");
        }
        if(side==0) {
            check(m.ringX==edge,"left edge inset");
            check(m.leftStart-end==gap,"left ring gap");
        } else if(side==2) {
            check(w-end==edge,"right edge inset");
            check(m.ringX-m.rightEnd==gap,"right ring gap");
        } else {
            check(Math.abs(2*m.ringX+m.size-w)<=1,"ring off horizontal center");
            check(m.ringX-m.leftEnd==gap,"center ring left gap");
            check(m.rightStart-end==gap,"center ring right gap");
        }
        if(camera>0) {
            // Half-pixel centers may round either way, but no pixel of the hole may be lost.
            check(m.rightStart-m.leftEnd>=camera,"camera clearance too narrow");
            check(2*m.leftEnd<=w-camera+1,"left text over camera");
            check(2*m.rightStart>=w+camera-1,"right text over camera");
            check(2*end<=w-camera+1 || 2*m.ringX>=w+camera-1,"ring over camera");
        }
        return m;
    }

    private static void mirror(MergedLayout a,MergedLayout b,int w) {
        check(a.ringY==b.ringY && a.size==b.size,"mirroring changed ring height or size");
        check(Math.abs(a.ringX+b.ringX+a.size-w)<=1,"ring positions asymmetric");
        check(Math.abs(a.leftStart+b.rightEnd-w)<=1,"outer left inset asymmetric");
        check(Math.abs(a.leftEnd+b.rightStart-w)<=1,"inner left inset asymmetric");
        check(Math.abs(a.rightStart+b.leftEnd-w)<=1,"inner right inset asymmetric");
        check(Math.abs(a.rightEnd+b.leftStart-w)<=1,"outer right inset asymmetric");
    }

    private static void sides(int w,int h,int size,int gap,int edge,int camera) {
        MergedLayout left=verify(w,h,size,0,gap,edge,camera);
        MergedLayout right=verify(w,h,size,2,gap,edge,camera);
        mirror(left,right,w);
    }

    public static void main(String[] args) {
        for(float density:new float[]{1f,1.5f,2.625f,3.5f}) {
            int edge=Math.round(4*density), minText=Math.round(12*density);
            for(int width:new int[]{132,158,250}) {
                for(int height:new int[]{26,30,42,56}) {
                    for(int ring:new int[]{15,22,34,50}) {
                        if(ring>height-6)continue;
                        int w=Math.round(width*density),h=Math.round(height*density);
                        int size=Math.round(ring*density);
                        for(int gap:new int[]{1,Math.round(4*density)}) {
                            MergedLayout center=verify(w,h,size,1,gap,edge,0);
                            mirror(center,center,w);
                            sides(w,h,size,gap,edge,0);
                            // The caller limits ring size to leave room for text on both sides.
                            if(w>=h+2*(size+edge+gap+minText))sides(w,h,size,gap,edge,h);
                        }
                    }
                }
            }
        }
        // First valid width for a 50 px ring and 56 px camera, then one odd spare pixel.
        sides(196,56,50,4,4,56);
        sides(197,56,50,4,4,56);
        System.out.println("Merged layout: "+checks+" assertions passed");
    }
}
