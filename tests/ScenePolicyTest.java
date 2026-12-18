package dev.ben.island;

import static dev.ben.island.ScenePolicy.*;

public final class ScenePolicyTest {
    private static int checks;
    private static void check(boolean condition) {
        if(!condition)throw new AssertionError("scene check "+checks);
        checks++;
    }
    public static void main(String[] args) {
        for(int master=0;master<=BOTH;master++) {
            for(int allowed=0;allowed<=BOTH;allowed++) {
                for(int layout=FOLLOW;layout<=APART;layout++) {
                    for(boolean global:new boolean[]{false,true}) {
                        int actual=resolve(master,allowed,layout,global);
                        check((actual&BOTH)==(master&allowed));
                        check((actual&MERGED)!=0 == (master==BOTH && allowed==BOTH &&
                                (layout==JOIN || (layout==FOLLOW && global))));
                        if((actual&ISLAND)==0)check(actual==0 || actual==ICON);
                    }
                }
            }
        }
        for(int bits=0;bits<8;bits++) {
            boolean locked=(bits&1)!=0, different=(bits&2)!=0, home=(bits&4)!=0;
            String scene=scene(locked,different,home);
            check(scene.equals(locked?LOCK:different && home?HOME:APP));
            check(allowInteraction(locked,different,home)==(!locked && different && home));
            check(visible(locked,different,home)==(locked || !(different && home)));
        }
        // Combined at home, ring only on lock, nothing inside an app.
        check(resolve(BOTH,mask(false,true),FOLLOW,true)==ICON);
        check(resolve(BOTH,mask(true,true),JOIN,false)==(BOTH|MERGED));
        check(resolve(BOTH,mask(false,false),JOIN,true)==0);
        check(resolve(ISLAND,mask(false,true),FOLLOW,true)==0);
        System.out.println("Scene choices: "+checks+" checks passed");
    }
}
