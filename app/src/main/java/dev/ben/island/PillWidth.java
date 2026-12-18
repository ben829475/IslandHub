package dev.ben.island;

/** All lengths are physical pixels. Width is always measured from the saved idle layout. */
final class PillWidth {
    final int base,maximum,left;
    final boolean oneSided;
    // Keep the saved center and the minimum readable lanes when reserving
    // status bar space. Stored widths and offsets are never overwritten.
    static int reserveLeft(int screen,int width,int offset,int minimum,int reserve) {
        if(reserve<=0)return width;
        int room=Math.min(screen-reserve,screen+2*offset-2*reserve);
        int budget=Math.max(0,width-minimum);
        int needed=Math.max(0,width-room);
        return width-Math.min(budget-budget%2,needed+needed%2);
    }
    PillWidth(int screen,int base,int left,boolean oneSided,int limit,int edge) {
        this(screen,base,left,oneSided,limit,edge,0);
    }
    PillWidth(int screen,int base,int left,boolean oneSided,int limit,int edge,int reserve) {
        this.base=base;
        this.left=left;
        this.oneSided=oneSided;
        int endSpace=screen-left-base-edge;
        int extra=oneSided?endSpace:2*Math.min(left-Math.max(edge,reserve),endSpace);
        int room=Math.min(Math.max(0,extra),Math.max(0,limit-base));
        maximum=base+(oneSided?room:room-room%2);
    }
    int x(int width) {
        return oneSided?left:left-(width-base)/2;
    }
    int frame(int width) {
        int extra=LayoutModel.limit(width-base,maximum-base);
        // Even increments keep the ring at the same physical pixel on odd screens too.
        return base+(oneSided?extra:extra-extra%2);
    }
    int fit(int needLeft,int needRight,int roomLeft,int roomRight,int minExtra,int quantum) {
        int deficit=Math.max(needLeft-roomLeft,needRight-roomRight);
        int extra=Math.max(minExtra,(oneSided?1:2)*deficit);
        int step=Math.max(1,quantum);
        // Round up to a small number of stable sizes instead of tracking each new digit.
        return frame(base+((extra+step-1)/step)*step);
    }
    int respectIndicator(int x,int size,int space) {
        if(x>=left+base)return frame(base+(oneSided?1:2)*(x-left-base-space));
        if(!oneSided && x+size<=left)return frame(base+2*(left-x-size-space));
        return maximum;
    }
}
