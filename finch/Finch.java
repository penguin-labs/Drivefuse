// SPDX-License-Identifier: LGPL-2.1-only
package com.winlator;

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
public final class Finch {
    static final int INK=0xfff2f5fb, MUTED=0xffa9b3c4, BG=0xff10141b, CARD=0xff1c232e,
            GOLD=0xffffd36b, BLUE=0xffa8c7fa;
    static final String PREF="finch";
    final MainActivity a;
    TextView status, title, detail;
    Button primary, secondary;
    ProgressBar bar;
    Container box;
    boolean busy;

    Finch(MainActivity activity) {
        a=activity;
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout page=column(a,24);
        scroll.addView(page);
        page.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label(a,"◒   FINCH     /     ARM64",14,GOLD);
        brand.setLetterSpacing(.10f);
        page.addView(brand);
        page.addView(label(a,"Discord Canary",32,INK));
        page.addView(label(a,"Windows x64  ·  Experimental",15,MUTED));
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
        gap(page,14);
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
        busy=true; title.setText(message);status.setText("Keep Finch open while this finishes.");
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
        secondary.setVisibility(View.GONE);bar.setVisibility(View.GONE);
        RootFS fs=RootFS.find(a);
        boolean ready=fs.isValid() && fs.getVersion()>=RootFSInstaller.LATEST_VERSION;
        detail.setText("The Windows client may not start on every phone. Use Back in the desktop to open runtime tools or exit.");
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
        for(Container c:manager.getContainers())if("Finch".equals(c.getName())){box=c;break;}
        if(box==null){
            title.setText("2   Create desktop");
            status.setText("Set up a private 1280 × 720 desktop with the Box64 stability preset.");
            action(primary,"Create desktop",()->{
                waiting("Creating desktop");
                JSONObject data=new JSONObject();
                try {
                    data.put("name","Finch").put("drives","").put("box64Preset",Box64Preset.STABILITY)
                        .put("screenSize","1280x720").put("startupSelection",0);
                }catch(Exception e){error("Could not set desktop options.");return;}
                manager.createContainerAsync(data,c->{
                    if(c==null)error("Desktop creation failed. Check free space and retry.");
                    else refresh();
                });
            });
            return;
        }
        File exe=CanaryFiles.installed(box.getUserDir());
        File setup=new File(box.getRootDir(),".wine/drive_c/DiscordCanarySetup.exe");
        if(exe!=null){
            title.setText("Canary detected");
            status.setText("Windows build "+exe.getParentFile().getName().substring(4)+"  ·  "+box.getScreenSize());
            action(primary,"Launch Discord Canary",()->launch(exe));
            action(secondary,"Open Wine desktop",()->launch(null));
        }else if(CanaryFiles.windowsProgram(setup)){
            title.setText("4   Run Windows setup");
            status.setText("Finish the installer in Wine. If the desktop closes, reopen Finch to check for the installed client.");
            action(primary,"Run DiscordCanarySetup.exe",()->launch(setup));
            action(secondary,"Open Wine desktop",()->launch(null));
        }else{
            title.setText("3   Get the installer");
            status.setText("Download the Windows x64 Canary installer directly from Discord. This uses your internet connection.");
            action(primary,"Download from Discord",()->download(setup));
            action(secondary,"Open Wine desktop",()->launch(null));
        }
        detail.setText("Use Back in the desktop for tools and Exit. If setup stalls, try opening the Wine desktop and running the installer from C:.");
        detail.setOnClickListener(null);
        if(CanaryFiles.windowsProgram(setup)){
            detail.setText("Use Back in the desktop for tools and Exit. Tap here to download a fresh installer from Discord.");
            detail.setTextColor(BLUE);
            detail.setOnClickListener(v->{
                if(!busy)new AlertDialog.Builder(a).setTitle("Refresh installer?")
                    .setMessage("Download a new copy from Discord. The installed app stays in place.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->download(setup)).show();
            });
        }
    }
    void launch(File exe){
        if(exe!=null && !CanaryFiles.windowsProgram(exe)){error("The selected Windows program is missing or invalid.");return;}
        event(a,false,exe==null?"Opening Wine desktop":"Starting "+exe.getName()+" in Wine");
        Intent i=new Intent(a,XServerDisplayActivity.class);
        i.putExtra("container_id",box.id);
        if(exe!=null)i.putExtra("exec_path",exe.getAbsolutePath());
        a.startActivity(i);
    }
    void download(File dest){
        waiting("Downloading Canary");
        new Thread(()->{
            try {
                CanaryFiles.download(dest,new CanaryFiles.Listener(){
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
        },"Canary download").start();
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
                    content.setText((selected[0]==0?"Finch runtime events":"Installer requests only")+"\n\n"+p.getString(key,"No events recorded."));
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