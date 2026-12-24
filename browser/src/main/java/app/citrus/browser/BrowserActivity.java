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
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.webkit.WebMessageCompat;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;

public class BrowserActivity extends Activity {
    private static final int BG=0xff090f1c, SURFACE=0xff131f30, RAISED=0xff233249,
            TEXT=0xfff0f7ff, MUTED=0xffa4b8ce, ACCENT=0xff70edd0;
    private static final String HOME="https://citrus.home/";
    private final ArrayList<Tab> tabs=new ArrayList<>();
    private LinearLayout root, tabRow, devPanel, devBody;
    private FrameLayout webHost;
    private EditText address, devInput;
    private TextView devOutput, progressLabel;
    private boolean devExpanded=false;
    private boolean capturePayload=false;
    private ProgressBar progress;
    private int selected=-1;
    private boolean devOpen=false;
    private String devMode="Console";
    private android.content.SharedPreferences prefs;
    private ValueCallback<Uri[]> fileCallback;
    private static final int FILE_PICK=219;
    private TextView menuAnchor;

    private static class NetEntry {
        String id="",method="GET",url="",resource="WebView",requestHeaders="",requestBody="",
               responseHeaders="",responseBody="",error="";
        long started=System.currentTimeMillis();
        int status=-1,elapsed=-1;
    }
    private static class Tab {
        WebView web;
        String title="New tab", url="";
        boolean desktop=false;
        final ArrayList<String> console=new ArrayList<>();
        final ArrayList<String> network=new ArrayList<>();
        final ArrayList<NetEntry> traffic=new ArrayList<>();
        int nextRequest=0;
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
        TextView mark=control("◉",24,ACCENT,38,38);
        mark.setTypeface(null,android.graphics.Typeface.BOLD);
        mark.setBackground(shape(RAISED,16));
        mark.setOnClickListener(v->loadHome());
        header.addView(mark);
        address=new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(14);
        address.setTextColor(TEXT);
        address.setHintTextColor(MUTED);
        address.setHint("Search or enter a website");
        address.setSelectAllOnFocus(true);
        address.setPadding(dp(12),0,dp(10),0);
        address.setBackground(shape(SURFACE,18));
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
        TextView reload=control("↻",26,TEXT,36,42);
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
        bottomAction(bottom,"⌂","Start",()->loadHome());
        bottomAction(bottom,"▢","Tabs",()->showTabs());
        bottomAction(bottom,"⌘","Inspect",()->toggleDev());
        bottomAction(bottom,"☆","Save",()->toggleBookmark());
        root.addView(bottom,new LinearLayout.LayoutParams(-1,dp(54)));
    }

