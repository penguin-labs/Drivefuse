package app.citrus.browser;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;

public class BrowserActivity extends Activity {
    private static final int BG=0xff0b1020, SURFACE=0xff151f31, RAISED=0xff202e43,
            TEXT=0xffecf3ff, MUTED=0xff9aaac2, ACCENT=0xff64e3c4;
    private static final String HOME="https://citrus.home/";
    private final ArrayList<Tab> tabs=new ArrayList<>();
    private LinearLayout root, tabRow, devPanel;
    private FrameLayout webHost;
    private EditText address, devInput;
    private TextView devOutput, progressLabel;
    private ProgressBar progress;
    private int selected=-1;
    private boolean devOpen=false;
    private String devMode="Console";
    private android.content.SharedPreferences prefs;
    private ValueCallback<Uri[]> fileCallback;
    private static final int FILE_PICK=219;
    private TextView menuAnchor;

    private static class Tab {
        WebView web;
        String title="New tab", url="";
        boolean desktop=false;
        final ArrayList<String> console=new ArrayList<>();
        final ArrayList<String> network=new ArrayList<>();
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs=getSharedPreferences("citrus",MODE_PRIVATE);
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        buildUi();
        if (b!=null) {
            addTab(null);
        } else {
            JSONArray old=list("tabs");
            if(old.length()==0) addTab(null);
            else {
                for(int i=0;i<Math.min(8,old.length());i++){
                    String url=old.optString(i,"");
                    addTab(url.startsWith("http") && !url.equals(HOME) ? url : null);
                }
                switchTab(Math.max(0,Math.min(prefs.getInt("selected",0),tabs.size()-1)));
            }
        }
        Intent intent=getIntent();
        if(intent!=null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData()!=null)
            navigate(intent.getData().toString());
    }

