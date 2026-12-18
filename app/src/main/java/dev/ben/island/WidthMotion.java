package dev.ben.island;

import android.animation.ValueAnimator;
import android.view.animation.PathInterpolator;

/** Smoothly redirect a running transition without jumping back to the clock width. */
final class WidthMotion {
    interface Target {void changed(int width);}
    private final ValueAnimator animation=new ValueAnimator();
    private PillWidth bounds;
    private int current,goal;
    WidthMotion(Target onFrame) {
        animation.setInterpolator(new PathInterpolator(.22f,.72f,.22f,1f));
        animation.addUpdateListener(a->{
            int next=bounds.frame((Integer)a.getAnimatedValue());
            if(next!=current) {
                current=next;
                onFrame.changed(current);
            }
        });
    }
    int move(PillWidth geometry,int target,boolean animate) {
        int next=geometry.frame(target);
        boolean same=bounds!=null && geometry.base==bounds.base && geometry.left==bounds.left
                && geometry.oneSided==bounds.oneSided;
        bounds=geometry;
        if(!animate || !same || !ValueAnimator.areAnimatorsEnabled()) {
            animation.cancel();
            return current=goal=next;
        }
        if(next==goal && (animation.isStarted() || next==current))return current;
        animation.cancel();
        current=geometry.frame(current);
        goal=next;
        if(goal!=current) {
            animation.setIntValues(current,goal);
            animation.setDuration(goal>current?270:330);
            animation.start();
        }
        return current;
    }
    void stop(){animation.cancel();bounds=null;}
}
