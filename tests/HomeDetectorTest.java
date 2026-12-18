package dev.ben.island;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

public final class HomeDetectorTest {
    private static int count;
    private static void check(boolean passed) {
        if(!passed)throw new AssertionError("Home detector check "+count);
        count++;
    }
    public static void main(String[] args) {
        String launcher="com.sec.android.app.launcher", own="dev.ben.island", ime="com.keyboard";
        HomeDetector state=new HomeDetector(Collections.singleton(launcher),own);
        check(!state.atHome());
        check(!state.accept(null,null,null));
        check(!state.accept("app","app.Main",null));
        check(state.accept(launcher,"com.android.launcher3.Launcher",null));
        check(state.atHome());
        check(!state.accept(launcher,null,null));
        for(String pkg:new String[]{"android","com.android.systemui","com.android.permissioncontroller",
                "com.google.android.permissioncontroller",ime,own,""}) {
            check(!state.accept(pkg,"android.app.Activity",ime));
            check(state.atHome());
        }
        for(String transientType:new String[]{"android.widget.PopupWindow$PopupDecorView","android.widget.Toast",
                "android.app.Dialog","androidx.appcompat.app.AlertDialog","android.view.View","android.widget.FrameLayout",
                "android.inputmethodservice.KeyboardView","android.view.inputmethod.InputMethod",
                "com.keyboard.InputMethodService"}) {
            check(!state.accept("overlay",transientType,null));
            check(state.atHome());
        }
        check(!state.accept(own,own+".CapsuleWindow",ime));
        check(state.accept("com.android.settings","com.android.settings.Settings",ime));
        check(!state.atHome());
        for(String screen:new String[]{"Home","Options","Scenes","Permissions","SourceApps","PlayerChannels"}) {
            check(state.accept(launcher,"android.widget.FrameLayout",ime));
            check(state.accept(own,own+"."+screen,ime));
            check(!state.atHome());
        }
        HomeDetector several=new HomeDetector(new HashSet<>(Arrays.asList(launcher,"alt.home")),own);
        check(several.accept("alt.home","alternate.Launcher",ime));
        check(!several.accept(launcher,"launcher.Main",ime));
        check(several.accept("app",null,ime));
        check(!several.atHome());
        System.out.println("Home detection: "+count+" checks passed");
    }
}
