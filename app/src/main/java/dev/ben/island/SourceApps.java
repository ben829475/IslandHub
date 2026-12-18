package dev.ben.island;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Only explicit exclusions are saved. The launcher query is for the picker, never an allowlist. */
public final class SourceApps extends Page {
    private static final String KEY="excludedApps";
    private final Set<String> excluded=new TreeSet<>();
    private final ArrayList<App> installed=new ArrayList<>(), shown=new ArrayList<>();
    private final AppList adapter=new AppList();
    private boolean blockedOnly, loading=true;
    private String query="";
    private Thread loader;
    private ListView list;
    private TextView all, blocked, reset, empty;
    private EditText search;

    private static final class App {
        final String pkg, name, terms;
        App(String pkg,String name) {
            this.pkg=pkg;
            this.name=name;
            terms=(name+" "+pkg).toLowerCase(Locale.ROOT);
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(state!=null){
            query=state.getString("query","");
            blockedOnly=state.getBoolean("blocked",false);
        }
        excluded.addAll(p.getStringSet(KEY,Collections.emptySet()));

        // Replace the ordinary scrolling body with a recycling list for large installations.
        LinearLayout frame=(LinearLayout)scroll.getParent();
        scroll.setVisibility(View.GONE);
        list=new ListView(this);
        list.setDivider(new android.graphics.drawable.ColorDrawable(hair));
        list.setDividerHeight(1);
        list.setBackground(round(surface,22));
        list.setClipToOutline(true);
        list.setAdapter(adapter);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,0,1);
        lp.setMargins(body.getPaddingLeft(),dp(4),body.getPaddingRight(),dp(12));
        frame.addView(list,lp);
        empty=text("",15,muted,false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(20),dp(16),dp(20),dp(16));
        frame.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        list.setEmptyView(empty);
        rebuild();
        loader=new Thread(this::loadLaunchers,"IslandSourcePicker");
        loader.start();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("query",query);
        out.putBoolean("blocked",blockedOnly);
    }

    @Override protected void onDestroy() {
        if(loader!=null)loader.interrupt();
        super.onDestroy();
    }

    private void loadLaunchers() {
        PackageManager pm=getApplicationContext().getPackageManager();
        ArrayList<App> apps=new ArrayList<>();
        HashSet<String> seen=new HashSet<>();
        seen.add(getPackageName());
        try {
            Intent launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for(ResolveInfo item:pm.queryIntentActivities(launch,0)) {
                if(Thread.currentThread().isInterrupted())return;
                if(item.activityInfo==null)continue;
                String pkg=item.activityInfo.packageName;
                if(pkg==null || !seen.add(pkg))continue;
                String name=pkg;
                try {
                    CharSequence label=item.loadLabel(pm);
                    if(!TextUtils.isEmpty(label))name=label.toString();
                } catch(RuntimeException ignored) {}
                apps.add(new App(pkg,name));
            }
            Collator collator=Collator.getInstance();
            apps.sort((a,b)->collator.compare(a.name,b.name));
        } catch(RuntimeException ignored) {
            // Manual exclusions and previously saved entries remain accessible.
        }
        runOnUiThread(()->{
            if(isFinishing() || isDestroyed())return;
            installed.addAll(apps);
            loading=false;
            refresh();
        });
    }

