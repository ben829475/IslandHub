package dev.ben.island;

import java.util.Set;

/** Retains the home role and a single bit, never a foreground-app history. */
final class HomeDetector {
    private final Set<String> launchers;
    private final String self;
    private boolean home;
    HomeDetector(Set<String> launchers,String self) {
        this.launchers=launchers;
        this.self=self;
    }
    boolean atHome() { return home; }

    boolean accept(String pkg,String type,String keyboard) {
        if(pkg==null || pkg.isEmpty() || pkg.equals("android") || pkg.equals("com.android.systemui")
                || pkg.equals("com.android.permissioncontroller") || pkg.equals("com.google.android.permissioncontroller")
                || pkg.equals(keyboard))return false;
        if(type==null)type="";
        // The island itself can emit a window event as it is attached or resized.
        // The settings activities, in contrast, belong to the application scene.
        if(pkg.equals(self) && !(type.equals(self+".Home") || type.equals(self+".Options")
                || type.equals(self+".Scenes") || type.equals(self+".Permissions")
                || type.equals(self+".PlayerChannels") || type.equals(self+".SourceApps")))return false;
        if(type.startsWith("android.inputmethodservice.") || type.startsWith("android.view.inputmethod.")
                || type.startsWith("android.widget.PopupWindow") || type.startsWith("android.widget.Toast")
                || type.equals("android.app.Dialog") || type.endsWith(".AlertDialog")
                || type.endsWith(".InputMethodService"))return false;
        boolean next=launchers.contains(pkg);
        if(!next && (type.startsWith("android.widget.") || type.startsWith("android.view.")))return false;
        if(next==home)return false;
        home=next;
        return true;
    }
}