    private void makeDevPanel(){
        LinearLayout heading=horizontal(); heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(10),dp(5),dp(8),0);
        TextView title=text("◈  CITRUS LAB  /  DEVTOOLS",12,ACCENT); title.setTypeface(null,1);
        heading.addView(title,new LinearLayout.LayoutParams(0,dp(32),1));
        TextView onPage=control("INSPECT ↗",11,TEXT,92,32);
        onPage.setOnClickListener(v->injectEruda()); heading.addView(onPage);
        TextView expand=control("⤢",20,ACCENT,32,32);
        expand.setOnClickListener(v->{devExpanded=!devExpanded;sizeDevPanel();}); heading.addView(expand);
        TextView close=control("×",23,TEXT,35,32);
        close.setOnClickListener(v->toggleDev()); heading.addView(close);
        devPanel.addView(heading);
        HorizontalScrollView sc=new HorizontalScrollView(this);
        sc.setHorizontalScrollBarEnabled(false);
        LinearLayout modes=horizontal();
        for(String m:new String[]{"Console","Elements","Network","Sources","Storage"}){
            TextView chip=text(m,12,TEXT);
            chip.setPadding(dp(13),dp(10),dp(13),dp(10));
            chip.setTypeface(null,android.graphics.Typeface.BOLD);
            if(m.equals("Network"))chip.setText("◉ Network");
            if(m.equals("Console"))chip.setText("⌘ Console");
            chip.setBackground(shape(m.equals("Console")?RAISED:SURFACE,12));
            LinearLayout.LayoutParams chipLp=new LinearLayout.LayoutParams(-2,-2);chipLp.setMargins(dp(3),dp(1),dp(3),dp(2));
            chip.setLayoutParams(chipLp);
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
        devBody=new LinearLayout(this);
        devBody.setOrientation(LinearLayout.VERTICAL);
        devBody.setPadding(dp(5),dp(6),dp(5),dp(8));
        devBody.addView(devOutput);
        scroll.addView(devBody);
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
        TextView run=control("GO ↗",12,BG,62,38);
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
        item.setBackground(shape((symbol.equals("⌘")&&devOpen)?RAISED:SURFACE,12));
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
        setupNetworkHook(w,t);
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
                String url=req.getUrl().toString();
                if(url.startsWith("http://")||url.startsWith("https://")){
                    String method=req.getMethod();
                    String headers=safeHeaderMap(req.getRequestHeaders());
                    runOnUiThread(()->recordRequest(t,method,url,headers));
                }
                return null; // Let Chromium load the actual response.
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest req,WebResourceResponse response){
                if(response==null)return;
                String url=req.getUrl().toString();
                int status=response.getStatusCode();
                String headers=safeHeaderMap(response.getResponseHeaders());
                runOnUiThread(()->markHttpError(t,url,status,headers));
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
            pill.setBackground(shape(i==selected?RAISED:SURFACE,14));
            LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(146),dp(34));
            pp.setMargins(dp(3),0,dp(3),0);
            TextView name=text(t.title,12,i==selected?ACCENT:MUTED);
            name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(13),0,dp(3),0);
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
            sizeDevPanel();
            devPanel.setVisibility(View.VISIBLE);
            refreshDev();
        }else devPanel.setVisibility(View.GONE);
    }
    private void sizeDevPanel(){
        int screen=(int)(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)devPanel.getLayoutParams();
        p.height=dp(Math.max(180,Math.min(devExpanded?700:365,(int)(screen*(devExpanded?0.77:0.48)))));
        devPanel.setLayoutParams(p);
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
        devBody.removeAllViews();
        if(!devMode.equals("Network"))devBody.addView(devOutput);
        switch(devMode){
            case "Console":
                devInput.setHint("JavaScript: document.title");
                devOutput.setText(join(t.console,95)+"\nConsole expressions run in the active page. Chrome DevTools-only helpers may not exist.");break;
            case "Network":
                devInput.setHint("Filter: URL / method / status");
                renderNetwork("");break;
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
            case "Network":renderNetwork(q);break;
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
        String js="(function(){var a=['ORIGIN: '+location.origin,''];['localStorage','sessionStorage'].forEach(function(name){a.push(name.toUpperCase());try{var st=window[name];if(!st){a.push('Unavailable in this page context');return}if(!st.length)a.push('(empty)');for(var i=0;i<Math.min(st.length,100);i++){var k=st.key(i);if(/token|auth|key|secret|session|cookie|pass|credential/i.test(k))a.push(k+' = [redacted]');else a.push(k+' = '+String(st.getItem(k)).slice(0,300))}}catch(e){a.push('Storage unavailable: '+String(e))}a.push('')});return a.join('\\n')})()";
        eval(js,false);
    }

    private String networkScript(){
        try(InputStream in=getAssets().open("network_hook.js")){
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1)b.write(buf,0,n);
            return b.toString("UTF-8");
        }catch(Exception e){return "";}
    }
    private void setupNetworkHook(WebView w,Tab t){
        try{
            if(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
               WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)){
                Set<String> rules=new HashSet<>();
                rules.add("https://*");rules.add("http://*");
                WebViewCompat.addWebMessageListener(w,"CitrusBridge",rules,
                    (view,message,origin,main,reply)->{
                        if(!main || message.getType()!=WebMessageCompat.TYPE_STRING)return;
                        String data=message.getData();
                        if(data==null || data.length()>36000)return;
                        runOnUiThread(()->networkMessage(t,data));
                    });
                WebViewCompat.addDocumentStartJavaScript(w,networkScript(),rules);
            } else {
                append(t.console,"Document-start capture unavailable on installed Android System WebView",false,t);
            }
        }catch(Exception e){
            append(t.console,"Network capture unsupported: "+e.getMessage(),false,t);
        }
    }
    private void recordRequest(Tab t,String method,String url,String headers){
        if(!tabs.contains(t))return;
        NetEntry e=new NetEntry();
        e.id="native-"+(++t.nextRequest);
        e.method=method;e.url=clean(url);e.requestHeaders=headers;e.resource="Resource";
        t.traffic.add(e);
        trimTraffic(t);
        if(devOpen && devMode.equals("Network") && t==active())renderNetwork(devInput.getText().toString());
    }
    private void markHttpError(Tab t,String url,int status,String headers){
        for(int i=t.traffic.size()-1;i>=0;i--){
            NetEntry n=t.traffic.get(i);
            if(n.url.equals(clean(url))&&n.status==-1){n.status=status;n.responseHeaders=headers;break;}
        }
        if(devOpen&&devMode.equals("Network")&&t==active())renderNetwork(devInput.getText().toString());
    }
    private void networkMessage(Tab t,String payload){
        if(!tabs.contains(t))return;
        try{
            JSONObject v=new JSONObject(payload);
            if(!"network".equals(v.optString("kind")))return;
            String id="js-"+v.optString("id","?");
            NetEntry n=null;
            for(int i=t.traffic.size()-1;i>=0;i--){
                if(id.equals(t.traffic.get(i).id)){n=t.traffic.get(i);break;}
            }
            if(n==null){n=new NetEntry();n.id=id;t.traffic.add(n);}
            if(v.has("method"))n.method=clean(v.optString("method")).substring(0,Math.min(16,clean(v.optString("method")).length()));
            if(v.has("url"))n.url=clean(v.optString("url"));
            if(v.has("type"))n.resource=clean(v.optString("type"));
            if(v.has("requestHeaders"))n.requestHeaders=clean(v.optString("requestHeaders"));
            if(v.has("requestBody"))n.requestBody=clean(v.optString("requestBody"));
            if(v.has("responseHeaders"))n.responseHeaders=clean(v.optString("responseHeaders"));
            if(v.has("responseBody"))n.responseBody=clean(v.optString("responseBody"));
            if(v.has("status"))n.status=v.optInt("status",-1);
            if(v.has("elapsed"))n.elapsed=v.optInt("elapsed",-1);
            if(v.has("error"))n.error=clean(v.optString("error"));
            trimTraffic(t);
            if(devOpen&&devMode.equals("Network")&&t==active())renderNetwork(devInput.getText().toString());
        }catch(Exception ignored){}
    }
    private void trimTraffic(Tab t){
        while(t.traffic.size()>250)t.traffic.remove(0);
    }
    private static String clean(String val){
        if(val==null)return "";
        String s=val.substring(0,Math.min(val.length(),12500));
        s=s.replaceAll("(?i)(authorization|proxy-authorization|cookie|set-cookie|password|passwd|access_token|refresh_token|id_token|session|client_secret|api_key|credential)(\\\\?\\\"?\\s*[:=]\\s*\\\\?\\\"?)[^\\s&;,}\\\"\\\\]+","$1$2[redacted]");
        s=s.replaceAll("(?i)((?:token|auth|secret|password|api_key|session)=)[^&\\s]+","$1[redacted]");
        return s;
    }
    private String safeHeaderMap(Map<String,String> headers){
        if(headers==null||headers.isEmpty())return "(unavailable)";
        StringBuilder b=new StringBuilder();
        for(Map.Entry<String,String> h:headers.entrySet()){
            String key=h.getKey();
            if(key==null)continue;
            if(key.matches("(?i).*(authorization|cookie|token|secret|credential|password|api.key).*"))
                b.append(key).append(": [redacted]\\n");
            else b.append(key).append(": ").append(clean(h.getValue())).append("\\n");
        }
        return b.toString();
    }
    private String netLabel(NetEntry r){
        try{
            Uri u=Uri.parse(r.url);
            String path=u.getPath();
            if(path==null||path.isEmpty()||path.equals("/"))path=u.getHost();
            else if(path.length()>52)path="…"+path.substring(path.length()-50);
            return path==null?r.url:path;
        }catch(Exception e){return r.url;}
    }
    private void renderNetwork(String q){
        if(devBody==null||!devMode.equals("Network"))return;
        Tab tab=active();if(tab==null)return;
        devBody.removeAllViews();
        LinearLayout toolbar=horizontal();toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(9),dp(5),dp(9),dp(9));
        TextView count=text("NETWORK  •  "+tab.traffic.size()+" events",12,ACCENT);
        count.setTypeface(null,1);
        toolbar.addView(count,new LinearLayout.LayoutParams(0,dp(34),1));
        TextView clear=control("CLEAR",11,MUTED,62,34);
        clear.setOnClickListener(v->{tab.traffic.clear();renderNetwork(devInput.getText().toString());});
        toolbar.addView(clear);
        devBody.addView(toolbar);
        TextView capture=control(capturePayload?"● RESPONSE CAPTURE ON":"○ CAPTURE TEXT RESPONSES",11,capturePayload?BG:TEXT,capturePayload?220:245,39);
        capture.setBackground(shape(capturePayload?ACCENT:RAISED,12));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(39));
        cp.setMargins(dp(7),0,dp(7),dp(7));
        capture.setOnClickListener(v->{
            capturePayload=!capturePayload;
            Tab activeTab=active();
            if(activeTab!=null)activeTab.web.evaluateJavascript("window.__citrusCapture="+capturePayload+";void 0;",null);
            renderNetwork(devInput.getText().toString());
            toast(capturePayload?"Text response capture enabled for this tab":"Response capture disabled");
        });
        devBody.addView(capture,cp);
        TextView hint=text(capturePayload
            ?"Tap a request for Headers, Payload, Response and Timing. Sensitive fields are redacted."
            :"Tap a request for details. Enable text capture, then reload the page for AJAX response previews. Other WebView resources have headers/URL only.",11,MUTED);
        hint.setPadding(dp(12),dp(1),dp(12),dp(12));
        devBody.addView(hint);
        String query=q==null?"":q.toLowerCase(Locale.ROOT);
        int shown=0;
        for(int i=tab.traffic.size()-1;i>=0&&shown<90;i--){
            NetEntry e=tab.traffic.get(i);
            if(!query.isEmpty() && !(e.url+" "+e.method+" "+e.status+" "+e.resource).toLowerCase(Locale.ROOT).contains(query))continue;
            shown++;
            LinearLayout item=new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(12),dp(11),dp(10),dp(10));
            item.setBackground(shape(RAISED,12));
            LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);
            ip.setMargins(dp(7),0,dp(7),dp(7));
            String status=e.status<0?"—":String.valueOf(e.status);
            TextView line=text(e.method+"    "+status+"    "+netLabel(e),12,TEXT);
            line.setSingleLine(true);line.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line.setTypeface(null,1);
            TextView meta=text(e.resource+"  •  "+(e.elapsed<0?"—":e.elapsed+" ms")+"  •  "+(e.requestBody.isEmpty()?"no body": "payload"),11,MUTED);
            meta.setPadding(0,dp(4),0,0);
            item.addView(line);item.addView(meta);
            item.setOnClickListener(v->showNetworkDetails(e));
            devBody.addView(item,ip);
        }
        if(shown==0){
            TextView empty=text("No matching requests yet.\nOpen or reload a website to capture activity.",13,MUTED);
            empty.setPadding(dp(13),dp(20),dp(13),dp(20));devBody.addView(empty);
        }
    }
    private void showNetworkDetails(NetEntry e){
        String[] modes={"Headers","Payload","Response","Timing"};
        TextView detail=text("",12,TEXT);
        detail.setTypeface(android.graphics.Typeface.MONOSPACE);
        detail.setPadding(dp(16),dp(12),dp(16),dp(12));
        detail.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(detail);
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);
        LinearLayout choices=horizontal();
        for(String mode:modes){
            TextView pick=text(mode,11,ACCENT);
            pick.setGravity(Gravity.CENTER);
            pick.setPadding(dp(7),dp(10),dp(7),dp(10));
            pick.setOnClickListener(v->detail.setText(networkDetailsText(e,mode)));
            choices.addView(pick,new LinearLayout.LayoutParams(0,dp(40),1));
        }
        shell.addView(choices);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,dp(355)));
        detail.setText(networkDetailsText(e,"Headers"));
        new AlertDialog.Builder(this).setTitle(e.method+"  "+netLabel(e))
            .setView(shell).setPositiveButton("Close",null).show();
    }
    private String networkDetailsText(NetEntry e,String mode){
        switch(mode){
            case "Headers":
                return "General\\nURL: "+e.url+"\\nMethod: "+e.method+"\\nStatus: "+(e.status<0?"not exposed by WebView":e.status)
                    +"\\nSource: "+e.resource+"\\n\\nREQUEST HEADERS\\n"+(e.requestHeaders.isEmpty()?"Not available":e.requestHeaders)
                    +"\\n\\nRESPONSE HEADERS\\n"+(e.responseHeaders.isEmpty()?"Not available for this resource":e.responseHeaders);
            case "Payload":
                return e.requestBody.isEmpty()?"Request payload not available. Static resources and many native WebView requests do not expose POST bodies.":"REQUEST PAYLOAD\\n\\n"+e.requestBody;
            case "Response":
                return e.responseBody.isEmpty()?"Response preview not captured. Enable text capture and reload; only eligible fetch/XHR text responses can be inspected.":"RESPONSE PREVIEW\\n\\n"+e.responseBody;
            default:
                return "Start: "+new SimpleDateFormat("HH:mm:ss.SSS",Locale.US).format(new Date(e.started))
                    +"\\nElapsed: "+(e.elapsed<0?"Not exposed by WebView":e.elapsed+" ms")
                    +"\\nStatus: "+(e.status<0?"Unknown":e.status)
                    +"\\n\\nTiming for fetch/XHR comes from page-side measurement; it is not the full browser timing waterfall.";
        }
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
