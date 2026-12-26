// SPDX-License-Identifier: LGPL-2.1-only
package com.winlator;
import com.winlator.xserver.XKeycode;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

import android.view.*;
import android.widget.*;
import com.winlator.container.*;
import com.winlator.xenvironment.*;
import com.winlator.box64.Box64Preset;
import java.io.*;
import java.util.Locale;
import org.json.JSONObject;

/** One dedicated Wine prefix. No Android storage permissions or session bridge. */
public final class Deskport {
    static final int INK=0xfff2f5fb, MUTED=0xffa9b3c4, BG=0xff10141b, CARD=0xff1c232e,
            GOLD=0xff83e1c1, BLUE=0xffa8c7fa;
    static final String PREF="deskport";
    final MainActivity a;
    TextView status, title, detail;
    Button primary, secondary,repair,cache;
    LinearLayout apps;
    ProgressBar bar;
    Container box;
    boolean busy;

    Deskport(MainActivity activity) {
        a=activity;
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout page=column(a,24);
        scroll.addView(page);
        page.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label(a,"▰   DESKPORT     /     ARM64",14,GOLD);
        brand.setLetterSpacing(.10f);
        page.addView(brand);
        page.addView(label(a,"Windows desktop",32,INK));
        page.addView(label(a,"Local workspace  ·  Wine + Box64",15,MUTED));
        gap(page,20);
        LinearLayout card=column(a,18);
        card.setBackground(shape(a,CARD,18));
        page.addView(card);
        title=label(a,"",20,INK);
        card.addView(title);
        status=label(a,"",15,MUTED);
        card.addView(status);
        bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        card.addView(bar);
        gap(card,12);
        primary=button(card,"",GOLD,BG);
        secondary=button(card,"",0xff2c3746,INK);
        apps=column(a,0);page.addView(apps);
        cache=button(page,"",CARD,BLUE);
        repair=button(page,"Install / repair .NET (Wine Mono)",CARD,BLUE);
        gap(page,8);
        detail=label(a,"",14,MUTED);
        page.addView(detail);
        Button tools=button(page,"Runtime tools",CARD,BLUE);
        tools.setOnClickListener(v->tools(a));
        TextView credit=label(a,"Winlator 11.3  /  Wine + Box64   ·   Unofficial build",12,MUTED);
        credit.setGravity(Gravity.CENTER);
        page.addView(credit);
        a.setContentView(scroll);
        refresh();
    }