    @Override void populate() {
        header("通知来源",null,true,this::manual,"按包名排除");
        LinearLayout box=line();
        box.setBackground(round(surface,16));
        search=new EditText(this);
        search.setSingleLine();
        search.setTextSize(15);
        search.setBackground(null);
        search.setTextColor(ink);
        search.setHintTextColor(muted);
        search.setPadding(dp(14),dp(10),0,dp(10));
        search.setHint("搜索应用名称或包名");
        search.setImeOptions(EditorInfo.IME_ACTION_DONE);
        search.setText(query);
        search.setSelection(query.length());
        box.addView(search,new LinearLayout.LayoutParams(0,-2,1));
        TextView clear=link("清空",()->search.setText(""));
        clear.setContentDescription("清空搜索");
        clear.setVisibility(query.isEmpty()?View.INVISIBLE:View.VISIBLE);
        box.addView(clear);
        toolbar.addView(box);
        LinearLayout tabs=line();
        all=link("所有应用",()->select(false));
        blocked=link("",()->select(true));
        reset=link("恢复全部",this::restore);
        tabs.addView(all,new LinearLayout.LayoutParams(0,-2,1));
        tabs.addView(blocked,new LinearLayout.LayoutParams(0,-2,1.2f));
        tabs.addView(reset);
        toolbar.addView(tabs);
        TextView note=text("默认接收所有应用。关闭开关只在浮岛隐藏该应用的通知，不影响音乐控制和系统通知。",13,muted,false);
        note.setPadding(dp(7),dp(5),dp(7),dp(6));
        toolbar.addView(note);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            @Override public void onTextChanged(CharSequence s,int a,int b,int c) {}
            @Override public void afterTextChanged(Editable s) {
                query=s.toString();
                clear.setVisibility(query.isEmpty()?View.INVISIBLE:View.VISIBLE);
                refresh();
                list.setSelection(0);
            }
        });
        refresh();
    }

    private void select(boolean value) {
        blockedOnly=value;
        refresh();
        list.setSelection(0);
    }

    private void refresh() {
        all.setSelected(!blockedOnly);
        blocked.setSelected(blockedOnly);
        all.setBackground(blockedOnly?null:round(tint,15));
        blocked.setBackground(blockedOnly?round(tint,15):null);
        blocked.setText("已排除 "+excluded.size());
        reset.setVisibility(excluded.isEmpty()?View.GONE:View.VISIBLE);
        String term=query.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        Set<String> missing=new TreeSet<>(excluded);
        for(App app:installed) {
            boolean isBlocked=missing.remove(app.pkg);
            if((!blockedOnly || isBlocked) && app.terms.contains(term))shown.add(app);
        }
        // Include system components, hidden apps and uninstalled packages in the restore list.
        for(String pkg:missing)if(pkg.toLowerCase(Locale.ROOT).contains(term))
            shown.add(new App(pkg,"按包名排除"));
        empty.setText(loading?"正在加载应用…":blockedOnly && excluded.isEmpty()?"当前没有排除任何应用":
                "未找到匹配应用，可在右上角按包名排除。");
        adapter.notifyDataSetChanged();
    }

    private void save() {
        p.edit().putStringSet(KEY,new HashSet<>(excluded)).apply();
        Hub.sync(this);
        refresh();
    }

    private void restore() {
        new AlertDialog.Builder(this).setTitle("恢复所有通知来源？")
                .setMessage("浮岛将重新接收已排除的 "+excluded.size()+" 个应用的通知。")
                .setNegativeButton("取消",null).setPositiveButton("恢复全部",(d,i)->{
                    excluded.clear();
                    save();
                    select(false);
                }).show();
    }

    private void manual() {
        EditText input=new EditText(this);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint("com.example.app");
        input.setText(query.trim());
        input.selectAll();
        LinearLayout holder=column();
        holder.setPadding(dp(22),0,dp(22),0);
        holder.addView(input);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("按包名排除")
                .setMessage("可输入没有桌面图标的应用或系统组件的完整包名。")
                .setView(holder).setPositiveButton("排除",null).setNegativeButton("取消",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String pkg=input.getText().toString().trim();
            if(pkg.length()>255 || !(pkg.equals("android") || pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))) {
                input.setError("请输入完整的应用包名");return;
            }
            if(getPackageName().equals(pkg)) {input.setError("浮岛已忽略自身通知");return;}
            if(excluded.add(pkg))save();
            dialog.dismiss();
            search.setText(pkg);
            search.setSelection(pkg.length());
            select(true);
        });
    }

    private final class AppList extends BaseAdapter {
        @Override public int getCount() {return shown.size();}
        @Override public App getItem(int position) {return shown.get(position);}
        @Override public long getItemId(int position) {return position;}
        @Override public View getView(int position,View recycled,ViewGroup parent) {
            AppRow row=recycled instanceof AppRow?(AppRow)recycled:new AppRow();
            row.bind(getItem(position));
            return row;
        }
    }

    private final class AppRow extends LinearLayout {
        private final TextView name=text("",16,ink,false), pkg=text("",13,muted,false);
        private final Switch enabled=new Switch(SourceApps.this);
        AppRow() {
            super(SourceApps.this);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(17),dp(12),dp(16),dp(12));
            LinearLayout labels=column();
            labels.setPadding(0,0,dp(8),0);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            pkg.setPadding(0,dp(4),0,0);
            pkg.setMaxLines(2);
            pkg.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(name);
            labels.addView(pkg);
            addView(labels,new LayoutParams(0,-2,1));
            enabled.setShowText(false);
            enabled.setSwitchMinWidth(dp(47));
            enabled.setThumbTintList(ColorStateList.valueOf(0xffffffff));
            enabled.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},
                    new int[]{Hub.dark(SourceApps.this)?0xff1bbb96:0xff00856c,
                              Hub.dark(SourceApps.this)?0xff526361:0xffadbcb9}));
            addView(enabled);
            tap(this,enabled::performClick);
        }
        void bind(App app) {
            name.setText(app.name);
            pkg.setText(app.pkg);
            enabled.setContentDescription(app.name+" "+app.pkg+" 的浮岛通知");
            enabled.setOnCheckedChangeListener(null);
            enabled.setChecked(!excluded.contains(app.pkg));
            enabled.jumpDrawablesToCurrentState();
            enabled.setOnCheckedChangeListener((v,on)->{
                if(on?excluded.remove(app.pkg):excluded.add(app.pkg))save();
            });
        }
    }
}
