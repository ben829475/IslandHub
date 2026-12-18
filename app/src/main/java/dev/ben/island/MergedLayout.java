package dev.ben.island;

/** Coordinates relative to the pill, never to the screen. Each lane is a half-open interval. */
final class MergedLayout {
    static final int LEFT=0, CENTER=1, RIGHT=2;
    final int ringX, ringY, size, leftStart, leftEnd, rightStart, rightEnd;
    private MergedLayout(int x,int y,int d,int a,int b,int c,int e) {
        ringX=x; ringY=y; size=d; leftStart=a; leftEnd=b; rightStart=c; rightEnd=e;
    }
    static int height(int requested,int diameter,int border) {
        return Math.max(requested,diameter+2*border);
    }
    static int width(int requested,int size,int side,int gap,int edge,int minLane,int camera) {
        int reserved=side==CENTER?size+2*gap+4*edge:
                camera>0?camera+2*(size+edge+gap):size+3*edge+2*gap;
        return Math.max(requested,2*minLane+reserved);
    }
    static MergedLayout calculate(int width,int height,int ringSize,int side,int innerGap,int edge,int camera) {
        int y=(height-ringSize)/2;
        int pad=edge*2;
        if(side==CENTER) {
            int x=(width-ringSize)/2;
            return new MergedLayout(x,y,ringSize,pad,x-innerGap,x+ringSize+innerGap,width-pad);
        }
        boolean left=side==LEFT;
        int x=left?edge:width-edge-ringSize;
        int a=left?x+ringSize+innerGap:pad;
        int e=left?width-pad:x-innerGap;
        // Without a camera in the way, split just the free space. In the status
        // bar the central exclusion must stay fixed on the physical camera.
        int b=camera>0?(width-camera)/2:(a+e-innerGap)/2;
        int c=camera>0?width-b:b+innerGap;
        return new MergedLayout(x,y,ringSize,a,b,c,e);
    }
    float leftCenter() {return (leftStart+leftEnd)*.5f;}
    float rightCenter() {return (rightStart+rightEnd)*.5f;}
}