    private void buildUi(){
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30){
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets s=insets.getInsets(WindowInsets.Type.systemBars());
                root.setPadding(0,s.top,0,s.bottom);
                return insets;
            });
        } else root.setFitsSystemWindows(true);
        setContentView(root);

        LinearLayout header=horizontal();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10),dp(7),dp(10),dp(5));
        TextView mark=control("C",18,ACCENT,38,38);
        mark.setTypeface(null,android.graphics.Typeface.BOLD);
        mark.setBackground(shape(RAISED,14));
        mark.setOnClickListener(v->loadHome());
        header.addView(mark);
        address=new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(14);
        address.setTextColor(TEXT);
        address.setHintTextColor(MUTED);
        address.setHint("Search or enter URL");
        address.setSelectAllOnFocus(true);
        address.setPadding(dp(12),0,dp(10),0);
        address.setBackground(shape(SURFACE,16));
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_GO || (event!=null && event.getKeyCode()==KeyEvent.KEYCODE_ENTER)){
                navigate(address.getText().toString());
                ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);
                address.clearFocus(); return true;
            } return false;
        });
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,dp(42),1);
        ap.setMargins(dp(8),0,dp(6),0);
        header.addView(address,ap);
        TextView reload=control("⟳",24,TEXT,36,42);
        reload.setContentDescription("Reload page");
        reload.setOnClickListener(v->{Tab t=active();if(t!=null)t.web.reload();});
        header.addView(reload);
        menuAnchor=control("⋮",25,TEXT,32,42);
        menuAnchor.setContentDescription("Browser menu");
        menuAnchor.setOnClickListener(v->showMenu());
        header.addView(menuAnchor);
        root.addView(header);

        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100); progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(BG));
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));
        HorizontalScrollView strip=new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setFillViewport(true);
        tabRow=horizontal();
        tabRow.setPadding(dp(8),dp(3),dp(8),dp(3));
        strip.addView(tabRow);
        root.addView(strip,new LinearLayout.LayoutParams(-1,dp(42)));

        webHost=new FrameLayout(this);
        root.addView(webHost,new LinearLayout.LayoutParams(-1,0,1));

        devPanel=new LinearLayout(this);
        devPanel.setOrientation(LinearLayout.VERTICAL);
        devPanel.setBackgroundColor(SURFACE);
        makeDevPanel();
        root.addView(devPanel,new LinearLayout.LayoutParams(-1,0));
        devPanel.setVisibility(View.GONE);

        LinearLayout bottom=horizontal();
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(8),dp(3),dp(8),dp(7));
        bottom.setBackgroundColor(SURFACE);
        bottomAction(bottom,"‹","Back",()->goBack());
        bottomAction(bottom,"›","Forward",()->{Tab t=active();if(t!=null&&t.web.canGoForward())t.web.goForward();});
        bottomAction(bottom,"⌂","Home",()->loadHome());
        bottomAction(bottom,"▣","Tabs",()->showTabs());
        bottomAction(bottom,"</>","DevTools",()->toggleDev());
        bottomAction(bottom,"☆","Bookmark",()->toggleBookmark());
        root.addView(bottom,new LinearLayout.LayoutParams(-1,dp(54)));
    }

    private void makeDevPanel(){
        LinearLayout heading=horizontal(); heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(10),dp(5),dp(8),0);
        TextView title=text("DEVTOOLS",12,ACCENT); title.setTypeface(null,1);
        heading.addView(title,new LinearLayout.LayoutParams(0,dp(32),1));
        TextView onPage=control("On-page ↗",12,TEXT,98,32);
        onPage.setOnClickListener(v->injectEruda()); heading.addView(onPage);
        TextView close=control("×",23,TEXT,35,32);
        close.setOnClickListener(v->toggleDev()); heading.addView(close);
        devPanel.addView(heading);
        HorizontalScrollView sc=new HorizontalScrollView(this);
        sc.setHorizontalScrollBarEnabled(false);
        LinearLayout modes=horizontal();
        for(String m:new String[]{"Console","Elements","Network","Sources","Storage"}){
            TextView chip=text(m,12,TEXT);
            chip.setPadding(dp(10),dp(9),dp(10),dp(9));
            chip.setOnClickListener(v->{devMode=m; refreshDev();});
            modes.addView(chip);
        }
        sc.addView(modes); devPanel.addView(sc);
        devOutput=text("",11,TEXT);
        devOutput.setTypeface(android.graphics.Typeface.MONOSPACE);
        devOutput.setPadding(dp(12),dp(8),dp(12),dp(8));
        devOutput.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(devOutput);
        devPanel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout entry=horizontal();
        entry.setGravity(Gravity.CENTER_VERTICAL);
        entry.setPadding(dp(8),dp(5),dp(8),dp(7));
        devInput=new EditText(this);
        devInput.setSingleLine(true);
        devInput.setTextSize(12); devInput.setTextColor(TEXT);
        devInput.setHintTextColor(MUTED);
        devInput.setBackground(shape(RAISED,10));
        devInput.setPadding(dp(10),0,dp(10),0);
        devInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        devInput.setOnEditorActionListener((v,a,e)->{runDevInput();return true;});
        entry.addView(devInput,new LinearLayout.LayoutParams(0,dp(38),1));
        TextView run=control("RUN",12,BG,62,38);
        run.setBackground(shape(ACCENT,10));
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(dp(62),dp(38));
        rp.setMargins(dp(7),0,0,0);
        entry.addView(run,rp); run.setOnClickListener(v->runDevInput());
        devPanel.addView(entry);
    }

    private void bottomAction(LinearLayout bar,String symbol,String caption,Runnable action){
        LinearLayout item=new LinearLayout(this); item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        TextView main=text(symbol,19,TEXT); main.setGravity(Gravity.CENTER);
        main.setTypeface(null,1);
        item.addView(main,new LinearLayout.LayoutParams(-1,dp(25)));
        TextView label=text(caption,10,MUTED); label.setGravity(Gravity.CENTER);
        item.addView(label);
        item.setOnClickListener(v->action.run());
        bar.addView(item,new LinearLayout.LayoutParams(0,-1,1));
    }
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    private TextView text(String s,int sz,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(sz);v.setTextColor(color);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView control(String s,int sz,int color,int w,int h){
        TextView v=text(s,sz,color);
        v.setGravity(Gravity.CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(w),dp(h)));
        return v;
    }
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private int dp(float f){return (int)(f*getResources().getDisplayMetrics().density+0.5f);}
    private Tab active(){return selected>=0&&selected<tabs.size()?tabs.get(selected):null;}

    private void addTab(String url){
        if(tabs.size()>=12){Toast.makeText(this,"12 tab limit",Toast.LENGTH_SHORT).show();return;}
        Tab t=new Tab();
        t.web=createWebView(t);
        tabs.add(t);
        switchTab(tabs.size()-1);
        if(url==null||url.trim().isEmpty()||url.equals(HOME)) showHome(t);
        else t.web.loadUrl(url);
    }
    private WebView createWebView(Tab t){
        WebView w=new WebView(this);
        w.setBackgroundColor(0xfffbfbfd);
        WebSettings s=w.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setSupportZoom(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if(Build.VERSION.SDK_INT>=26)s.setSafeBrowsingEnabled(true);
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                String sch=req.getUrl().getScheme();
                if("http".equals(sch)||"https".equals(sch)||"about".equals(sch))return false;
                if(req.isForMainFrame()&&("mailto".equals(sch)||"tel".equals(sch))){
                    try{startActivity(new Intent(Intent.ACTION_VIEW,req.getUrl()));}catch(Exception ex){toast("No app to open link");}
                }
                return true;
            }
            @Override public void onPageStarted(WebView view,String url,Bitmap icon){
                t.url=url;
                if(t==active()) updateChrome();
            }
            @Override public void onPageFinished(WebView view,String url){
                t.url=url;
                if(url!=null&&(url.startsWith("https://")||url.startsWith("http://"))&&!url.equals(HOME))
                    recordHistory(t.title,url);
                if(t==active())updateChrome();
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){
                if(t.network.size()<400){
                    String url=req.getUrl().toString();
                    if(!url.startsWith("data:")){
                        runOnUiThread(()->append(t.network,req.getMethod()+"  "+url,true,t));
                    }
                }
                return null; // WebView handles the actual request.
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler h,android.net.http.SslError e){
                h.cancel(); toast("Blocked invalid HTTPS certificate");
            }
        });
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onReceivedTitle(WebView view,String title){
                if(title!=null&&!title.isEmpty()&&!title.equals(HOME))t.title=title;
                if(t==active())updateChrome();
            }
            @Override public void onProgressChanged(WebView view,int value){
                if(t==active()){
                    progress.setProgress(value);
                    progress.setVisibility(value>=100?View.INVISIBLE:View.VISIBLE);
                }
            }
            @Override public boolean onConsoleMessage(ConsoleMessage m){
                append(t.console,m.messageLevel()+": "+m.message()+" ("+m.sourceId()+":"+m.lineNumber()+")",false,t);
                return true;
            }
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null);
                fileCallback=cb;
                try{
                    Intent i=params.createIntent();
                    startActivityForResult(i,FILE_PICK);
                    return true;
                }catch(Exception e){fileCallback=null;toast("File picker not available");return false;}
            }
            @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean userGesture,Message msg){
                if(!userGesture||tabs.size()>=12)return false;
                Tab popup=new Tab();
                popup.web=createWebView(popup);
                tabs.add(popup);
                switchTab(tabs.size()-1);
                WebView.WebViewTransport transport=(WebView.WebViewTransport)msg.obj;
                transport.setWebView(popup.web);
                msg.sendToTarget();
                return true;
            }
            @Override public void onPermissionRequest(PermissionRequest request){
                runOnUiThread(request::deny); // No silent camera/mic access.
            }
        });
        w.setDownloadListener((url,agent,disposition,mime,length)->download(url,agent,disposition,mime));
        return w;
    }

    private void switchTab(int index){
        if(index<0||index>=tabs.size())return;
        selected=index; webHost.removeAllViews();
        Tab t=active();
        if(t.web.getParent()!=null)((android.view.ViewGroup)t.web.getParent()).removeView(t.web);
        webHost.addView(t.web,new FrameLayout.LayoutParams(-1,-1));
        refreshTabStrip();updateChrome();if(devOpen)refreshDev();
    }
    private void refreshTabStrip(){
        if(tabRow==null)return;
        tabRow.removeAllViews();
        for(int i=0;i<tabs.size();i++){
            final int index=i;
            Tab t=tabs.get(i);
            LinearLayout pill=horizontal();pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setBackground(shape(i==selected?RAISED:SURFACE,13));
            LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(146),dp(34));
            pp.setMargins(dp(3),0,dp(3),0);
            TextView name=text(t.title,12,i==selected?ACCENT:MUTED);
            name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(12),0,dp(2),0);
            pill.addView(name,new LinearLayout.LayoutParams(0,-1,1));
            TextView x=control("×",17,MUTED,28,34);
            x.setOnClickListener(v->closeTab(index));pill.addView(x);
            pill.setOnClickListener(v->switchTab(index));
            tabRow.addView(pill,pp);
        }
        TextView plus=control("+",22,ACCENT,36,34);
        plus.setOnClickListener(v->addTab(null));
        tabRow.addView(plus);
    }
    private void updateChrome(){
        Tab t=active();if(t==null)return;
        if(address!=null&&!address.hasFocus()){
            String u=t.web.getUrl();
            address.setText(u==null||u.equals(HOME)?"":u);
        }
        progress.setProgress(t.web.getProgress());
        progress.setVisibility(t.web.getProgress()>=100?View.INVISIBLE:View.VISIBLE);
        refreshTabStrip();
    }
    private void closeTab(int n){
        if(n<0||n>=tabs.size())return;
        Tab old=tabs.remove(n);
        webHost.removeView(old.web);old.web.stopLoading();old.web.destroy();
        if(tabs.isEmpty()){selected=-1;addTab(null);return;}
        if(n<selected)selected--;else if(n==selected)selected=Math.min(n,tabs.size()-1);
        switchTab(selected);
    }
    private String homeHtml(){
        try(InputStream i=getAssets().open("home.html")){
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;
            while((n=i.read(buf))!=-1)b.write(buf,0,n);
            return b.toString("UTF-8");
        }catch(Exception e){return "<h1>Citrus Browser</h1>";}
    }
    private void showHome(Tab t){t.title="Start";t.url=HOME;t.web.loadDataWithBaseURL(HOME,homeHtml(),"text/html","UTF-8",null);}
    private void loadHome(){Tab t=active();if(t!=null)showHome(t);}
    private void navigate(String s){
        Tab t=active();if(t==null)return;
        s=s.trim();if(s.isEmpty()){showHome(t);return;}
        if(s.equals("about:blank")){t.web.loadUrl(s);return;}
        String url=s;
        if(s.matches("(?i)^(https?://).*")){}
        else if(s.matches("(?i)^(localhost|([a-z0-9_-]+\\.)+[a-z0-9_-]{2,})(:\\d+)?(/\\S*)?$"))
            url="https://"+s;
        else url="https://www.google.com/search?q="+Uri.encode(s);
        t.web.loadUrl(url);
    }
    private void goBack(){
        Tab t=active();if(t!=null&&t.web.canGoBack())t.web.goBack();
        else if(devOpen)toggleDev();
    }
    @Override public void onBackPressed(){
        if(devOpen)toggleDev();else{
            Tab t=active();
            if(t!=null&&t.web.canGoBack())t.web.goBack();
            else if(tabs.size()>1)closeTab(selected);
            else super.onBackPressed();
        }
    }

    private void showMenu(){
        PopupMenu m=new PopupMenu(this,menuAnchor);
        String[] opts={"New tab","Bookmarks","History","Downloads","Find in page","Share page","Copy URL","Desktop site: toggle","Developer tools","Clear cookies and website data"};
        for(int i=0;i<opts.length;i++)m.getMenu().add(0,i,i,opts[i]);
        m.setOnMenuItemClickListener(item->{
            Tab t=active();
            switch(item.getItemId()){
                case 0:addTab(null);break;
                case 1:showSaved("bookmarks");break;
                case 2:showSaved("history");break;
                case 3:try{startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));}catch(Exception e){toast("Downloads app unavailable");}break;
                case 4:findInPage();break;
                case 5:if(t!=null){Intent sh=new Intent(Intent.ACTION_SEND);sh.setType("text/plain");sh.putExtra(Intent.EXTRA_TEXT,t.web.getUrl());startActivity(Intent.createChooser(sh,"Share page"));}break;
                case 6:if(t!=null){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("URL",t.web.getUrl()));toast("URL copied");}break;
                case 7:toggleDesktop();break;
                case 8:toggleDev();break;
                case 9:clearBrowsing();break;
            }
            return true;
        });
        m.show();
    }
    private void toggleDesktop(){
        Tab t=active();if(t==null)return;
        t.desktop=!t.desktop;
        if(t.desktop)t.web.getSettings().setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
        else t.web.getSettings().setUserAgentString(null);
        t.web.reload();
        toast(t.desktop?"Desktop site on":"Mobile site on");
    }
    private void showTabs(){
        String[] titles=new String[tabs.size()+1];
        for(int i=0;i<tabs.size();i++)titles[i]=(i==selected?"● ":"")+" "+tabs.get(i).title;
        titles[tabs.size()]="+ New tab";
        new AlertDialog.Builder(this).setTitle("Open tabs").setItems(titles,(d,n)->{
            if(n==tabs.size())addTab(null);else switchTab(n);
        }).setNegativeButton("Close current tab",(d,n)->closeTab(selected)).show();
    }
    private JSONArray list(String name){
        try{return new JSONArray(prefs.getString(name,"[]"));}catch(Exception e){return new JSONArray();}
    }
    private void store(String name,JSONArray values){prefs.edit().putString(name,values.toString()).apply();}
    private void toggleBookmark(){
        Tab t=active();if(t==null||t.url==null||t.url.equals(HOME))return;
        JSONArray arr=list("bookmarks");
        for(int i=0;i<arr.length();i++)if(t.url.equals(arr.optJSONObject(i)==null?"":arr.optJSONObject(i).optString("url"))){
            JSONArray next=new JSONArray();for(int j=0;j<arr.length();j++)if(i!=j)next.put(arr.opt(j));
            store("bookmarks",next);toast("Bookmark removed");return;
        }
        JSONObject entry=new JSONObject();
        try{entry.put("title",t.title);entry.put("url",t.url);}catch(Exception ignored){}
        arr.put(entry);store("bookmarks",arr);toast("Bookmarked");
    }
    private void recordHistory(String title,String url){
        JSONArray arr=list("history");
        JSONArray next=new JSONArray();
        JSONObject current=new JSONObject();
        try{current.put("title",title);current.put("url",url);}catch(Exception ignored){}
        next.put(current);
        for(int i=0;i<arr.length()&&next.length()<120;i++){
            JSONObject prev=arr.optJSONObject(i);
            if(prev!=null&&!url.equals(prev.optString("url")))next.put(prev);
        }
        store("history",next);
    }
    private void showSaved(String key){
        JSONArray arr=list(key);if(arr.length()==0){toast("No "+key+" yet");return;}
        String[] lines=new String[arr.length()];
        for(int i=0;i<arr.length();i++){
            JSONObject it=arr.optJSONObject(i);
            lines[i]=it==null?"":it.optString("title","Page")+"\n"+it.optString("url");
        }
        new AlertDialog.Builder(this).setTitle(key.equals("history")?"History":"Bookmarks").setItems(lines,(d,n)->{
            JSONObject it=arr.optJSONObject(n);if(it!=null)navigate(it.optString("url"));
        }).setNegativeButton(key.equals("history")?"Clear history":"Close",(d,n)->{
            if(key.equals("history")){store("history",new JSONArray());toast("History cleared");}
        }).show();
    }
    private void findInPage(){
        final EditText field=new EditText(this);
        field.setSingleLine(true);field.setHint("Text to find");field.setPadding(dp(20),dp(8),dp(20),dp(8));
        new AlertDialog.Builder(this).setTitle("Find in page").setView(field)
            .setPositiveButton("Find",(d,n)->{Tab t=active();if(t!=null)t.web.findAllAsync(field.getText().toString());})
            .setNegativeButton("Clear",(d,n)->{Tab t=active();if(t!=null)t.web.clearMatches();}).show();
    }
    private void clearBrowsing(){
        new AlertDialog.Builder(this).setTitle("Clear website data?")
            .setMessage("Clear cookies, cache, HTML5 storage and browsing history. Open tabs will remain.")
            .setPositiveButton("Clear",(d,n)->{
                android.webkit.CookieManager.getInstance().removeAllCookies(null);android.webkit.CookieManager.getInstance().flush();
                WebStorage.getInstance().deleteAllData();
                for(Tab t:tabs)t.web.clearCache(true);
                store("history",new JSONArray());toast("Website data cleared");
            }).setNegativeButton("Cancel",null).show();
    }
    private void download(String url,String agent,String disposition,String mime){
        try{
            String name=URLUtil.guessFileName(url,disposition,mime);
            name=name.replaceAll("[^a-zA-Z0-9_.() -]","_");
            DownloadManager.Request r=new DownloadManager.Request(Uri.parse(url));
            r.setTitle(name);r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if(mime!=null&&!mime.isEmpty())r.setMimeType(mime);
            if(agent!=null)r.addRequestHeader("User-Agent",agent);
            String cookie=android.webkit.CookieManager.getInstance().getCookie(url);
            if(cookie!=null)r.addRequestHeader("Cookie",cookie);
            if(Build.VERSION.SDK_INT>=29)r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);
            else r.setDestinationInExternalFilesDir(this,Environment.DIRECTORY_DOWNLOADS,name);
            ((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            toast("Downloading: "+name);
        }catch(Exception e){toast("Download failed to start: "+e.getMessage());}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==FILE_PICK&&fileCallback!=null){
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));
            fileCallback=null;
        }
    }

    private void toggleDev(){
        devOpen=!devOpen;
        if(devOpen){
            int screen=(int)(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density);
            LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)devPanel.getLayoutParams();
            p.height=dp(Math.max(165,Math.min(365,(int)(screen*0.48))));
            devPanel.setLayoutParams(p);devPanel.setVisibility(View.VISIBLE);
            refreshDev();
        }else devPanel.setVisibility(View.GONE);
    }
    private void append(ArrayList<String> log,String line,boolean network,Tab t){
        log.add(new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date())+"  "+line);
        while(log.size()>350)log.remove(0);
        if(devOpen&&t==active()&&((network&&devMode.equals("Network"))||(!network&&devMode.equals("Console"))))
            devOutput.setText(join(log,95));
    }
    private String join(ArrayList<String> values,int limit){
        StringBuilder b=new StringBuilder();
        for(int i=Math.max(0,values.size()-limit);i<values.size();i++)b.append(values.get(i)).append("\n\n");
        return b.length()==0?"No entries yet. Reload the page to capture activity.":b.toString();
    }
    private void refreshDev(){
        Tab t=active();if(t==null)return;
        switch(devMode){
            case "Console":
                devInput.setHint("JavaScript: document.title");
                devOutput.setText(join(t.console,95));break;
            case "Network":
                devInput.setHint("Filter URL / method");
                devOutput.setText(join(t.network,95));break;
            case "Elements":
                devInput.setHint("CSS selector: body, #app, .card");
                inspectElement("html");break;
            case "Sources":
                devInput.setHint("Tap RUN to refresh HTML & scripts");
                readSources();break;
            case "Storage":
                devInput.setHint("Tap RUN to refresh storage");
                readStorage();break;
        }
    }
    private void runDevInput(){
        Tab t=active();if(t==null)return;
        String q=devInput.getText().toString().trim();
        switch(devMode){
            case "Console":
                if(q.isEmpty())return;
                append(t.console,"> "+q,false,t);
                eval("(function(){try{var v=(0,eval)("+JSONObject.quote(q)+");return typeof v==='undefined'?'undefined':typeof v==='object'?JSON.stringify(v,null,2):String(v)}catch(e){return 'Error: '+String(e)}})()",true);
                break;
            case "Network":
                StringBuilder sb=new StringBuilder();
                for(String line:t.network)if(line.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))sb.append(line).append("\n\n");
                devOutput.setText(sb.length()==0?"No matching requests":sb.toString());
                break;
            case "Elements":inspectElement(q.isEmpty()?"html":q);break;
            case "Sources":readSources();break;
            case "Storage":readStorage();break;
        }
    }
    private void eval(String script,boolean addToConsole){
        Tab t=active();if(t==null)return;
        t.web.evaluateJavascript(script,value->{
            String decoded=decode(value);
            if(addToConsole)append(t.console,"← "+decoded,false,t);
            else devOutput.setText(decoded);
        });
    }
    private String decode(String value){
        if(value==null)return "null";
        try{
            Object o=new JSONTokener(value).nextValue();
            if(o==JSONObject.NULL)return "null";
            return String.valueOf(o);
        }catch(Exception e){return value;}
    }
    private void inspectElement(String selector){
        String js="(function(){try{var e=document.querySelector("+JSONObject.quote(selector)+");if(!e)return 'No element matched';var c=getComputedStyle(e);return e.outerHTML.slice(0,18000)+'\\n\\n--- COMPUTED STYLE ---\\n'+['display','position','color','backgroundColor','fontSize','width','height','margin','padding','zIndex'].map(k=>k+': '+c[k]).join('\\n')}catch(x){return String(x)}})()";
        eval(js,false);
    }
    private void readSources(){
        String js="(function(){return 'URL: '+location.href+'\\n\\nSCRIPTS\\n'+Array.from(document.scripts).map(s=>s.src||'[inline script]').join('\\n')+'\\n\\nSTYLESHEETS\\n'+Array.from(document.styleSheets).map(s=>s.href||'[inline stylesheet]').join('\\n')+'\\n\\nPAGE HTML\\n'+document.documentElement.outerHTML.slice(0,45000)})()";
        eval(js,false);
    }
    private void readStorage(){
        String js="(function(){try{var a=['ORIGIN: '+location.origin,'','DOCUMENT COOKIES: '+document.cookie,'','LOCAL STORAGE'];for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);a.push(k+' = '+localStorage.getItem(k))}a.push('','SESSION STORAGE');for(var j=0;j<sessionStorage.length;j++){var n=sessionStorage.key(j);a.push(n+' = '+sessionStorage.getItem(n))}return a.join('\\n')}catch(e){return String(e)}})()";
        eval(js,false);
    }
    private void injectEruda(){
        Tab t=active();if(t==null)return;
        String js="(function(){if(window.eruda){eruda.show();return}var s=document.createElement('script');s.src='https://cdn.jsdelivr.net/npm/eruda/eruda.min.js';s.onload=function(){eruda.init();eruda.show()};s.onerror=function(){console.error('Eruda could not load; use native DevTools below')};(document.head||document.documentElement).appendChild(s)})()";
        t.web.evaluateJavascript(js,null);
        toast("Loading on-page inspector (internet required)");
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onPause(){
        super.onPause();
        JSONArray arr=new JSONArray();
        for(Tab t:tabs){
            String u=t.web.getUrl();
            arr.put(u==null||u.equals(HOME)?"":u);
        }
        store("tabs",arr);prefs.edit().putInt("selected",selected).apply();
    }
    @Override protected void onDestroy(){
        for(Tab t:tabs){
            if(t.web.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup)t.web.getParent()).removeView(t.web);
            t.web.destroy();
        }
        super.onDestroy();
    }
}
