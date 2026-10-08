package com.xinye.maoying.tv;

import android.net.Uri;
import android.os.SystemClock;
import androidx.media3.datasource.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

@androidx.media3.common.util.UnstableApi
final class PlaybackTools {
    static final class Media{String url;final Map<String,String> headers=new HashMap<>();}
    static Media resolve(MoonApi api,String raw)throws Exception{
        Media media=new Media();
        String url=api.absolute(raw);
        if(api.sameOrigin(url)&&new URL(url).getPath().startsWith("/api/enhanced/anime/media/")){
            URI uri=new URI(url);String path=uri.getRawPath()+(uri.getRawQuery()==null?"?":"?"+uri.getRawQuery()+"&")+"resolve=1";
            JSONObject response=api.request(path,null);url=api.absolute(response.optString("url"));JSONObject headers=response.optJSONObject("headers");if(headers!=null){for(String key:new String[]{"User-Agent","Referer","Origin"}){String value=headers.optString(key);if(!value.isEmpty())media.headers.put(key,value);}}if(response.optString("referrerPolicy").equals("no-referrer"))media.headers.put("Referer","");
        }
        media.url=url;return media;
    }
    static String failure(Throwable error){
        Throwable deepest=error;
        for(Throwable cause=error;cause!=null;cause=cause.getCause()){
            deepest=cause;
            if(cause instanceof HttpDataSource.InvalidResponseCodeException){int code=((HttpDataSource.InvalidResponseCodeException)cause).responseCode;return "HTTP "+code+(code==401?" · 请求未授权":code==403?" · 线路拒绝请求":code==404?" · 播放地址不存在":"");}
            if(cause instanceof java.security.cert.CertificateExpiredException||cause instanceof java.security.cert.CertificateNotYetValidException)return "证书日期异常，请检查电视时间";
            if(cause instanceof java.security.cert.CertPathValidatorException)return "HTTPS 证书验证失败";
            if(cause instanceof java.net.SocketTimeoutException)return "请求超时";
            if(cause instanceof java.net.UnknownHostException)return "域名无法解析";
        }
        if(deepest instanceof javax.net.ssl.SSLException)return "HTTPS 连接失败";
        return deepest.getMessage()==null?deepest.getClass().getSimpleName():deepest.getMessage();
    }
    static String probe(MoonApi api,String raw)throws Exception{
        Media media=resolve(api,raw);String url=media.url;Sample playlist=sample(api,url,96*1024,media.headers);long latency=playlist.firstByteMs;
        String body=new String(playlist.bytes,java.nio.charset.StandardCharsets.UTF_8);
        if(body.startsWith("#EXTM3U")){
            String child=firstUri(body);if(child==null)throw new IOException("播放列表没有片段");url=new URL(new URL(playlist.url),child).toString();
            if(body.contains("#EXT-X-STREAM-INF")){playlist=sample(api,url,96*1024,media.headers);body=new String(playlist.bytes,java.nio.charset.StandardCharsets.UTF_8);child=firstUri(body);if(!body.startsWith("#EXTM3U")||child==null)throw new IOException("无效的子播放列表");url=new URL(new URL(playlist.url),child).toString();}
            Sample segment=sample(api,url,256*1024,media.headers);if(segment.bytes.length==0)throw new IOException("视频片段为空");
            double kbps=segment.bytes.length*1000.0/Math.max(1,segment.downloadMs)/1024;
            return latency+" ms  ·  "+String.format(Locale.CHINA,kbps>=1024?"%.2f MB/s":"%.0f KB/s",kbps>=1024?kbps/1024:kbps)+"（抽样）";
        }
        String prefix=body.substring(0,Math.min(body.length(),64)).trim().toLowerCase(Locale.ROOT);
        if(prefix.startsWith("<")||prefix.startsWith("{"))throw new IOException("返回网页，非视频数据");
        double kbps=playlist.bytes.length*1000.0/Math.max(1,playlist.downloadMs)/1024;
        return latency+" ms  ·  "+String.format(Locale.CHINA,"%.0f KB/s",kbps)+"（抽样）";
    }
    private static String firstUri(String text){for(String line:text.split("\n")){line=line.trim();if(!line.isEmpty()&&!line.startsWith("#"))return line;}return null;}
    private static final class Sample{byte[] bytes;long firstByteMs,downloadMs;String url;}
    private static Sample sample(MoonApi api,String url,int limit,Map<String,String> headers)throws IOException{
        TvHttpDataSource source=new TvHttpDataSource(api,8000,headers);long start=SystemClock.elapsedRealtime();
        try{source.open(new DataSpec.Builder().setUri(Uri.parse(url)).build());ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];long first=0;while(out.size()<limit){int n=source.read(buffer,0,Math.min(buffer.length,limit-out.size()));if(n<0)break;if(first==0)first=SystemClock.elapsedRealtime();out.write(buffer,0,n);if(SystemClock.elapsedRealtime()-start>10000)break;}Sample sample=new Sample();sample.bytes=out.toByteArray();sample.firstByteMs=(first==0?SystemClock.elapsedRealtime():first)-start;sample.downloadMs=SystemClock.elapsedRealtime()-start;sample.url=source.getUri().toString();return sample;}finally{source.close();}
    }
}
