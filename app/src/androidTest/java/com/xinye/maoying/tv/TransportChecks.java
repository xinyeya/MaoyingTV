package com.xinye.maoying.tv;

import android.app.Instrumentation;
import android.content.SharedPreferences;
import android.os.Bundle;
import androidx.media3.datasource.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** Headless checks: no Activity, no UI input, no production account or stream. */
@androidx.media3.common.util.UnstableApi
public final class TransportChecks extends Instrumentation {
    private volatile boolean done;
    private byte[] video;
    private final List<Map<String,String>> requests=Collections.synchronizedList(new ArrayList<>());
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
    private void check(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    @Override public void onStart(){Bundle result=new Bundle();ServerSocket server=null;SharedPreferences prefs=getTargetContext().getSharedPreferences("transport-checks-only",0);
        try{
            TlsChecks.run(this);
            prefs.edit().clear().putString("server","http://old.invalid").putString("cookie","auth=old").commit();MoonApi api=new MoonApi(prefs);
            check(api.base().equals(MoonApi.SERVER)&&!api.loggedIn(),"fixed-server migration clears old origin cookie");
            check(api.absolute("/media/test.m3u8").equals(MoonApi.SERVER+"/media/test.m3u8"),"relative URL");
            check(api.sameOrigin(MoonApi.SERVER+"/api/test")&&!api.sameOrigin("https://cdn.invalid/test.m3u8"),"origin boundary");
            prefs.edit().putString("cookie","auth=new-session").commit();api.rejectSession("/api/enhanced/search","auth=old-session");check(api.loggedIn(),"old 401 cannot clear new login");
            api.rejectSession("/api/login","auth=new-session");check(api.loggedIn(),"bad password cannot clear existing login");
            api.rejectSession("/api/enhanced/search","auth=new-session");check(!api.loggedIn(),"current unauthorized session cleared");
            java.io.PipedWriter writer=new java.io.PipedWriter();java.io.PipedReader pipe=new java.io.PipedReader(writer);java.util.concurrent.CountDownLatch early=new java.util.concurrent.CountDownLatch(1),complete=new java.util.concurrent.CountDownLatch(1);java.util.concurrent.atomic.AtomicReference<Throwable> problem=new java.util.concurrent.atomic.AtomicReference<>();
            Thread streamThread=new Thread(()->{try{MoonApi.readSearchEvents(new BufferedReader(pipe),()->false,event->{if(event.has("pageResults"))early.countDown();});}catch(Throwable error){problem.set(error);}finally{complete.countDown();}});streamThread.start();
            writer.write("{\"site\":\"fast\",\"pageResults\":[{\"source\":\"fast\",\"id\":\"1\"}]}\n");writer.flush();
            check(early.await(2,java.util.concurrent.TimeUnit.SECONDS)&&complete.getCount()==1,"first source rendered before response EOF");writer.write("{\"aggregatedResults\":[]}\n");writer.close();check(complete.await(2,java.util.concurrent.TimeUnit.SECONDS)&&problem.get()==null,"NDJSON completion");
            org.json.JSONObject candidate=new org.json.JSONObject("{\"title\":\"Movie\",\"poster\":\"https://example.invalid/poster.jpg\",\"source\":\"dytt\",\"id\":\"1\",\"year\":\"2026\",\"episodes\":[\"https://example.invalid/video.m3u8\"]}");
            org.json.JSONObject broken=new org.json.JSONObject("{\"title\":\"\",\"poster\":\"\",\"year\":\"unknown\",\"episodes\":[]}");
            org.json.JSONObject merged=MainActivity.mergeDetail(candidate,broken);check(merged.optString("title").equals("Movie")&&merged.optJSONArray("episodes").length()==1&&merged.optString("year").equals("2026"),"empty special-source details retain valid search data");
            prefs.edit().putString("cookie","auth=fixture-only").commit();
            try(InputStream asset=getContext().getAssets().open("transport-video.mp4")){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] chunk=new byte[4096];int n;while((n=asset.read(chunk))!=-1)bytes.write(chunk,0,n);video=bytes.toByteArray();}
            server=new ServerSocket(0,10,InetAddress.getByName("127.0.0.1"));ServerSocket fixture=server;String base="http://127.0.0.1:"+server.getLocalPort();
            Thread worker=new Thread(()->{while(!done){try(Socket socket=fixture.accept()){serve(socket);}catch(IOException e){if(!done)throw new RuntimeException(e);}}},"transport-fixture");worker.start();
            TvHttpDataSource source=new TvHttpDataSource(api);source.open(new DataSpec.Builder().setUri(base+"/redirect").build());byte[] data=new byte[256];int read=source.read(data,0,data.length);check(read>0&&new String(data,0,read,"UTF-8").startsWith("#EXTM3U"),"redirect playback data");source.close();
            source=new TvHttpDataSource(api);source.open(new DataSpec.Builder().setUri(base+"/range").setPosition(100).setLength(100).build());check(source.read(data,0,100)==100&&data[0]==100,"HTTP Range");check(source.read(data,0,100)==-1,"bounded range EOF");source.close();
            source=new TvHttpDataSource(api);source.open(new DataSpec.Builder().setUri(base+"/ignored-range").setPosition(100).setLength(100).build());check(source.read(data,0,100)==100&&data[0]==100,"server ignores range: skip exact bytes");source.close();
            try{new TvHttpDataSource(api).open(new DataSpec.Builder().setUri(base+"/missing").build());throw new AssertionError("404 not reported");}catch(IOException e){check(PlaybackTools.failure(e).contains("HTTP 404"),"HTTP status evidence");}
            String sample=PlaybackTools.probe(api,base+"/master.m3u8");check(sample.contains("ms")&&sample.contains("抽样"),"master, variant and segment speed probe");
            Map<String,String> noRef=new HashMap<>();noRef.put("Referer","");source=new TvHttpDataSource(api,5000,noRef);source.open(new DataSpec.Builder().setUri(base+"/segment.ts").build());source.close();
            check(requests.size()>=8,"expected network requests");for(Map<String,String> headers:requests)check(!headers.containsKey("cookie"),"no login cookie on external origin");check(!requests.get(requests.size()-1).containsKey("referer"),"no-referrer source policy");
            java.util.concurrent.CountDownLatch playbackReady=new java.util.concurrent.CountDownLatch(1);java.util.concurrent.atomic.AtomicReference<Throwable> playbackError=new java.util.concurrent.atomic.AtomicReference<>();androidx.media3.exoplayer.ExoPlayer[] player=new androidx.media3.exoplayer.ExoPlayer[1];
            runOnMainSync(()->{androidx.media3.datasource.DataSource.Factory factory=()->new TvHttpDataSource(api);player[0]=new androidx.media3.exoplayer.ExoPlayer.Builder(getTargetContext()).setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(factory)).build();player[0].setVolume(0);player[0].addListener(new androidx.media3.common.Player.Listener(){@Override public void onPlaybackStateChanged(int state){if(state==androidx.media3.common.Player.STATE_READY)playbackReady.countDown();}@Override public void onPlayerError(androidx.media3.common.PlaybackException error){playbackError.set(error);playbackReady.countDown();}});player[0].setMediaItem(androidx.media3.common.MediaItem.fromUri(base+"/video.mp4"));player[0].prepare();});
            boolean prepared=playbackReady.await(10,java.util.concurrent.TimeUnit.SECONDS);runOnMainSync(()->player[0].release());check(prepared&&playbackError.get()==null,"Media3 prepares real MP4 over custom HTTP transport: "+playbackError.get());
            FlowChecks.run(this,base);
            result.putString("stream","PASS: old trust-store supplementation with public roots, unknown certificate rejection, hostname verification retained, detail-first flow, failed probe manual playback, fullscreen without sidebar, manual source switch without repeated search, playback error returns to manual selection, real MP4 rendering, streaming first source before EOF, session race, empty-detail recovery, redirect, Range, HLS probe, no-referrer.\n");finish(-1,result);
        }catch(Throwable e){result.putString("stream","FAIL: "+e.toString()+"\n");finish(0,result);}finally{done=true;prefs.edit().clear().commit();if(server!=null)try{server.close();}catch(IOException ignored){}}
    }
    private void serve(Socket socket)throws IOException{
        BufferedReader reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8"));String request=reader.readLine();if(request==null)return;String path=request.split(" ")[1];Map<String,String> headers=new HashMap<>();String line;while((line=reader.readLine())!=null&&!line.isEmpty()){int colon=line.indexOf(':');if(colon>0)headers.put(line.substring(0,colon).toLowerCase(Locale.ROOT),line.substring(colon+1).trim());}requests.add(headers);
        String status="200 OK",extra="";byte[] body;
        if(path.equals("/redirect")){status="302 Found";extra="Location: /master.m3u8\r\n";body=new byte[0];}
        else if(path.equals("/master.m3u8"))body="#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000000\n/media.m3u8\n".getBytes("UTF-8");
        else if(path.equals("/media.m3u8"))body="#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\n/segment.ts\n#EXT-X-ENDLIST\n".getBytes("UTF-8");
        else if(path.equals("/missing")||path.equals("/missing.mp4")){status="404 Not Found";body=new byte[0];}
        else if(path.equals("/video.mp4")){body=video;extra="Content-Type: video/mp4\r\n";}
        else{int size=path.equals("/range")?100:512*1024;body=new byte[size];int offset=path.equals("/range")?100:0;for(int i=0;i<size;i++)body[i]=(byte)(i+offset);if(path.equals("/range")){status="206 Partial Content";extra="Content-Range: bytes 100-199/524288\r\n";}}
        OutputStream out=socket.getOutputStream();out.write(("HTTP/1.1 "+status+"\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n"+extra+"\r\n").getBytes("UTF-8"));try{out.write(body);out.flush();}catch(IOException ignored){}
    }
}