    static int dp(Context c,int v){return Math.round(c.getResources().getDisplayMetrics().density*v);}
    static GradientDrawable shape(Context c,int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(c,radius)); return d;
    }
    static LinearLayout column(Context c,int pad){
        LinearLayout p=new LinearLayout(c);p.setOrientation(LinearLayout.VERTICAL);
        int n=dp(c,pad);p.setPadding(n,n,n,n);return p;
    }
    static TextView label(Context c,String text,int size,int color){
        TextView t=new TextView(c);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,dp(c,5),0,dp(c,5)); t.setLineSpacing(0,1.12f);
        if(size>=20)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    static void gap(LinearLayout p,int height){p.addView(new View(p.getContext()),1,dp(p.getContext(),height));}
    static Button button(LinearLayout p,String text,int bg,int fg){
        Context c=p.getContext();
        Button b=new Button(c); b.setText(text);b.setAllCaps(false);b.setTextSize(15);b.setPadding(dp(c,4),0,dp(c,4),0);
        b.setTextColor(fg);b.setBackground(shape(c,bg,12));
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,dp(c,50));
        l.topMargin=dp(c,8);p.addView(b,l);return b;
    }
    void action(Button b,String text,Runnable click){
        b.setVisibility(View.VISIBLE); b.setText(text); b.setOnClickListener(v->{if(!busy)click.run();});
    }
    void waiting(String message){
        apps.setVisibility(View.GONE);cache.setVisibility(View.GONE);repair.setVisibility(View.GONE);busy=true; title.setText(message);status.setText("Keep Deskport open while this finishes.");
        primary.setVisibility(View.GONE);secondary.setVisibility(View.GONE);
        bar.setVisibility(View.VISIBLE);bar.setIndeterminate(true);
        event(a,false,message);
    }
    void error(String message){
        refresh();status.setTextColor(0xffffa79f);status.setText(message);event(a,false,message);
    }
    void refresh(){
        if(a.isFinishing()||a.isDestroyed())return;
        busy=false;status.setTextColor(MUTED);
        cache.setVisibility(View.GONE);repair.setVisibility(View.GONE);apps.setVisibility(View.GONE);
        secondary.setVisibility(View.GONE);bar.setVisibility(View.GONE);
        RootFS fs=RootFS.find(a);
        boolean ready=fs.isValid() && fs.getVersion()>=RootFSInstaller.LATEST_VERSION;
        detail.setText("Use Android Back inside the desktop to access the keyboard, shortcuts and Exit.");
        if(!ready){
            title.setText("1   Prepare Windows runtime");
            status.setText("Unpack Wine and Box64 in private app storage. Allow several GB of free space for setup and updates.");
            action(primary,"Prepare runtime",()->{
                waiting("Preparing runtime");
                RootFSInstaller.install(a);
            });
            return;
        }
        ContainerManager manager=new ContainerManager(a);
        box=null;
        for(Container c:manager.getContainers())if("Deskport".equals(c.getName())){box=c;break;}
        if(box==null){
            title.setText("2   Create desktop");
            status.setText("Set up a private 1280 × 720 desktop with the Box64 stability preset.");
            action(primary,"Create desktop",()->{
                waiting("Creating desktop");
                JSONObject data=new JSONObject();
                try {
                    data.put("name","Deskport").put("drives","D:"+storage(a).getAbsolutePath()).put("box64Preset",Box64Preset.STABILITY)
                        .put("screenSize","1280x720").put("startupSelection",0);
                }catch(Exception e){error("Could not set desktop options.");return;}
                manager.createContainerAsync(data,c->{
                    if(c==null)error("Desktop creation failed. Check free space and retry.");
                    else refresh();
                });
            });
            return;
        }

        apps.removeAllViews();apps.setVisibility(View.VISIBLE);
        title.setText("Desktop ready");
        status.setText("C:   Installed apps     •     D:   My files\n"+box.getScreenSize()+"   /   changes saved locally");
        action(primary,"Start desktop",()->launch(null));
        action(secondary,"Browse the web",()->browser("https://www.google.com/"));
        action(button(apps,"",CARD,BLUE),"Import file to D:",()->a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),741));
        action(button(apps,"",CARD,BLUE),"My files (D:)",this::files);
        File exe=WindowsFiles.installed(box.getUserDir());
        File setup=setupFile();
        if(exe!=null)action(cache,"Open Discord.exe",()->launch(exe));
        else if(WindowsFiles.windowsProgram(setup))action(cache,"Run DiscordSetup.exe",()->confirm(setup));
        else action(cache,"Download Discord for Windows",()->download(setup));
        File chrome=new File(box.getRootDir(),".wine/drive_c/Program Files/Google/Chrome/Application/chrome.exe");
        File localChrome=new File(box.getUserDir(),"AppData/Local/Google/Chrome/Application/chrome.exe");
        File browser=WindowsFiles.windowsProgram(localChrome)?localChrome:chrome;
        if(WindowsFiles.windowsProgram(browser))action(button(apps,"",CARD,BLUE),"Open chrome.exe",()->launch(browser));
        else action(button(apps,"",CARD,BLUE),"Get Chrome for Windows",()->browser("https://www.google.com/chrome/?platform=win64"));
        action(repair,"Install / repair .NET (Wine Mono)",()->new AlertDialog.Builder(a)
            .setTitle("Install Wine Mono 10.1?").setMessage("Wait for installation to finish, then use Back and Exit.")
            .setPositiveButton("Install",(d,w)->mono()).setNegativeButton("Cancel",null).show());
        detail.setText("Use Import file for browser downloads. Open D: inside Wine to install programs. Back opens the shortcut menu. Only run software you trust.");
    }
    static File storage(Context a){
        File dir=new File(a.getFilesDir(),"exchange");dir.mkdirs();return dir;
    }
    void browser(String url){
        android.net.Uri uri=android.net.Uri.parse(url);
        androidx.browser.customtabs.CustomTabsIntent tabs=new androidx.browser.customtabs.CustomTabsIntent.Builder().setShowTitle(true).build();
        tabs.intent.setPackage("com.android.chrome");
        try{tabs.launchUrl(a,uri);}catch(android.content.ActivityNotFoundException e){
            tabs.intent.setPackage(null);
            try{tabs.launchUrl(a,uri);}catch(android.content.ActivityNotFoundException missing){error("Install a browser to open web links.");}
        }
    }
    File exporting;
    void files(){
        File[] list=storage(a).listFiles(f->f.isFile() && !java.nio.file.Files.isSymbolicLink(f.toPath()) && !f.getName().startsWith("."));
        if(list==null||list.length==0){
            new AlertDialog.Builder(a).setTitle("D: is empty").setMessage("Choose Import file to copy a download here.").setPositiveButton("OK",null).show();return;
        }
        java.util.Arrays.sort(list,(x,y)->Long.compare(y.lastModified(),x.lastModified()));
        String[] names=new String[list.length];
        for(int i=0;i<list.length;i++)names[i]=list[i].getName();
        new AlertDialog.Builder(a).setTitle("My files (D:)").setItems(names,(d,i)->{
            File f=list[i];
            boolean program=f.getName().matches("[A-Za-z0-9_ .()-]+\\.[Ee][Xx][Ee]") && WindowsFiles.windowsProgram(f);
            String[] choices=program?new String[]{"Save a copy","Run in Wine"}:new String[]{"Save a copy","Open desktop"};
            new AlertDialog.Builder(a).setTitle(names[i]).setItems(choices,(dialog,index)->{
                if(index==0){
                    exporting=f;
                    a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,f.getName()),740);
                }else if(program)confirm(f);else launch(null);
            }).show();
        }).show();
    }
    void confirm(File exe){
        new AlertDialog.Builder(a).setTitle("Run "+exe.getName()+"?").setMessage("This program can access your Wine desktop and D: files. Only continue if you trust its source.")
            .setNegativeButton("Cancel",null).setPositiveButton("Run",(d,w)->launch(exe)).show();
    }
    void launch(File exe){
        if(exe!=null && !WindowsFiles.windowsProgram(exe)){error("The selected Windows program is missing or invalid.");return;}
        event(a,false,exe==null?"Opening Wine desktop":"Starting "+exe.getName()+" in Wine");
        Intent i=new Intent(a,XServerDisplayActivity.class);
        i.putExtra("container_id",box.id);
        if(exe!=null)i.putExtra("exec_path",exe.getAbsolutePath());
        a.startActivity(i);
    }
    void download(File dest){
        waiting("Downloading Discord for Windows");
        new Thread(()->{
            try {
                WindowsFiles.download(dest,new WindowsFiles.Listener(){
                    public void response(String host,int code){event(a,true,"GET   "+code+"   "+host);}
                    public void progress(long bytes,long total){
                        a.runOnUiThread(()->{
                            bar.setIndeterminate(total<=0);
                            if(total>0)bar.setProgress((int)(bytes*100/total));
                            status.setText(String.format(Locale.US,"%.1f MiB received",bytes/1048576d));
                        });
                    }
                });
                event(a,false,"Windows installer saved");
                a.runOnUiThread(this::refresh);
            }catch(IOException e){
                String message=e.getClass()==IOException.class && e.getMessage()!=null &&
                    e.getMessage().matches("[a-zA-Z0-9 .]{1,75}")?e.getMessage():"Download failed. Check your connection and free storage.";
                a.runOnUiThread(()->error(message));
            }
        },"Discord download").start();
    }


    static View scrollKeys(Activity a,View contents){ScrollView v=new ScrollView(a);v.addView(contents);return v;}
    static void keys(Activity a, com.winlator.xserver.XServer server){
        LinearLayout p=column(a,16);
        for(String combo:new String[]{"Ctrl + W","Ctrl + Alt + K","Ctrl + Shift + I"}){
            button(p,combo,CARD,INK).setTag(combo);
        }
        LinearLayout mods=new LinearLayout(a);p.addView(mods);
        CheckBox[] checks=new CheckBox[3];
        String[] labels={"Ctrl","Alt","Shift"};
        for(int i=0;i<3;i++){
            checks[i]=new CheckBox(a);checks[i].setText(labels[i]);checks[i].setTextColor(INK);
            mods.addView(checks[i]);
        }
        Spinner key=new Spinner(new android.view.ContextThemeWrapper(a,android.R.style.Theme_Material));
        java.util.ArrayList<XKeycode> codes=new java.util.ArrayList<>();
        for(XKeycode code:XKeycode.values())
            if(code.name().matches("KEY_([A-Z0-9]|F[0-9]{1,2}|TAB|ENTER|ESC|SPACE|UP|DOWN|LEFT|RIGHT|BACKSPACE|DELETE)"))codes.add(code);
        java.util.Collections.sort(codes,(x,y)->x.name().compareTo(y.name()));
        java.util.List<String> names=new java.util.ArrayList<>();
        for(XKeycode code:codes)names.add(code.name().substring(4));
        key.setAdapter(new ArrayAdapter<String>(key.getContext(),android.R.layout.simple_spinner_dropdown_item,names));
        p.addView(key,-1,dp(a,48));
        Button send=button(p,"Send keys",GOLD,BG);
        AlertDialog dialog=new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Keyboard shortcuts").setView(scrollKeys(a,p)).setNegativeButton("Cancel",null).show();
        View.OnClickListener click=v->{
            java.util.List<XKeycode> sequence=new java.util.ArrayList<>();
            boolean preset=v!=send;
            if(preset||checks[0].isChecked())sequence.add(XKeycode.KEY_CTRL_L);
            if(preset?v==p.getChildAt(1):checks[1].isChecked())sequence.add(XKeycode.KEY_ALT_L);
            if(preset?v==p.getChildAt(2):checks[2].isChecked())sequence.add(XKeycode.KEY_SHIFT_L);
            sequence.add(preset?(v==p.getChildAt(0)?XKeycode.KEY_W:v==p.getChildAt(1)?XKeycode.KEY_K:XKeycode.KEY_I):codes.get(key.getSelectedItemPosition()));
            dialog.dismiss();
            a.getWindow().getDecorView().postDelayed(()->{
                if(a.isFinishing()||a.isDestroyed())return;
                for(XKeycode k:sequence)server.injectKeyPress(k);
                for(int i=sequence.size()-1;i>=0;i--)server.injectKeyRelease(sequence.get(i));
            },180);
        };
        send.setOnClickListener(click);p.getChildAt(0).setOnClickListener(click);p.getChildAt(1).setOnClickListener(click);p.getChildAt(2).setOnClickListener(click);
    }
    File setupFile(){return new File(storage(a),"DiscordSetup.exe");}
    static void copyStream(InputStream in,OutputStream out)throws IOException{
        if(in==null||out==null)throw new IOException();
        byte[] b=new byte[65536]; int n;
        while((n=in.read(b))!=-1)out.write(b,0,n);
    }
    void mono(){
        waiting("Preparing Wine Mono 10.1");
        new Thread(()->{
            File dest=new File(box.getRootDir(),".wine/drive_c/DeskportMono.msi");
            try{
                try(InputStream in=a.getAssets().open("DeskportMono.msi");OutputStream out=new FileOutputStream(dest)){
                    copyStream(in,out);
                }
                if(dest.length()!=85491712L)throw new IOException();
                a.runOnUiThread(()->{
                    refresh();
                    Intent i=new Intent(a,XServerDisplayActivity.class);
                    i.putExtra("container_id",box.id).putExtra("deskport_mono",true);
                    a.startActivity(i);
                });
            }catch(IOException e){a.runOnUiThread(()->error("Wine Mono setup could not be copied. Check storage."));}
        }).start();
    }
    void document(int request,android.net.Uri uri){
        if(busy||box==null||(request!=740&&request!=741))return;
        waiting(request==740?"Saving file":"Importing to D:");
        new Thread(()->{
            try{
                if(request==740){
                    if(exporting==null || java.nio.file.Files.isSymbolicLink(exporting.toPath()))throw new IOException();
                    try(InputStream in=new FileInputStream(exporting);OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){
                        copyStream(in,out);
                    }
                }else{
                    String name="download";
                    try(android.database.Cursor c=a.getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
                        if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
                    }
                    name=name.replaceAll("[^A-Za-z0-9_ .()-]","_").replaceFirst("^[. ]+","").trim();
                    if(name.isEmpty())name="download";
                    if(name.length()>140)name=name.substring(name.length()-140);
                    File temp=File.createTempFile(".transfer",null,storage(a));
                    try{
                        try(InputStream in=a.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                            copyStream(in,out);
                        }
                        File dest=new File(storage(a),name);
                        for(int i=1;dest.exists()&&i<1000;i++)dest=new File(storage(a),i+"-"+name);
                        java.nio.file.Files.move(temp.toPath(),dest.toPath());
                    }finally{temp.delete();}
                }
                a.runOnUiThread(()->{refresh();if(request==741)files();else status.setText("Saved a copy.");});
            }catch(Exception e){a.runOnUiThread(()->error("Transfer failed. Check the file and free space."));}
        }).start();
    }
    static synchronized void event(Context c,boolean network,String text){
        android.content.SharedPreferences p=c.getSharedPreferences(PREF,0);
        String key=network?"network":"events";
        String rows=android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())+"  "+text+"\n"+p.getString(key,"");
        int end=rows.indexOf('\n',2000);
        p.edit().putString(key,end<0?rows:rows.substring(0,end)).apply();
    }
    static void tools(Activity a){
        android.content.SharedPreferences p=a.getSharedPreferences(PREF,0);
        LinearLayout panel=column(a,0);panel.setBackgroundColor(0xff202124);
        LinearLayout top=column(a,10); top.setOrientation(LinearLayout.HORIZONTAL);
        top.setBackgroundColor(0xff292a2d);
        panel.addView(top);
        TextView content=label(a,"",13,0xffe8eaed);
        content.setTypeface(Typeface.MONOSPACE);
        content.setPadding(dp(a,13),dp(a,12),dp(a,13),dp(a,20));
        ScrollView scroll=new ScrollView(a);scroll.addView(content);
        panel.addView(scroll,-1,dp(a,225));
        String[] tabs={"Console","Network","Performance"};
        TextView[] items=new TextView[3];
        final int[] selected={0};
        Runnable update=new Runnable(){
            public void run(){
                if(!panel.isAttachedToWindow())return;
                if(selected[0]==2){
                    ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
                    ((ActivityManager)a.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
                    content.setText(String.format(Locale.US,"Android host\n\nAvailable RAM    %.2f / %.2f GiB\nStorage free     %.2f GiB\nLogical CPUs     %d\nMemory pressure  %s\n\nUpdated once per second",
                        m.availMem/1073741824d,m.totalMem/1073741824d,a.getFilesDir().getUsableSpace()/1073741824d,
                        Runtime.getRuntime().availableProcessors(),m.lowMemory?"High":"Normal"));
                }else{
                    String key=selected[0]==0?"events":"network";
                    content.setText((selected[0]==0?"Deskport runtime events":"Installer requests only")+"\n\n"+p.getString(key,"No events recorded."));
                }
                panel.postDelayed(this,1000);
            }
        };
        for(int i=0;i<3;i++){
            final int tab=i;
            items[i]=label(a,tabs[i],13,MUTED);
            items[i].setGravity(Gravity.CENTER);
            top.addView(items[i],new LinearLayout.LayoutParams(0,dp(a,40),i==2?1.4f:1));
            items[i].setOnClickListener(v->{
                selected[0]=tab;
                for(int j=0;j<3;j++){
                    items[j].setTextColor(j==tab?BLUE:MUTED);
                    items[j].setBackgroundColor(j==tab?0xff34445c:Color.TRANSPARENT);
                }
                scroll.scrollTo(0,0);panel.removeCallbacks(update);panel.post(update);
            });
        }
        AlertDialog d=new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert)
            .setView(panel).setPositiveButton("Close",null).setNeutralButton("Clear history",null).create();
        d.setOnDismissListener(v->panel.removeCallbacks(update));
        d.show();
        d.getButton(-3).setOnClickListener(v->{
            p.edit().remove("events").remove("network").apply();
            items[selected[0]].performClick();
        });
        items[0].performClick();
    }
}