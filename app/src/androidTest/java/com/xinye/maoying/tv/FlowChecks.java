package com.xinye.maoying.tv;

import android.app.Instrumentation;
import android.content.Intent;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import org.json.*;
import java.lang.reflect.*;

/** Exercises the real Activity with isolated API responses and a local real MP4. */
@androidx.media3.common.util.UnstableApi
final class FlowChecks {
    static Object field(MainActivity activity,String name)throws Exception {Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(activity);}
    static void call(MainActivity activity,String name,Class<?>[] types,Object... args)throws Exception {Method m=MainActivity.class.getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(activity,args);}
    static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    static final class FixtureApi extends MoonApi {
        final String base;volatile int searches;
        FixtureApi(android.content.Context context,String base){super(context.getSharedPreferences("flow-checks-only",0));this.base=base;prefs.edit().putString("cookie","auth=fixture-only").commit();}
        JSONObject item(String source)throws Exception {return new JSONObject().put("id","1").put("source",source).put("source_name",source).put("title","Fixture Movie").put("year","2026").put("episodes",new JSONArray().put(base+"/video.mp4").put(base+"/video.mp4"));}
        @Override JSONObject request(String path,JSONObject body)throws Exception {
            if(path.startsWith("/api/enhanced/detail")){if(path.contains("source=empty"))return new JSONObject().put("source","empty").put("id","1").put("episodes",new JSONArray());String source=path.contains("source=alternate")?"alternate":"fast";return item(source);}
            return new JSONObject();
        }
        @Override void searchStream(String query,Cancelled cancelled,SearchUpdate update)throws Exception {
            searches++;update.accept(new JSONObject().put("pageResults",new JSONArray().put(new JSONObject().put("source","empty").put("id","1").put("title","Fixture Movie").put("episodes",new JSONArray()))));
            Thread.sleep(80);if(cancelled.get())return;update.accept(new JSONObject().put("pageResults",new JSONArray().put(item("fast"))));
            Thread.sleep(120);if(cancelled.get())return;update.accept(new JSONObject().put("pageResults",new JSONArray().put(item("alternate"))));
        }
    }
    static void run(Instrumentation test,String base)throws Exception {
        MainActivity activity=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        FixtureApi api=new FixtureApi(test.getTargetContext(),base);java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        try{
            test.runOnMainSync(()->{try{Field f=MainActivity.class.getDeclaredField("api");f.setAccessible(true);f.set(activity,api);call(activity,"watchFilm",new Class<?>[]{JSONObject.class},new JSONObject().put("title","Fixture Movie").put("year","2026"));}catch(Throwable e){failure.set(e);}});
            Thread.sleep(800);
            test.runOnMainSync(()->{try{
                require(field(activity,"page").equals("detail")&&field(activity,"player")==null,"click opens detail without automatic playback");
                require(field(activity,"detailSourceLines")==null,"detail keeps source list collapsed");
                android.widget.Button sourceButton=(android.widget.Button)field(activity,"sourceChoiceButton");require(sourceButton.getText().toString().contains("当前线路"),"detail button shows current source");
                call(activity,"chooseSources",new Class<?>[]{boolean.class},false);android.widget.LinearLayout rows=(android.widget.LinearLayout)field(activity,"sourceLines");require(rows.getChildCount()==3,"streamed sources render inside dialog");
                ((java.util.Map<String,String>)field(activity,"sourceSpeeds")).put("fast+1","请求超时");call(activity,"refreshSourceLines",new Class<?>[]{});
                require(rows.findViewWithTag("fast+1").isEnabled(),"failed probe keeps manual source selection enabled");
                JSONObject old=(JSONObject)field(activity,"detail");call(activity,"switchSource",new Class<?>[]{JSONObject.class,int.class,long.class,boolean.class,JSONObject.class},api.item("fast"),0,0L,false,old);
            }catch(Throwable e){failure.set(e);}});
            Thread.sleep(300);require(failure.get()==null,"detail and source selection: "+failure.get());
            android.graphics.Bitmap detailImage=test.getUiAutomation().takeScreenshot();saveScreenshot(test,detailImage,"detail-flow-fixture.png");
            test.runOnMainSync(()->{try{require(field(activity,"page").equals("detail")&&field(activity,"player")==null,"select source in detail does not force playback");call(activity,"play",new Class<?>[]{int.class,long.class},0,0L);}catch(Throwable e){failure.set(e);}});
            long deadline=System.currentTimeMillis()+10000;boolean ready=false;
            while(System.currentTimeMillis()<deadline&&!ready){boolean[] state={false};test.runOnMainSync(()->{try{ExoPlayer player=(ExoPlayer)field(activity,"player");state[0]=player!=null&&player.getPlaybackState()==Player.STATE_READY;}catch(Throwable e){failure.set(e);}});ready=state[0];if(!ready)Thread.sleep(50);}
            require(ready,"manual playback succeeds despite failed measurement");Thread.sleep(500);
            test.runOnMainSync(()->{try{androidx.media3.ui.PlayerView controls=(androidx.media3.ui.PlayerView)field(activity,"playerView");require(controls.isControllerFullyVisible(),"controls shown at start");require(controls.findViewById(androidx.media3.ui.R.id.exo_progress)!=null && (controls.findViewById(androidx.media3.ui.R.id.exo_ffwd)!=null||controls.findViewById(androidx.media3.ui.R.id.exo_ffwd_with_amount)!=null),"native progress and fast forward retained");controls.hideController();activity.dispatchKeyEvent(new android.view.KeyEvent(0,23));require(controls.isControllerFullyVisible(),"remote reveals controls");controls.hideController();android.view.View video=controls;require(video.getWidth()==activity.getWindow().getDecorView().getWidth()&&video.getHeight()==activity.getWindow().getDecorView().getHeight(),"fullscreen video has no reserved header or bottom buttons");android.widget.FrameLayout frame=(android.widget.FrameLayout)video.getParent();require(frame.getChildCount()==2&&frame.getChildAt(1).getVisibility()==android.view.View.GONE,"title hidden with controls");}catch(Throwable e){failure.set(e);}});
            android.graphics.Bitmap screenshot=test.getUiAutomation().takeScreenshot();if(screenshot!=null){int pixel=screenshot.getPixel(screenshot.getWidth()/4,screenshot.getHeight()/3);require(android.graphics.Color.green(pixel)>25&&android.graphics.Color.green(pixel)>2*android.graphics.Color.red(pixel)&&android.graphics.Color.green(pixel)>2*android.graphics.Color.blue(pixel),"real green video rendered");saveScreenshot(test,screenshot,"playback-flow-fixture.png");}
            deadline=System.currentTimeMillis()+7000;boolean next=false;
            while(System.currentTimeMillis()<deadline&&!next){boolean[] state={false};test.runOnMainSync(()->{try{state[0]=(Integer)field(activity,"episode")==1&&((JSONObject)field(activity,"detail")).optString("source").equals("fast");}catch(Throwable e){failure.set(e);}});next=state[0];if(!next)Thread.sleep(50);}
            require(next,"episode completion automatically starts next episode on same source");
            test.runOnMainSync(()->{try{call(activity,"chooseSources",new Class<?>[]{boolean.class},true);require(field(activity,"player")!=null,"source dialog retains playback");JSONObject old=(JSONObject)field(activity,"detail");call(activity,"switchSource",new Class<?>[]{JSONObject.class,int.class,long.class,boolean.class,JSONObject.class},api.item("alternate"),0,500L,true,old);}catch(Throwable e){failure.set(e);}});
            Thread.sleep(600);require(api.searches==1,"source switch reuses search results");
            test.runOnMainSync(()->{try{JSONObject bad=new JSONObject(((JSONObject)field(activity,"detail")).toString());bad.put("episodes",new JSONArray().put(base+"/missing.mp4"));Field f=MainActivity.class.getDeclaredField("detail");f.setAccessible(true);f.set(activity,bad);call(activity,"play",new Class<?>[]{int.class,long.class},0,0L);}catch(Throwable e){failure.set(e);}});
            deadline=System.currentTimeMillis()+10000;boolean returned=false;
            while(System.currentTimeMillis()<deadline&&!returned){boolean[] state={false};test.runOnMainSync(()->{try{state[0]=field(activity,"page").equals("detail")&&field(activity,"player")==null;}catch(Throwable e){failure.set(e);}});returned=state[0];if(!returned)Thread.sleep(50);}
            require(returned,"playback failure returns to manual selection");
            for(String origin:new String[]{"home","category","library","results","search"}){
                test.runOnMainSync(()->{try{
                    Field p=MainActivity.class.getDeclaredField("page");p.setAccessible(true);p.set(activity,origin);
                    Field c=MainActivity.class.getDeclaredField("categoryKey");c.setAccessible(true);c.set(activity,"movie");
                    Field l=MainActivity.class.getDeclaredField("libraryKind");l.setAccessible(true);l.set(activity,"favorites");
                    call(activity,"watchFilm",new Class<?>[]{JSONObject.class},api.item("fast"));call(activity,"handleBack",new Class<?>[]{});
                    require(field(activity,"page").equals(origin),"return to "+origin);
                }catch(Throwable e){failure.set(e);}});
            }
            require(failure.get()==null,"flow: "+failure.get());
        }finally{test.runOnMainSync(activity::finish);api.prefs.edit().clear().commit();}
    }
    private static void saveScreenshot(Instrumentation test,android.graphics.Bitmap image,String name)throws Exception{
        if(image==null)return;java.io.File file=new java.io.File(test.getTargetContext().getExternalFilesDir(null),name);try(java.io.FileOutputStream output=new java.io.FileOutputStream(file)){image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);}image.recycle();
    }
}
