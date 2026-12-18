package dev.ben.island;

/** Scene choices narrow the two master switches. They can never enable a module. */
final class ScenePolicy {
    static final String LOCK="lock", HOME="home", APP="app";
    static final int ISLAND=1, ICON=2, BOTH=ISLAND|ICON, MERGED=4;
    static final int FOLLOW=0, JOIN=1, APART=2;

    static int mask(boolean island,boolean icon) {
        return (island?ISLAND:0) | (icon?ICON:0);
    }
    static int resolve(int master,int allowed,int layout,boolean globalMerge) {
        int modules=master & allowed & BOTH;
        boolean joined=layout==JOIN || (layout==FOLLOW && globalMerge);
        return modules==BOTH && joined ? modules|MERGED : modules;
    }
    static String scene(boolean locked,boolean distinguish,boolean home) {
        return locked?LOCK:distinguish && home?HOME:APP;
    }
    static boolean allowInteraction(boolean locked,boolean visible,boolean interactive) {
        return !locked && visible && interactive;
    }
    static boolean visible(boolean locked,boolean immersive,boolean hideFullscreen) {
        return locked || !immersive || !hideFullscreen;
    }
}
