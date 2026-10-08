package com.xinye.maoying.tv;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.util.concurrent.*;

@androidx.media3.common.util.UnstableApi
public class MainActivity extends Activity {
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final ExecutorService images = Executors.newFixedThreadPool(3);
    private final ExecutorService searches = Executors.newFixedThreadPool(2);
    private final ExecutorService probes = Executors.newFixedThreadPool(3);
    private final java.util.ArrayList<JSONObject> availableSources=new java.util.ArrayList<>();
    private final java.util.Map<String,String> sourceSpeeds=new java.util.HashMap<>();
    private final java.util.Map<String,JSONObject> sourceDetails=new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.HashSet<String> attemptedPlayback=new java.util.HashSet<>();
    private volatile int sourceSession;
    private boolean automaticStart;
    private boolean sourceSearchDone;
    private LinearLayout sourceLines;
    private LinearLayout playerSourceLines;
    private ScrollView playerSourceScroll,playerEpisodeScroll;
    private LinearLayout detailSourceLines;
    private boolean selectionExplicit;
    private boolean episodeTab;
    private JSONObject requestedFilm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MoonApi api;
    private LinearLayout root, content, nav;
    private TextView status;
    private String page = "home", lastQuery = "", libraryKind = "";
    private JSONArray results = new JSONArray();
    private String detailOriginPage="home", detailOriginCategory="", detailOriginLibrary="";
    private JSONObject detail;
    private ExoPlayer player;
    private PlayerView playerView;
    private int episode;
    private volatile int generation;
    private long resumeMs;
    private volatile boolean destroyed;
    private boolean dark;
    private String categoryKey="";
    private volatile int probeGeneration;
    private Dialog sourceDialog;
    private Button sourceChoiceButton;
    private final android.util.LruCache<String,android.graphics.Bitmap> posterCache=new android.util.LruCache<String,android.graphics.Bitmap>(12*1024*1024){
        @Override protected int sizeOf(String key,android.graphics.Bitmap bitmap){return bitmap.getByteCount();}
    };
    private final Runnable progressTick = new Runnable() { public void run() { if(player != null) { saveProgress(); handler.postDelayed(this, 30000); } } };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try{TlsCompat.initialize(getApplicationContext());}catch(Exception error){android.util.Log.e("MaoyingTLS","Unable to load supplemental CA roots",error);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        api = new MoonApi(getSharedPreferences("maoying-tv", MODE_PRIVATE));
        dark=api.prefs.getBoolean("dark",false);
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::handleBack);
        if(api.loggedIn())home();else settings();
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private int ink(){return Color.parseColor(dark?"#E5E7EB":"#1F2937");}
    private int muted(){return Color.parseColor(dark?"#9CA3AF":"#64748B");}
    private int green(){return Color.parseColor(dark?"#4ADE80":"#16A34A");}
    private TextView text(String value, int size) { TextView v = new TextView(this); v.setText(value); v.setTextSize(size); v.setTextColor(ink()); v.setPadding(dp(6),dp(5),dp(6),dp(5)); return v; }
    private GradientDrawable surface(boolean focused) { GradientDrawable d = new GradientDrawable(); d.setColor(Color.parseColor(focused ? (dark?"#203C30":"#DCFCE7") : (dark?"#1F2937":"#EFFFFFFF"))); d.setCornerRadius(dp(12)); d.setStroke(dp(focused ? 2 : 1), Color.parseColor(focused ? "#22C55E" : (dark?"#334155":"#DDE6E9"))); return d; }
    private void focusStyle(View view,boolean focused,boolean scale){view.setBackground(surface(focused));if(scale)view.animate().scaleX(focused?1.035f:1f).scaleY(focused?1.035f:1f).setDuration(140).start();view.setElevation(dp(focused?5:0));}
    private Button button(String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setTextColor(ink()); b.setTextSize(15); b.setAllCaps(false); b.setPadding(dp(14),dp(6),dp(14),dp(6)); b.setMinHeight(dp(42)); b.setMinimumHeight(0); b.setBackground(surface(false));
        b.setOnFocusChangeListener((v,f) -> focusStyle(v,f,false));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(dp(5),dp(5),dp(5),dp(5)); b.setLayoutParams(lp); return b;
    }
    private void shell(String title, String nextPage) {
        if(!nextPage.equals("loading-play")&&!nextPage.equals("player")&&!nextPage.equals("detail")&&!nextPage.equals("loading-detail")){sourceSession++;automaticStart=false;playerSourceLines=null;}
        generation++; page = nextPage;
        root = column(); root.setPadding(0,0,0,dp(12));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,dark?new int[]{Color.parseColor("#111827"),Color.parseColor("#111C2A")}:new int[]{Color.parseColor("#E6F3FB"),Color.parseColor("#F7F7F3"),Color.parseColor("#D3DDE6")}));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(24),dp(6),dp(24),dp(6));top.setBackgroundColor(Color.parseColor(dark?"#E6111827":"#DDFFFFFF"));root.addView(top,new LinearLayout.LayoutParams(-1,dp(60)));
        LinearLayout identity=new LinearLayout(this);identity.setGravity(Gravity.CENTER_VERTICAL);top.addView(identity,new LinearLayout.LayoutParams(dp(146),-1));
        ImageView logo=new ImageView(this);logo.setImageResource(com.xinye.maoying.tv.R.drawable.maoying_logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);identity.addView(logo,new LinearLayout.LayoutParams(dp(36),dp(36)));
        TextView brand = text("云视听猫影",16); brand.setTypeface(null,Typeface.BOLD);brand.setTextColor(green());identity.addView(brand);
        HorizontalScrollView menus=new HorizontalScrollView(this);menus.setHorizontalScrollBarEnabled(false);top.addView(menus,new LinearLayout.LayoutParams(0,-1,1));nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER_VERTICAL);menus.addView(nav,new HorizontalScrollView.LayoutParams(-2,-1));
        navigation("首页",nextPage.equals("home")||nextPage.equals("library"),this::home);
        String[] labels={"电影","剧集","短剧","纪录片","动漫","综艺","榜单"};String[] keys={"movie","tv","short","doc","anime","show","ranking"};
        for(int i=0;i<labels.length;i++){String key=keys[i];String label=labels[i];navigation(label,nextPage.equals("category")&&categoryKey.equals(key),()->category(key,label));}
        Button searchButton=button("⌕  搜索影片",this::searchPage);searchButton.setTextSize(13);top.addView(searchButton,new LinearLayout.LayoutParams(dp(104),dp(38)));
        Button theme=button(dark?"☀":"☾",()->{dark=!dark;api.prefs.edit().putBoolean("dark",dark).apply();if(page.equals("settings"))settings();else if(page.equals("detail"))showDetail();else if(page.equals("library"))library(libraryKind);else if(page.equals("category"))category(categoryKey,categoryLabel(categoryKey));else if(page.equals("search")||page.equals("results"))searchPage();else home();});top.addView(theme,new LinearLayout.LayoutParams(dp(40),dp(38)));
        Button accountButton=button(api.loggedIn()?"退出":"登录",()->{if(api.loggedIn())confirmLogout();else settings();});accountButton.setTextSize(13);top.addView(accountButton,new LinearLayout.LayoutParams(dp(68),dp(38)));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        content = column(); content.setPadding(dp(38),dp(16),dp(38),dp(12));content.setClipChildren(false); scroll.addView(content);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);content.addView(header);
        TextView heading=text(title,23);heading.setTypeface(null,Typeface.BOLD);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));if(nextPage.equals("home"))header.setVisibility(View.GONE);
        TextView account=text(api.prefs.getString("username","").isEmpty()?"猫影 · TV":api.prefs.getString("username",""),12);account.setTextColor(muted());header.addView(account);
        status = text("",12); status.setTextColor(muted()); content.addView(status);
        setContentView(root);
    }
    private void navigation(String label,boolean selected,Runnable action){Button b=button(label,action);b.setTextSize(13);b.setPadding(dp(8),0,dp(8),0);b.setTextColor(selected?green():ink());b.setBackground(selected?surface(true):new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));b.setOnFocusChangeListener((v,f)->{if(f)focusStyle(v,true,false);else {v.setBackground(selected?surface(true):new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));v.setElevation(0);}});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(label.length()>2?66:53),dp(36));lp.setMargins(dp(2),0,dp(2),0);nav.addView(b,lp);}
    private String categoryLabel(String key){switch(key){case "movie":return "电影";case "tv":return "剧集";case "short":return "短剧";case "doc":return "纪录片";case "anime":return "动漫";case "show":return "综艺";default:return "榜单";}}
    private void category(String key,String label){categoryKey=key;libraryKind="";shell(label,"category");String path;
        if(key.equals("movie"))path="/api/enhanced/douban/categories?kind=movie&category="+MoonApi.query("热门")+"&type="+MoonApi.query("全部")+"&limit=25&start=0";
        else if(key.equals("tv")||key.equals("show"))path="/api/enhanced/douban/categories?kind=tv&category="+key+"&type="+key+"&limit=25&start=0";
        else if(key.equals("ranking"))path="/api/enhanced/douban?type=movie&tag=top250&pageSize=25&pageStart=0";
        else path="/api/enhanced/douban/recommends?kind=tv&category="+MoonApi.query(key.equals("anime")?"动画":label)+"&format="+MoonApi.query(key.equals("anime")?"电视剧":"")+"&limit=25&start=0";
        String endpoint=path;task("正在加载…",()->api.request(endpoint,null),data->{JSONArray list=data.optJSONArray("list");status.setText(list==null||list.length()==0?"暂时没有内容":"选择影片，查找播放线路");if(list!=null)cards(list);});
    }
    private void homeTabs(String selected){
        LinearLayout center=new LinearLayout(this);center.setGravity(Gravity.CENTER);content.addView(center);
        LinearLayout capsule=new LinearLayout(this);capsule.setPadding(dp(4),dp(4),dp(4),dp(4));GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(30));bg.setColor(Color.parseColor(dark?"#374151":"#CCD2D8DE"));capsule.setBackground(bg);center.addView(capsule,new LinearLayout.LayoutParams(-2,dp(44)));
        String[] names={"首页","历史","追更","收藏夹"};String[] values={"home","playrecords","followings","favorites"};
        for(int i=0;i<names.length;i++){String value=values[i];Button b=button(names[i],()->{if(value.equals("home"))home();else library(value);});b.setTextSize(13);b.setPadding(0,0,0,0);GradientDrawable normal=new GradientDrawable();normal.setCornerRadius(dp(25));normal.setColor(value.equals(selected)?Color.parseColor(dark?"#6B7280":"#FFFFFF"):Color.TRANSPARENT);b.setBackground(normal);b.setOnFocusChangeListener((v,f)->{if(f)focusStyle(v,true,false);else v.setBackground(normal);});capsule.addView(b,new LinearLayout.LayoutParams(dp(82),dp(36)));}
    }
    private interface Work { JSONObject run() throws Exception; }
    private interface Done { void run(JSONObject data) throws Exception; }
    private void task(String busy, Work work, Done done) {
        status.setText(busy); final int token = generation;
        io.execute(() -> { try { JSONObject data=work.run(); handler.post(() -> { if(destroyed || token != generation) return; try { status.setText(""); done.run(data); } catch(Exception e) { status.setText("处理失败："+e.getMessage()); } }); }
            catch(Exception e) { handler.post(() -> { if(!destroyed && token == generation) status.setText("操作失败："+e.getMessage()); }); } });
    }
    private void home() {
        libraryKind="";shell("首页", "home");status.setVisibility(View.GONE);homeTabs("home");nav.getChildAt(0).requestFocus();
        if(api.prefs.getString("cookie","").isEmpty()) {
            LinearLayout welcome=new LinearLayout(this);welcome.setGravity(Gravity.CENTER_VERTICAL);welcome.setPadding(dp(12),dp(8),dp(12),dp(8));welcome.setBackground(surface(false));LinearLayout.LayoutParams welcomeLp=new LinearLayout.LayoutParams(-1,-2);welcomeLp.setMargins(0,dp(14),0,0);content.addView(welcome,welcomeLp);
            LinearLayout intro=column();welcome.addView(intro,new LinearLayout.LayoutParams(0,-2,1));TextView welcomeTitle=text("欢迎来到云视听猫影",17);welcomeTitle.setTypeface(null,Typeface.BOLD);intro.addView(welcomeTitle);
            TextView caption=text("收藏喜欢的影片，继续上次的观看。",12);caption.setTextColor(muted());intro.addView(caption);
            Button login=button("连接猫影账号  →",this::settings);welcome.addView(login,new LinearLayout.LayoutParams(dp(200),dp(42)));
        } else section("继续观看","/api/playrecords",true);
        section("热门电影","/api/enhanced/douban/categories?kind=movie&category="+MoonApi.query("热门")+"&type="+MoonApi.query("全部")+"&limit=10&start=0",false);
        section("热门剧集","/api/enhanced/douban/categories?kind=tv&category=tv&type=tv&limit=10&start=0",false);
        section("热门综艺","/api/enhanced/douban/categories?kind=tv&category=show&type=show&limit=10&start=0",false);
    }
    private void section(String name,String path,boolean records){
        LinearLayout section=column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(20),0,0);content.addView(section,lp);
        TextView heading=text(name,19);heading.setTypeface(null,Typeface.BOLD);section.addView(heading);
        TextView loading=text("正在加载…",13);loading.setTextColor(muted());section.addView(loading);int token=generation;
        io.execute(()->{try{JSONObject data=api.request(path,null);JSONArray items=records?recordItems(data):data.optJSONArray("list");handler.post(()->{if(destroyed||token!=generation)return;section.removeView(loading);if(items==null||items.length()==0){TextView empty=text(records?"还没有观看记录，搜索一部影片开始吧。":"暂时没有推荐内容",13);empty.setTextColor(muted());section.addView(empty);}else cardGrid(items,section,true,10);});}catch(Exception e){handler.post(()->{if(!destroyed&&token==generation){loading.setText((records?"观看记录暂时无法读取":"推荐内容暂时无法加载")+"："+e.getMessage());section.addView(button("重新加载",()->{content.removeView(section);section(name,path,records);}));}});}});
    }
    private EditText input(String hint,String value,int type) {
        EditText e=new EditText(this); e.setHint(hint); e.setText(value); e.setTextSize(16); e.setTextColor(ink()); e.setHintTextColor(muted()); e.setSingleLine(true); e.setInputType(type);
        e.setShowSoftInputOnFocus(false);
        e.setBackground(surface(false));e.setOnFocusChangeListener((v,f)->v.setBackground(surface(f)));
        Runnable keyboard=()->{e.requestFocus();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(e,android.view.inputmethod.InputMethodManager.SHOW_FORCED);};
        e.setOnClickListener(v->keyboard.run());
        e.setOnKeyListener((v,key,event)->{
            if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){keyboard.run();return true;}
            if(key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_DPAD_UP){View next=e.focusSearch(key==KeyEvent.KEYCODE_DPAD_DOWN?View.FOCUS_DOWN:View.FOCUS_UP);if(next!=null)next.requestFocus();return true;}
            return false;
        });
        e.setPadding(dp(12),dp(10),dp(12),dp(10)); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(54));lp.setMargins(0,dp(4),0,dp(4));content.addView(e,lp); return e;
    }
    private void confirmLogout() {
        Dialog dialog=new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card=column();card.setPadding(dp(28),dp(26),dp(28),dp(24));
        GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            dark?new int[]{Color.parseColor("#1C2935"),Color.parseColor("#14251E")}:
                new int[]{Color.parseColor("#FFFFFF"),Color.parseColor("#F0FAF4")});
        background.setCornerRadius(dp(24));background.setStroke(dp(1),Color.parseColor(dark?"#365345":"#D5EADD"));card.setBackground(background);
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.maoying_logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        heading.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=text("退出登录？",23);title.setTypeface(null,Typeface.BOLD);title.setPadding(dp(14),0,0,0);heading.addView(title);card.addView(heading);
        TextView message=text("退出后，登录账号即可继续同步收藏和观看进度。",15);message.setTextColor(muted());message.setPadding(0,dp(18),0,dp(24));card.addView(message);
        LinearLayout actions=new LinearLayout(this);
        Button cancel=button("继续观看",dialog::dismiss);
        Button confirm=button("退出登录",()->{
            dialog.dismiss();releasePlayer();api.prefs.edit().remove("cookie").remove("username").apply();settings();
        });
        confirm.setTextColor(Color.WHITE);
        confirm.setOnFocusChangeListener((view,focused)->{
            GradientDrawable fill=new GradientDrawable();fill.setColor(Color.parseColor(focused?"#15803D":"#16A34A"));fill.setCornerRadius(dp(12));
            fill.setStroke(dp(focused?3:1),Color.parseColor(focused?"#86EFAC":"#16A34A"));view.setBackground(fill);view.setElevation(dp(focused?5:0));
        });
        GradientDrawable fill=new GradientDrawable();fill.setColor(Color.parseColor("#16A34A"));fill.setCornerRadius(dp(12));confirm.setBackground(fill);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(52),1);left.setMargins(0,0,dp(8),0);
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,dp(52),1);right.setMargins(dp(8),0,0,0);
        actions.addView(cancel,left);actions.addView(confirm,right);card.addView(actions);
        dialog.setContentView(card);dialog.setCanceledOnTouchOutside(false);dialog.show();
        Window window=dialog.getWindow();if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=0.6f;params.gravity=Gravity.CENTER;
            params.width=Math.min(dp(460),getResources().getDisplayMetrics().widthPixels-dp(48));params.height=WindowManager.LayoutParams.WRAP_CONTENT;window.setAttributes(params);
        }
        cancel.requestFocus();
    }
    private void settings() {
        shell("登录云视听猫影", "settings");
        status.setText("使用猫影账号登录，同步收藏和观看进度。");
        content.addView(text("用户名",13));
        EditText user=input("输入用户名",api.prefs.getString("username",""),InputType.TYPE_CLASS_TEXT);
        content.addView(text("密码",13));
        EditText pass=input("密码","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        content.addView(button("登录",() -> {
            String password=pass.getText().toString(); String username=user.getText().toString().trim();
            if(username.isEmpty()||password.isEmpty()){status.setText("请输入用户名和密码");return;}
            task("正在登录…",() -> {JSONObject response=api.request("/api/login",new JSONObject().put("username",username).put("password",password));api.request("/api/enhanced/search?q=",null);return response;},data -> {api.prefs.edit().putString("username",username).apply();pass.setText("");home();});
        }));
        if(api.loggedIn())content.addView(button("退出登录",this::confirmLogout));
        content.addView(text("设备："+Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT,14));
        user.requestFocus();
    }
    private void searchPage() {
        shell("搜索影片", "search"); libraryKind="";
        status.setText("输入片名，查找所有可用线路。");
        EditText query=input("输入片名",lastQuery,InputType.TYPE_CLASS_TEXT);
        content.addView(button("开始搜索",() -> search(query.getText().toString().trim())));
        query.setOnEditorActionListener((v,a,e)->{ search(query.getText().toString().trim()); return true; });
        if(results.length()>0) cards(results); query.requestFocus();
    }
    private void search(String q) {
        if(!api.loggedIn()){settings();status.setText("请先登录，再搜索和播放影片。");return;}
        if(q.isEmpty()) {status.setText("请输入片名");return;} lastQuery=q;
        shell("搜索："+q,"results"); libraryKind="";
        results=new JSONArray();status.setText("正在查找线路，结果将陆续显示…");
        int token=generation;java.util.HashSet<String> seen=new java.util.HashSet<>();
        searches.execute(()->{try{api.searchStream(q,()->destroyed||generation!=token,event->{JSONArray batch=event.optJSONArray("pageResults");if(batch==null)batch=event.optJSONArray("aggregatedResults");if(batch==null)batch=event.optJSONArray("results");if(batch==null)return;JSONArray added=new JSONArray();for(int i=0;i<batch.length();i++){JSONObject item=batch.optJSONObject(i);if(item!=null&&seen.add(sourceKey(item)))added.put(item);}if(added.length()==0)return;handler.post(()->{if(destroyed||generation!=token)return;for(int i=0;i<added.length();i++)results.put(added.optJSONObject(i));cards(added);status.setText("已找到 "+results.length()+" 个结果 · 其他线路继续加载中");});});handler.post(()->{if(!destroyed&&generation==token)status.setText(results.length()==0?"没有找到结果，请换一个片名":"查找完成 · "+results.length()+" 个结果");});}catch(Exception error){handler.post(()->{if(!destroyed&&generation==token)status.setText("查找失败："+error.getMessage());});}});
    }
    private void cards(JSONArray items) {cardGrid(items,content,false,0);}
    private void cardGrid(JSONArray items,LinearLayout target,boolean horizontal,int limit) {
        int screen=(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);
        int cols=screen>=900?6:screen>=650?5:screen>=500?4:3;int width=(screen-88)/cols;
        LinearLayout host=target;
        if(horizontal){HorizontalScrollView scroller=new HorizontalScrollView(this);scroller.setHorizontalScrollBarEnabled(false);scroller.setClipToPadding(false);host=new LinearLayout(this);host.setPadding(dp(4),dp(8),dp(4),dp(8));host.setClipChildren(false);scroller.addView(host);target.addView(scroller);}
        LinearLayout row=null;
        for(int i=0;i<items.length()&&(limit==0||i<limit);i++) {
            JSONObject item=items.optJSONObject(i); if(item==null)continue;
            if(horizontal)row=host;else if(i%cols==0) {row=new LinearLayout(this);row.setClipChildren(false);target.addView(row);}
            LinearLayout tile=column();tile.setPadding(dp(5),dp(5),dp(5),dp(7));tile.setBackgroundColor(Color.TRANSPARENT);tile.setFocusable(true);tile.setClickable(true);tile.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            FrameLayout imageFrame=new FrameLayout(this);imageFrame.setBackground(surface(false));imageFrame.setClipToOutline(true);tile.addView(imageFrame,new LinearLayout.LayoutParams(-1,dp((width-20)*3/2)));
            TextView placeholder=text("猫影\nMOVIE",19);placeholder.setGravity(Gravity.CENTER);placeholder.setTextColor(muted());imageFrame.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
            ImageView poster=new ImageView(this);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);imageFrame.addView(poster,new FrameLayout.LayoutParams(-1,-1));
            loadPoster(item.optString("poster",item.optString("cover")),poster);
            TextView playOverlay=text("▷",42);playOverlay.setTextColor(Color.WHITE);playOverlay.setGravity(Gravity.CENTER);playOverlay.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x10000000,0x99000000}));playOverlay.setAlpha(0);imageFrame.addView(playOverlay,new FrameLayout.LayoutParams(-1,-1));
            String rating=item.optString("rate");if(!rating.isEmpty()){TextView badge=text(rating,11);badge.setTextColor(Color.WHITE);GradientDrawable pink=new GradientDrawable();pink.setColor(Color.parseColor("#EC4899"));pink.setCornerRadius(dp(14));badge.setBackground(pink);FrameLayout.LayoutParams badgeLp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);badgeLp.setMargins(0,dp(6),dp(6),0);imageFrame.addView(badge,badgeLp);}
            TextView label=text(item.optString("title"),14);label.setGravity(Gravity.CENTER);label.setTypeface(null,Typeface.BOLD);label.setMaxLines(1);label.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(label);
            String source=item.optString("source_name");String year=item.optString("year");TextView meta=text(source.isEmpty()?year:source,11);meta.setTextColor(muted());meta.setMaxLines(1);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(meta);
            long duration=item.optLong("total_time");if(duration>0){ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(green()));progress.setProgress((int)Math.min(100,100*item.optLong("play_time")/duration));tile.addView(progress,new LinearLayout.LayoutParams(-1,dp(4)));}
            meta.setGravity(Gravity.CENTER);tile.setOnClickListener(v->watchFilm(item));tile.setOnFocusChangeListener((v,f)->{focusStyle(v,f,true);if(!f)v.setBackgroundColor(Color.TRANSPARENT);playOverlay.animate().alpha(f?1:0).setDuration(140).start();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width-8),-2);lp.setMargins(dp(4),dp(7),dp(4),dp(7)); row.addView(tile,lp);
            if(i==0&&!horizontal&&(!page.equals("results")||results.length()==items.length()))tile.requestFocus();
        }
    }
    private void loadPoster(String url,ImageView view) {
        int token=generation;
        view.setImageResource(R.drawable.maoying_logo);
        android.graphics.Bitmap cached=posterCache.get(url);if(cached!=null){view.setImageBitmap(cached);return;}
        images.execute(()->{
            if(destroyed||generation!=token)return;
            try{
                String address=api.absolute(url);String host=new java.net.URL(address).getHost();
                boolean douban=host.equals("doubanio.com")||host.endsWith(".doubanio.com");
                String target=douban?api.base()+"/api/douban-image?url="+MoonApi.query(address):address;
                android.graphics.Bitmap bitmap;
                try{bitmap=fetchPoster(target);}catch(Exception first){
                    if(douban||api.sameOrigin(address))throw first;
                    bitmap=fetchPoster(api.base()+"/api/enhanced/image-proxy?url="+MoonApi.query(address));
                }
                posterCache.put(url,bitmap);android.graphics.Bitmap ready=bitmap;
                handler.post(()->{if(!destroyed&&generation==token)view.setImageBitmap(ready);});
            }catch(Exception error){
                android.util.Log.w("MaoyingPoster","poster failed: "+PlaybackTools.failure(error));
                handler.post(()->{if(!destroyed&&generation==token){view.setContentDescription("海报加载失败");if(view.getParent() instanceof FrameLayout){FrameLayout frame=(FrameLayout)view.getParent();TextView hint=text("海报暂不可用",12);hint.setGravity(Gravity.CENTER);hint.setBackgroundColor(dark?0xDD14251E:0xDDF0FAF4);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(32),Gravity.BOTTOM);frame.addView(hint,lp);}}});
            }
        });
    }
    private android.graphics.Bitmap fetchPoster(String address)throws java.io.IOException {
        TvHttpDataSource source=new TvHttpDataSource(api,6000);
        try{
            source.open(new androidx.media3.datasource.DataSpec.Builder().setUri(address).setHttpRequestHeaders(java.util.Collections.singletonMap("Accept","image/jpeg,image/png,image/webp,image/*;q=0.8")).build());
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;
            while((count=source.read(buffer,0,buffer.length))!=-1){if(bytes.size()+count>4*1024*1024)throw new java.io.IOException("海报超过大小限制");bytes.write(buffer,0,count);}
            android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inSampleSize=2;
            byte[] data=bytes.toByteArray();android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(data,0,data.length,options);
            if(bitmap==null)throw new java.io.IOException("海报格式无法解码");return bitmap;
        }finally{source.close();}
    }
    private void library(String kind) {
        libraryKind=kind; shell(kind.equals("favorites")?"我的收藏":kind.equals("followings")?"我的追更":"观看历史","library");homeTabs(kind);
        task("正在读取账号数据…",()->api.request(kind.equals("followings")?"/api/enhanced/followings":"/api/"+kind,null),data->{JSONArray items=recordItems(data);status.setText(items.length()==0?"暂时没有记录":"选择影片继续播放");cards(items);});
    }
    private JSONArray recordItems(JSONObject data)throws JSONException{java.util.ArrayList<JSONObject> list=new java.util.ArrayList<>();java.util.Iterator<String> keys=data.keys();while(keys.hasNext()){String key=keys.next();JSONObject item=data.optJSONObject(key);if(item==null)continue;int split=key.indexOf('+');if(split<0)continue;item.put("source",key.substring(0,split));item.put("id",key.substring(split+1));list.add(item);}java.util.Collections.sort(list,(a,b)->Long.compare(b.optLong("save_time"),a.optLong("save_time")));JSONArray items=new JSONArray();for(JSONObject item:list)items.put(item);return items;}
    private static String sourceKey(JSONObject item){return item.optString("source")+"+"+item.optString("id");}
    private static boolean sameFilm(JSONObject item,JSONObject film){
        if(!titleKey(item.optString("title")).equals(titleKey(film.optString("title"))))return false;
        String year=item.optString("year"),wanted=film.optString("year");return !year.matches("\\d{4}")||!wanted.matches("\\d{4}")||year.equals(wanted);
    }
    private JSONObject freshDetail(JSONObject item)throws Exception{
        try{JSONObject fresh=api.request("/api/enhanced/detail?source="+MoonApi.query(item.optString("source"))+"&id="+MoonApi.query(item.optString("id")),null);return mergeDetail(item,fresh);}
        catch(Exception error){JSONArray episodes=item.optJSONArray("episodes");if(episodes==null||episodes.length()==0)throw error;return new JSONObject(item.toString());}
    }
    static JSONObject mergeDetail(JSONObject item,JSONObject fresh)throws JSONException{
        JSONObject merged=new JSONObject(fresh.toString());
        for(String key:new String[]{"title","poster","source","source_name","year"})if(merged.optString(key).isEmpty()||merged.optString(key).equals("unknown"))merged.put(key,item.optString(key));
        JSONArray episodes=merged.optJSONArray("episodes"),fallback=item.optJSONArray("episodes");
        if((episodes==null||episodes.length()==0)&&fallback!=null&&fallback.length()>0){merged.put("episodes",fallback);merged.put("episodes_titles",item.optJSONArray("episodes_titles"));}
        return merged;
    }
    private void watchFilm(JSONObject item){
        if(!api.loggedIn()){settings();return;}
        detailOriginPage=page;detailOriginCategory=categoryKey;detailOriginLibrary=libraryKind;
        releasePlayer();sourceSession++;probeGeneration++;availableSources.clear();sourceSpeeds.clear();sourceDetails.clear();attemptedPlayback.clear();sourceSearchDone=false;sourceLines=null;
        requestedFilm=item;automaticStart=false;selectionExplicit=false;resumeMs=item.optLong("play_time",0)*1000;episode=Math.max(0,item.optInt("index",1)-1);
        detail=item;showDetail();status.setText("正在查找线路并自动测速，可随时选择线路试播。");
        int session=sourceSession;
        if(!item.optString("source").isEmpty())addSource(item,session);
        searches.execute(()->{
            try{api.searchStream(item.optString("title"),()->destroyed||sourceSession!=session,event->{JSONArray batch=event.optJSONArray("pageResults");if(batch==null)batch=event.optJSONArray("aggregatedResults");if(batch==null)batch=event.optJSONArray("results");if(batch==null)return;JSONArray arrival=batch;handler.post(()->{if(destroyed||sourceSession!=session)return;for(int i=0;i<arrival.length();i++){JSONObject candidate=arrival.optJSONObject(i);if(candidate!=null&&sameFilm(candidate,item))addSource(candidate,session);}});});
                handler.post(()->{if(destroyed||sourceSession!=session)return;sourceSearchDone=true;checkSourcesFinished();});
            }catch(Exception error){handler.post(()->{if(destroyed||sourceSession!=session)return;sourceSearchDone=true;if(availableSources.isEmpty())status.setText("查找播放源失败："+error.getMessage());else checkSourcesFinished();});}
        });
    }
    private void addSource(JSONObject item,int session){
        int probeToken=probeGeneration;
        String key=sourceKey(item);for(JSONObject existing:availableSources)if(sourceKey(existing).equals(key))return;
        availableSources.add(item);sourceSpeeds.put(key,"检测中…");refreshSourceLines();int desired=episode;
        if(automaticStart&&page.equals("loading-play"))status.setText("已找到 "+availableSources.size()+" 条线路，正在自动检测并准备播放…");
        probes.execute(()->{
            if(destroyed||sourceSession!=session||probeGeneration!=probeToken)return;
            JSONObject fresh=null;String result;boolean usable=false;
            try{fresh=freshDetail(item);JSONObject metadata=fresh;handler.post(()->{if(destroyed||sourceSession!=session)return;sourceDetails.put(key,metadata);JSONArray episodes=metadata.optJSONArray("episodes");JSONArray selected=detail==null?null:detail.optJSONArray("episodes");if(!selectionExplicit&&page.equals("detail")&&episodes!=null&&episodes.length()>0&&(detail.optString("source").isEmpty()||selected==null||selected.length()==0||sourceKey(detail).equals(key))){detail=metadata;showDetail();}refreshSourceLines();});JSONArray episodes=fresh.optJSONArray("episodes");if(episodes==null||desired>=episodes.length()||episodes.optString(desired).isEmpty())throw new java.io.IOException("没有当前集");result=PlaybackTools.probe(api,episodes.optString(desired));usable=true;}catch(Exception error){result=PlaybackTools.failure(error);}
            JSONObject ready=fresh;String speed=result;boolean valid=usable;
            handler.post(()->{if(destroyed||sourceSession!=session||probeGeneration!=probeToken)return;sourceSpeeds.put(key,speed);if(ready!=null)sourceDetails.put(key,ready);refreshSourceLines();
                if(valid&&automaticStart&&!attemptedPlayback.contains(key)){automaticStart=false;detail=ready;attemptedPlayback.add(key);play(desired,resumeMs);}else checkSourcesFinished();
            });
        });
    }
    private void checkSourcesFinished(){
        if(!sourceSearchDone)return;
        for(String speed:sourceSpeeds.values())if(speed.equals("检测中…"))return;
        if(page.equals("detail"))status.setText(availableSources.isEmpty()?"未找到同名影片的播放源":"线路检测已完成；测速结果仅供参考，仍可手动选择试播。");
    }
    private void refreshSourceLines(){
        if(sourceLines!=null&&sourceDialog!=null&&sourceDialog.isShowing())renderSourceLines(sourceLines);
        if(sourceChoiceButton!=null&&page.equals("detail"))sourceChoiceButton.setText("⇄  当前线路："+currentSourceName()+" · 切换 / 测速"+(availableSources.isEmpty()?"":" · "+availableSources.size()+" 条"));
    }
    private String currentSourceName(){return detail==null||detail.optString("source").isEmpty()?"待选择":detail.optString("source_name",detail.optString("source"));}
    private void renderSourceLines(LinearLayout lines){
        // Keep existing buttons and focus while new sources arrive or measurements update.
        for(JSONObject item:availableSources){String key=sourceKey(item);Button row=(Button)lines.findViewWithTag(key);
            if(row==null){row=button("",()->switchSource(item,episode,player==null?resumeMs:player.getCurrentPosition(),page.equals("player"),detail));row.setTag(key);row.setTextSize(12);lines.addView(row);}
            String result=sourceSpeeds.get(key);boolean measured=result!=null&&(result.contains("（抽样）")||result.equals("播放正常"));String label=result==null?"等待检测":result.equals("检测中…")?result:measured?result:"测速未成功 · "+result+" · 可试播";
            row.setText((detail!=null&&sourceKey(detail).equals(key)?"✓ ":"")+item.optString("source_name",item.optString("source"))+" · "+label);row.setEnabled(true);
        }
    }
    private void showDetail() {
        shell(detail.optString("title"),"detail");
        JSONArray episodes=detail.optJSONArray("episodes");
        status.setText(detail.optString("source_name")+" · "+detail.optString("year")+" · "+(episodes==null?0:episodes.length())+" 集");
        LinearLayout summary=new LinearLayout(this);summary.setPadding(dp(8),dp(10),dp(8),dp(12));content.addView(summary);
        ImageView cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setBackground(surface(false));cover.setClipToOutline(true);summary.addView(cover,new LinearLayout.LayoutParams(dp(128),dp(192)));loadPoster(detail.optString("poster"),cover);
        LinearLayout information=column();information.setPadding(dp(18),0,0,0);summary.addView(information,new LinearLayout.LayoutParams(0,-2,1));TextView movieTitle=text(detail.optString("title"),25);movieTitle.setTypeface(null,Typeface.BOLD);information.addView(movieTitle);TextView metadata=text(detail.optString("year")+"  ·  "+detail.optString("source_name"),14);metadata.setTextColor(green());information.addView(metadata);
        String desc=detail.optString("desc").replaceAll("<[^>]*>","");if(!desc.isEmpty()){TextView description=text(desc,14);description.setMaxLines(5);description.setEllipsize(android.text.TextUtils.TruncateAt.END);description.setTextColor(muted());information.addView(description);}
        LinearLayout actions=new LinearLayout(this);information.addView(actions);
        Button start=button(resumeMs>0?"▶  继续第 "+(episode+1)+" 集":"▶  立即播放",()->play(episode,resumeMs));start.setTextColor(green());actions.addView(start,new LinearLayout.LayoutParams(dp(176),dp(44)));
        actions.addView(button("☆  收藏",()->task("正在收藏…",()->api.request("/api/favorites",new JSONObject().put("key",detail.optString("source")+"+"+detail.optString("id")).put("favorite",new JSONObject().put("title",detail.optString("title")).put("source_name",detail.optString("source_name")).put("year",detail.optString("year")).put("cover",detail.optString("poster")).put("total_episodes",episodes==null?0:episodes.length()).put("save_time",System.currentTimeMillis()))),data->status.setText("已加入收藏"))),new LinearLayout.LayoutParams(dp(112),dp(44)));
        detailSourceLines=null;
        sourceChoiceButton=button("",()->chooseSources(false));content.addView(sourceChoiceButton);refreshSourceLines();
        if(episodes==null||episodes.length()==0){start.setEnabled(false);status.setText("该线路没有可播放的集数，请选择其他线路。");return;}
        if(episode>=episodes.length())episode=0;
        start.requestFocus();TextView episodeHeading=text("选集播放",19);episodeHeading.setTypeface(null,Typeface.BOLD);content.addView(episodeHeading);
        LinearLayout row=null;for(int i=0;i<episodes.length();i++){if(i%6==0){row=new LinearLayout(this);content.addView(row);}final int index=i;JSONArray names=detail.optJSONArray("episodes_titles");String name=names==null?"第 "+(i+1)+" 集":names.optString(i,"第 "+(i+1)+" 集");Button b=button(name,()->play(index,0));b.setEnabled(!episodes.optString(i).isEmpty());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(50),1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));row.addView(b,lp);}
    }
    private static String titleKey(String value){return value.replaceAll("[\\s\\p{P}]+","").toLowerCase(java.util.Locale.ROOT);}
    private void chooseSources(boolean fromPlayer) {
        if(detail==null)return;
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=column();box.setPadding(dp(16),dp(16),dp(16),dp(16));box.setBackground(surface(false));
        TextView heading=text("切换线路 · "+detail.optString("title"),20);heading.setTypeface(null,Typeface.BOLD);box.addView(heading);
        TextView current=text("当前线路："+currentSourceName(),15);current.setTextColor(green());box.addView(current);
        TextView hint=text(sourceSearchDone?"线路已自动测速，点击即可切换":"其他线路正在陆续加载和自动测速…",13);hint.setTextColor(muted());box.addView(hint);
        ScrollView scroll=new ScrollView(this);sourceLines=column();scroll.addView(sourceLines);box.addView(scroll,new LinearLayout.LayoutParams(-1,dp(280)));
        LinearLayout actions=new LinearLayout(this);actions.addView(button("重新测速",this::recheckSources),new LinearLayout.LayoutParams(0,dp(48),1));actions.addView(button("关闭",dialog::dismiss),new LinearLayout.LayoutParams(0,dp(48),1));box.addView(actions);
        sourceDialog=dialog;dialog.setContentView(box);dialog.setOnDismissListener(d->{sourceLines=null;});dialog.show();
        Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=0.6f;params.width=Math.min(dp(680),getResources().getDisplayMetrics().widthPixels-dp(48));params.height=WindowManager.LayoutParams.WRAP_CONTENT;window.setAttributes(params);}refreshSourceLines();
        if(sourceLines.getChildCount()>0)sourceLines.getChildAt(0).requestFocus();
    }
    private void switchSource(JSONObject item,int desired,long position,boolean fromPlayer,JSONObject old){
        if(sourceDialog!=null)sourceDialog.dismiss();
        releasePlayer();
        shell(item.optString("title"),"loading-detail");
        automaticStart=false;
        selectionExplicit=true;
        task("正在切换到 "+item.optString("source_name")+"…",()->{JSONObject cached=sourceDetails.get(sourceKey(item));return cached==null?freshDetail(item):cached;},data->{
            int target=desired;JSONArray oldNames=old.optJSONArray("episodes_titles"),newNames=data.optJSONArray("episodes_titles");if(oldNames!=null&&newNames!=null){String name=titleKey(oldNames.optString(desired));if(!name.isEmpty())for(int i=0;i<newNames.length();i++){if(titleKey(newNames.optString(i)).equals(name)){target=i;break;}}}
            detail=data;JSONArray episodes=data.optJSONArray("episodes");if(episodes==null||target>=episodes.length()||episodes.optString(target).isEmpty()){episode=0;resumeMs=0;showDetail();status.setText("已切换线路，但没有原来那一集，请重新选集。");return;}
            episode=target;resumeMs=position;attemptedPlayback.add(sourceKey(data));if(fromPlayer)play(target,position);else showDetail();
        });
    }
    private void play(int index,long position) {
        if(!api.loggedIn()){settings();status.setText("请先登录，再播放影片。");return;}
        JSONArray episodes=detail==null?null:detail.optJSONArray("episodes");if(episodes==null||index<0||index>=episodes.length()||episodes.optString(index).isEmpty()){showDetail();status.setText("当前线路没有这集，请切换线路。");return;}
        releasePlayer(); generation++; page="player"; episode=index;resumeMs=position;
        String raw=episodes.optString(index);
        FrameLayout layout=new FrameLayout(this);layout.setBackgroundColor(Color.BLACK);
        playerView=new PlayerView(this);layout.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
        String caption=detail.optString("title")+" · 第 "+(index+1)+" 集 · "+currentSourceName();TextView title=text(caption+" · 准备播放…",16);title.setTextColor(Color.WHITE);title.setBackgroundColor(0x88000000);layout.addView(title,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->title.setVisibility(visibility==View.VISIBLE?View.VISIBLE:View.GONE));
        setContentView(layout);
        refreshSourceLines();
        final int token=generation;
        io.execute(()->{try{PlaybackTools.Media media=PlaybackTools.resolve(api,raw);handler.post(()->{if(destroyed||generation!=token||!page.equals("player"))return;startPlayer(media,position,title,caption);});}catch(Exception error){handler.post(()->{if(destroyed||generation!=token)return;fallbackSource(PlaybackTools.failure(error));});}});
    }
    private void startPlayer(PlaybackTools.Media media,long position,TextView title,String caption){
        String url=media.url;
        androidx.media3.datasource.DataSource.Factory http=()->new TvHttpDataSource(api,15000,media.headers);
        androidx.media3.exoplayer.source.DefaultMediaSourceFactory sources=new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(new androidx.media3.datasource.DefaultDataSource.Factory(this,http));
        player=new ExoPlayer.Builder(this).setMediaSourceFactory(sources).setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000).build();
        playerView.setPlayer(player);playerView.setControllerAnimationEnabled(false);playerView.setControllerShowTimeoutMs(3000);playerView.setControllerAutoShow(true);playerView.setShowRewindButton(true);playerView.setShowFastForwardButton(true);playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        player.addListener(new Player.Listener(){@Override public void onPlayerError(PlaybackException error){String reason=PlaybackTools.failure(error);title.setText(caption+" · 播放失败："+reason+" · 正在尝试其他线路");android.util.Log.e("MaoyingPlayback","source="+detail.optString("source")+" episode="+(episode+1)+" "+reason);fallbackSource(reason);} @Override public void onPlaybackStateChanged(int state){if(state==Player.STATE_READY){title.setText(caption);String key=sourceKey(detail);String previous=sourceSpeeds.get(key);if(previous!=null&&previous.contains("HTTP ")){sourceSpeeds.put(key,"播放正常");refreshSourceLines();}}if(state==Player.STATE_ENDED&&episode+1<detail.optJSONArray("episodes").length())play(episode+1,0);}});
        MediaItem.Builder item=new MediaItem.Builder().setUri(url);String path=android.net.Uri.parse(url).getPath();if(path!=null&&path.toLowerCase(java.util.Locale.ROOT).endsWith(".m3u8"))item.setMimeType(MimeTypes.APPLICATION_M3U8);
        android.util.Log.i("MaoyingPlayback","source="+detail.optString("source")+" episode="+(episode+1)+" host="+android.net.Uri.parse(url).getHost());
        player.setMediaItem(item.build());player.prepare();player.seekTo(position);player.play();playerView.showController();playerView.requestFocus();handler.postDelayed(progressTick,30000);
    }
    private void fallbackSource(String reason){
        sourceSpeeds.put(sourceKey(detail),"试播失败 · "+reason);
        automaticStart=false;selectionExplicit=true;releasePlayer();showDetail();
        status.setText("播放失败："+reason+"。可以选择其他线路试播，测速结果仅供参考。");
    }
    private void recheckSources(){
        probeGeneration++;java.util.ArrayList<JSONObject> retry=new java.util.ArrayList<>(availableSources);availableSources.clear();sourceSpeeds.clear();
        if(detailSourceLines!=null)detailSourceLines.removeAllViews();if(sourceLines!=null)sourceLines.removeAllViews();
        for(JSONObject item:retry)addSource(item,sourceSession);
    }
    private void saveProgress() {
        if(player==null||detail==null||player.getCurrentPosition()<1000)return;
        try {
            JSONObject record=new JSONObject().put("title",detail.optString("title")).put("source_name",detail.optString("source_name")).put("cover",detail.optString("poster")).put("year",detail.optString("year")).put("index",episode+1).put("total_episodes",detail.optJSONArray("episodes").length()).put("play_time",player.getCurrentPosition()/1000).put("total_time",Math.max(0,player.getDuration()/1000)).put("save_time",System.currentTimeMillis()).put("search_title",detail.optString("title"));
            JSONObject body=new JSONObject().put("key",detail.optString("source")+"+"+detail.optString("id")).put("record",record);
            io.execute(()->{try{api.request("/api/playrecords",body);}catch(Exception ignored){}});
        }catch(Exception ignored){}
    }
    private void releasePlayer(){handler.removeCallbacks(progressTick);if(player!=null){saveProgress();resumeMs=player.getCurrentPosition();player.release();player=null;playerView=null;}}
    @Override public boolean dispatchKeyEvent(KeyEvent event){if(player!=null && event.getAction()==KeyEvent.ACTION_DOWN){int key=event.getKeyCode();if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){if(player.isPlaying())player.pause();else player.play();playerView.showController();return true;} if(!playerView.isControllerFullyVisible()){if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){playerView.showController();return true;}if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){player.seekTo(Math.max(0,player.getCurrentPosition()+(key==KeyEvent.KEYCODE_DPAD_RIGHT?10000:-10000)));playerView.showController();return true;}}}return super.dispatchKeyEvent(event);}
    private void returnFromDetail(){
        switch(detailOriginPage){
            case "category":category(detailOriginCategory,categoryLabel(detailOriginCategory));break;
            case "library":library(detailOriginLibrary);break;
            case "results":shell("搜索："+lastQuery,"results");libraryKind="";cards(results);status.setText("查找完成 · "+results.length()+" 个结果");break;
            case "search":searchPage();break;
            default:home();break;
        }
    }
    @android.annotation.SuppressLint("GestureBackNavigation") // API 33+ uses OnBackInvokedDispatcher above; older TVs use this callback.
    @Override public void onBackPressed(){handleBack();}
    private void handleBack(){if(page.equals("player")){if(player!=null&&playerView.isControllerFullyVisible()){playerView.hideController();return;}releasePlayer();showDetail();}else if(page.equals("detail")||page.equals("loading-detail")){returnFromDetail();}else if(!page.equals("home"))home();else new AlertDialog.Builder(this).setMessage("退出云视听猫影？").setNegativeButton("取消",null).setPositiveButton("退出",(d,w)->finish()).show();}
    @Override protected void onStop(){automaticStart=false;sourceSession++;sourceSearchDone=true;if(sourceDialog!=null)sourceDialog.dismiss();releasePlayer();if(page.equals("player")&&detail!=null)showDetail();super.onStop();}
    @Override protected void onDestroy(){destroyed=true;sourceSession++;releasePlayer();handler.removeCallbacksAndMessages(null);io.shutdown();searches.shutdownNow();probes.shutdownNow();images.shutdownNow();super.onDestroy();}
}
