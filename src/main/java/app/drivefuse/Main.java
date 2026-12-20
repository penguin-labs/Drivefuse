package app.drivefuse;

import android.app.*;
import android.accounts.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
    static final String API="https://www.googleapis.com/drive/v3/";
    static final String SCOPE="oauth2:https://www.googleapis.com/auth/drive.readonly";
    static final String DIR="application/vnd.google-apps.folder";
    SharedPreferences prefs;
    Set<String> roots, stars;
    boolean night, grid;
    int ink,muted,canvas,surface,tint,accent,tab,sort,filter,epoch;
    LinearLayout layout,body;
    EditText search;
    String query="",notice="";
    ArrayList<Item> files=new ArrayList<>();
    ArrayDeque<Item> stack=new ArrayDeque<>();
    ExecutorService worker=Executors.newFixedThreadPool(3);
    long total,used;
    int counted, visible=80;
    Item saving;
    static class Item {
        String owner,id,name,type,link;
        long size,time;
        Item(String a,String b,String c,String d,long s,long t,String l){
            owner=a;id=b;name=c;type=d;size=s;time=t;link=l;
        }
        boolean folder(){return DIR.equals(type)||DocumentsContract.Document.MIME_TYPE_DIR.equals(type);}
        String key(){return owner+"|"+id;}
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void round(View v,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));v.setBackground(d);
    }
    LinearLayout box(LinearLayout p,boolean horizontal,boolean flex){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?0:1);l.setGravity(Gravity.CENTER_VERTICAL);
        if(p!=null)p.addView(l,new LinearLayout.LayoutParams(flex?0:-1,-2,flex?1:0));
        return l;
    }
    TextView label(LinearLayout p,String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",0));
        t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);pad(t,0,4);p.addView(t);
        return t;
    }
    void action(LinearLayout p,String s,Runnable r,boolean active){
        LinearLayout w=box(p,false,true);pad(w,2,3);
        TextView t=label(w,s,14,active?accent:muted,true);
        t.setGravity(17);t.setMinHeight(dp(48));t.setWidth(dp(600));
        if(active)round(t,tint,22);
        t.setOnClickListener(v->r.run());
    }
    void gap(int h){body.addView(new View(this),-1,dp(h));}
    protected void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("state",0);
        roots=new LinkedHashSet<>(prefs.getStringSet("roots",Collections.emptySet()));
        stars=new HashSet<>(prefs.getStringSet("stars",Collections.emptySet()));
        night=prefs.getBoolean("night",(getResources().getConfiguration().uiMode&48)==32);
        grid=prefs.getBoolean("grid",false);
        if(b!=null && b.containsKey("save")){String[] a=b.getStringArray("save");saving=new Item(a[0],a[1],a[2],a[3],0,0,"");}
        setup();reload();
    }
    protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        if(saving!=null)b.putStringArray("save",new String[]{saving.owner,saving.id,saving.name,saving.type});
    }
    void setup(){
        ink=night?0xffe5ebff:0xff172641;muted=night?0xffb8c3d8:0xff50627b;
        canvas=night?0xff10151e:0xfff5f8ff;surface=night?0xff1d2635:0xffffffff;
        tint=night?0xff243f68:0xffdceaff;accent=night?0xffa1caff:0xff114fb8;
        layout=box(null,false,false);layout.setBackgroundColor(canvas);
        layout.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        getWindow().getDecorView().setSystemUiVisibility(night?0:8208);
        getWindow().setStatusBarColor(canvas);getWindow().setNavigationBarColor(canvas);
        LinearLayout head=box(layout,true,false);pad(head,16,8);
        TextView title=label(box(head,false,true),stack.isEmpty()?"Drivefuse":"‹  "+stack.peek().name,23,ink,true);
        title.setOnClickListener(v->{if(!stack.isEmpty())onBackPressed();});
        TextView plus=label(head,"＋ Add",15,accent,true);round(plus,tint,24);pad(plus,16,12);
        plus.setOnClickListener(v->add());
        LinearLayout bar=box(layout,true,false);pad(bar,16,4);
        search=new EditText(this);bar.addView(search,new LinearLayout.LayoutParams(0,dp(50),1));
        search.setSingleLine();search.setTextSize(16);search.setTextColor(ink);search.setHintTextColor(muted);
        search.setHint("Search this view");round(search,surface,28);pad(search,18,0);search.setText(query);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int j,int k){}
            public void onTextChanged(CharSequence s,int i,int j,int k){visible=80;query=s.toString();render();}
            public void afterTextChanged(Editable e){}
        });
        TextView menu=label(bar,"⋮",26,ink,true);pad(menu,16,4);menu.setContentDescription("View options");
        menu.setOnClickListener(v->options());
        ScrollView scroll=new ScrollView(this);layout.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=box(null,false,false);body.setGravity(Gravity.TOP);pad(body,16,8);scroll.addView(body);
        LinearLayout nav=box(layout,true,false);pad(nav,8,6);
        String[] names={"Home","Files","Starred","Drives"};
        for(int i=0;i<4;i++){int n=i;action(nav,names[i],()->go(n),tab==i);}
        setContentView(layout);layout.requestFocus();render();
    }
    void go(int n){tab=n;stack.clear();filter=0;query="";setup();reload();}
    public void onBackPressed(){
        if(!query.isEmpty()){search.setText("");return;}
        if(!stack.isEmpty()){stack.pop();setup();reload();}
        else if(tab!=0)go(0);else finish();
    }
    String bytes(long b){return b<0?"Unknown":android.text.format.Formatter.formatFileSize(this,b);}
    void render(){
        body.removeAllViews();
        if(tab==0&&stack.isEmpty()){
            LinearLayout hero=box(body,false,false);round(hero,night?0xff203f79:0xff1749b6,26);pad(hero,22,20);
            label(hero,"GOOGLE DRIVE   /   "+counted+" measured",12,0xffdce9ff,true);
            label(hero,counted==0?"Storage overview":bytes(Math.max(0,total-used))+" free",26,-1,true);
            if(total>0){
                ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                p.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff82ebd8));
                p.setProgress((int)(100.0*used/total));hero.addView(p,-1,dp(18));
            }
            label(hero,counted==0?"Connect a Google account to see space.":bytes(used)+" of "+bytes(total)+" used across Google services",14,0xffdae9ff,false);
            hero.setOnClickListener(v->go(3));gap(14);
        }
        if(!notice.isEmpty())label(body,notice,14,muted,false);
        if(tab==3&&stack.isEmpty()){
            label(body,"Storage locations",20,ink,true);
            for(String r:roots){
                boolean local=r.startsWith("content:");
                String name=local?DocumentsContract.getTreeDocumentId(Uri.parse(r)):r;
                TextView row=label(body,name+"   ›\n"+(local?"Selected folder":"Google Drive")+"  ·  Hold to disconnect",15,ink,true);
                round(row,surface,18);pad(row,16,18);gap(8);
                row.setOnClickListener(v->{stack.push(new Item(r,local?name:"root",name,DIR,0,0,""));query="";setup();reload();});
                row.setOnLongClickListener(v->{disconnect(r);return true;});
            }
            TextView a=label(body,"＋  Connect storage",16,accent,true);pad(a,12,18);a.setOnClickListener(v->add());return;
        }
        if(roots.isEmpty()){
            gap(18);label(body,"Your files in one place",22,ink,true);
            label(body,"Choose a folder on this phone or connect a Google Drive. Your originals stay where they are.",16,muted,false);
            gap(12);LinearLayout buttons=box(body,true,false);
            action(buttons,"Choose folder",this::folder,true);action(buttons,"Google Drive",this::account,true);return;
        }
        LinearLayout chips=box(body,true,false);
        String[] types={"All","Images","Video","Docs"};
        for(int i=0;i<4;i++){int n=i;action(chips,types[i],()->{filter=n;render();},filter==i);}
        ArrayList<Item> show=new ArrayList<>();
        for(Item f:files){
            if(tab==2&&stack.isEmpty()&&!stars.contains(f.key()))continue;
            if(!f.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
            if(filter==1&&!f.type.startsWith("image/")||filter==2&&!f.type.startsWith("video/")||filter==3&&(f.folder()||!(f.type.startsWith("text/")||f.type.startsWith("application/"))))continue;
            show.add(f);
        }
        boolean recent=tab==0&&stack.isEmpty();
        show.sort((a,b)->recent||sort==1?Long.compare(b.time,a.time):sort==2?Long.compare(b.size,a.size):a.name.compareToIgnoreCase(b.name));
        gap(8);label(body,(recent?"Recently modified":tab==2&&stack.isEmpty()?"Starred":"Files")+"  ·  "+show.size(),18,ink,true);
        label(body,"Hold a file for actions",13,muted,false);gap(6);
        if(show.isEmpty()&&notice.isEmpty())label(body,"No matching files here.",16,muted,false);
        LinearLayout row=null;
        int i=0;
        for(Item f:show){
            if(i>=visible)break;
            if(!grid||i%2==0)row=box(body,true,false);
            LinearLayout wrap=box(row,false,true);pad(wrap,3,4);
            LinearLayout card=box(wrap,!grid,false);round(card,surface,18);pad(card,12,14);
            String tag=f.folder()?"DIR":f.type.startsWith("image/")?"IMG":f.type.startsWith("video/")?"VID":f.type.contains("pdf")?"PDF":"FILE";
            TextView badge=label(card,tag,11,tag.equals("IMG")?0xff11604c:tag.equals("PDF")?0xffaa283b:0xff21438e,true);
            round(badge,tag.equals("IMG")?0xffcef5e7:tag.equals("PDF")?0xffffe1e3:0xffdeebff,12);badge.setGravity(17);badge.setWidth(dp(46));badge.setHeight(dp(42));
            LinearLayout info=box(card,false,!grid);pad(info,grid?0:10,0);
            label(info,(stars.contains(f.key())?"★  ":"")+f.name,15,ink,true);
            label(info,(f.folder()?"Folder":bytes(f.size))+"  ·  "+(f.owner.startsWith("content:")?"Folder access":f.owner),12,muted,false);
            card.setOnClickListener(v->open(f));card.setOnLongClickListener(v->{actions(f);return true;});i++;
        }
        if(grid&&i%2==1)box(row,false,true);
        if(i<show.size())action(box(body,true,false),"Show more",()->{visible+=80;render();},true);
    }
    AlertDialog.Builder dialog(String name){return new AlertDialog.Builder(this,night?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle(name);}
    void toast(String s){runOnUiThread(()->Toast.makeText(this,s,Toast.LENGTH_LONG).show());}
    void options(){
        dialog("View options").setItems(new String[]{grid?"List view":"Grid view","Name A–Z","Newest first","Largest first",night?"Light theme":"Dark theme","Refresh"},(d,n)->{
            if(n==0)grid=!grid;
            if(n>=1&&n<=3){sort=n-1;if(tab==0&&stack.isEmpty())tab=1;}
            if(n==4)night=!night;
            prefs.edit().putBoolean("night",night).putBoolean("grid",grid).apply();
            setup();if(n==5)reload();
        }).show();
    }
    void add(){dialog("Connect storage").setItems(new String[]{"Google Drive · read only","Select a folder"},(d,n)->{if(n==0)account();else folder();}).show();}
    void folder(){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),1);}
    void account(){
        try{startActivityForResult(AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},null,null,null,null),2);}
        catch(Exception e){toast("Google account picker unavailable");}
    }
    void disconnect(String r){
        dialog("Remove this location?").setMessage("Files remain in their original location. Manage Google permissions separately in your Google account.").setPositiveButton("Remove",(d,n)->{
            if(r.startsWith("content:"))try{getContentResolver().releasePersistableUriPermission(Uri.parse(r),1);}catch(Exception ignored){}
            for(String k:stars)if(k.startsWith(r+"|"))prefs.edit().remove(k).apply();
            roots.remove(r);stars.removeIf(k->k.startsWith(r+"|"));persist();go(3);
        }).setNegativeButton("Cancel",null).show();
    }
    void persist(){prefs.edit().putStringSet("roots",new HashSet<>(roots)).putStringSet("stars",new HashSet<>(stars)).apply();}
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null)return;
        try{
            if(code==1){Uri u=data.getData();getContentResolver().takePersistableUriPermission(u,1);roots.add(u.toString());}
            if(code==2){
                String a=data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                if(a==null)return;
                AccountManager.get(this).getAuthToken(new Account(a,"com.google"),SCOPE,null,this,future->{
                    try{
                        if(future.getResult().getString(AccountManager.KEY_AUTHTOKEN)==null)throw new IOException();
                        roots.add(a);persist();go(0);
                    }catch(Exception e){toast("Drive authorization failed. Check OAuth registration and consent.");}
                },null);return;
            }
            if(code==3){
                Item item=saving;Uri out=data.getData();
                if(item==null||out==null)return;
                worker.execute(()->copy(item,out));return;
            }
            persist();go(0);
        }catch(Exception e){toast("Unable to connect this location.");}
    }
    Uri doc(Item f){return DocumentsContract.buildDocumentUriUsingTree(Uri.parse(f.owner),f.id);}
    void open(Item f){
        if(f.folder()){stack.push(f);query="";filter=0;files.clear();setup();reload();return;}
        try{
            Intent i=new Intent(Intent.ACTION_VIEW);
            if(f.owner.startsWith("content:"))i.setDataAndType(doc(f),f.type).addFlags(1);
            else if(f.link.startsWith("https://"))i.setData(Uri.parse(f.link));
            else{actions(f);return;}
            startActivity(i);
        }catch(Exception e){toast("No viewer available. Hold the file to save a copy.");}
    }
    void actions(Item f){
        boolean marked=stars.contains(f.key());
        ArrayList<String> list=new ArrayList<>(Arrays.asList(marked?"Remove star":"Star on this device","Details"));
        if(!f.folder()&&!f.type.startsWith("application/vnd.google-apps."))list.add("Save a copy…");
        dialog(f.name).setItems(list.toArray(new String[0]),(d,i)->{
            if(i==0){
                if(marked)stars.remove(f.key());else stars.add(f.key());
                if(f.owner.startsWith("content:")){
                    SharedPreferences.Editor edit=prefs.edit();
                    if(marked)edit.remove(f.key());
                    else edit.putString(f.key(),new JSONArray(Arrays.asList(f.name,f.type,f.size,f.time)).toString());
                    edit.apply();
                }
                persist();render();
            }
            if(i==1)dialog(f.name).setMessage((f.owner.startsWith("content:")?"Selected folder":f.owner)+"\n"+f.type+"\n"+bytes(f.size)+(f.time>0?"\n"+new Date(f.time):"")).setPositiveButton("Close",null).show();
            if(i==2){
                saving=f;
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(f.type).putExtra(Intent.EXTRA_TITLE,f.name),3);
            }
        }).show();
    }
    void copy(Item f,Uri dest){
        if(f.owner.startsWith("content:")&&dest.getAuthority().equals(doc(f).getAuthority())&&DocumentsContract.getDocumentId(dest).equals(f.id)){toast("Choose a different destination");return;}
        try(InputStream in=f.owner.startsWith("content:")?getContentResolver().openInputStream(doc(f)):request(f.owner,API+"files/"+Uri.encode(f.id)+"?alt=media");
            OutputStream out=getContentResolver().openOutputStream(dest,"w")){
            byte[] b=new byte[65536];int n;
            while((n=in.read(b))!=-1)out.write(b,0,n);
        }catch(Exception e){toast("Copy failed. The destination may be incomplete.");return;}
        toast("Copy saved");
    }
    InputStream request(String a,String url)throws Exception{
        AccountManager am=AccountManager.get(this);
        String token=am.blockingGetAuthToken(new Account(a,"com.google"),SCOPE,false);
        if(token==null)throw new IOException();
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Authorization","Bearer "+token);
        int status=c.getResponseCode();
        if(status==401)am.invalidateAuthToken("com.google",token);
        if(status!=200){c.disconnect();throw new IOException();}
        return c.getInputStream();
    }
    JSONObject json(String a,String url)throws Exception{
        try(InputStream in=request(a,API+url);ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);
            return new JSONObject(b.toString("UTF-8"));
        }
    }
    void local(String r,Item parent,List<Item> result)throws Exception{
        Uri tree=Uri.parse(r);
        Uri u=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent==null?DocumentsContract.getTreeDocumentId(tree):parent.id);
        try(Cursor c=getContentResolver().query(u,new String[]{"document_id","_display_name","mime_type","_size","last_modified"},null,null,null)){
            if(c==null)throw new IOException();
            while(c.moveToNext())result.add(new Item(r,c.getString(0),c.getString(1),c.getString(2),c.isNull(3)?-1:c.getLong(3),c.getLong(4),""));
        }
    }
    void drive(String r,Item parent,List<Item> result)throws Exception{
        String q="trashed = false";
        if(parent!=null)q+=" and '"+parent.id+"' in parents";
        String page="";
        do{
            JSONObject j=json(r,"files?pageSize=500&spaces=drive&orderBy=modifiedTime%20desc&q="+Uri.encode(q)+"&fields="+Uri.encode("nextPageToken,files(id,name,mimeType,modifiedTime,size,webViewLink)")+(page.isEmpty()?"":"&pageToken="+Uri.encode(page)));
            JSONArray data=j.getJSONArray("files");
            for(int i=0;i<data.length();i++){
                JSONObject f=data.getJSONObject(i);
                result.add(new Item(r,f.getString("id"),f.getString("name"),f.getString("mimeType"),f.optLong("size",-1),java.time.Instant.parse(f.getString("modifiedTime")).toEpochMilli(),f.optString("webViewLink")));
            }
            page=j.optString("nextPageToken");
        }while(!page.isEmpty()&&!Thread.currentThread().isInterrupted());
    }
    void reload(){
        visible=80;int version=++epoch;
        boolean favorites=tab==2;Set<String> bookmarks=new HashSet<>(stars);
        Item parent=stack.peek();
        ArrayList<String> locations=new ArrayList<>(parent==null?roots:Collections.singleton(parent.owner));
        files.clear();notice=locations.isEmpty()?"":"Loading files…";render();
        worker.execute(()->{
            ArrayList<Item> result=new ArrayList<>();
            long[] stats=new long[3];ArrayList<String> errors=new ArrayList<>();
            for(String r:locations){
                try{
                    if(r.startsWith("content:")){
                        local(r,parent,result);
                        if(parent==null && favorites){
                            HashSet<String> known=new HashSet<>();
                            for(Item f:result)known.add(f.key());
                            for(String k:bookmarks)if(k.startsWith(r+"|")&&!known.contains(k)){
                                JSONArray meta=new JSONArray(prefs.getString(k,"[]"));
                                if(meta.length()==4)result.add(new Item(r,k.substring(r.length()+1),meta.getString(0),meta.getString(1),meta.getLong(2),meta.getLong(3),""));
                            }
                        }
                    }
                    else{
                        if(parent==null){
                            JSONObject quota=json(r,"about?fields=storageQuota").getJSONObject("storageQuota");
                            if(quota.has("limit")){stats[0]+=quota.getLong("limit");stats[1]+=quota.getLong("usage");stats[2]++;}
                        }
                        drive(r,parent,result);
                    }
                }catch(Exception e){errors.add(r.startsWith("content:")?"Folder unavailable":"Check Drive access or connection for "+r);}
            }
            runOnUiThread(()->{
                if(version!=epoch||isDestroyed())return;
                files=result;notice=TextUtils.join("\n",errors);
                if(parent==null){total=stats[0];used=stats[1];counted=(int)stats[2];}
                render();
            });
        });
    }
    protected void onDestroy(){epoch++;worker.shutdownNow();super.onDestroy();}
}
