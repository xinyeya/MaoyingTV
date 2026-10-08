package com.xinye.maoying.tv;

import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** HTTP redirects re-evaluate the origin, so server cookies cannot leak to a CDN. */
@androidx.media3.common.util.UnstableApi
final class TvHttpDataSource extends BaseDataSource {
    private final MoonApi api;
    private HttpURLConnection connection;
    private InputStream input;
    private long remaining;
    private boolean opened;
    private final int timeout;
    private final Map<String,String> mediaHeaders;
    TvHttpDataSource(MoonApi api){this(api,15000);}
    TvHttpDataSource(MoonApi api,int timeout){this(api,timeout,Collections.emptyMap());}
    TvHttpDataSource(MoonApi api,int timeout,Map<String,String> headers){super(true);this.api=api;this.timeout=timeout;this.mediaHeaders=headers;}
    @Override public long open(DataSpec spec)throws IOException {
        transferInitializing(spec);URL url=new URL(spec.uri.toString());
        try {
            for(int redirects=0;;redirects++){
                if(redirects>8)throw new IOException("播放地址重定向次数过多");
                connection=(HttpURLConnection)url.openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(timeout);connection.setReadTimeout(timeout);
                TlsCompat.configure(connection);
                connection.setRequestProperty("User-Agent",MoonApi.VIDEO_USER_AGENT);connection.setRequestProperty("Accept","*/*");connection.setRequestProperty("Accept-Encoding","identity");
                // Match the website's request origin. No site credential is sent to an external host.
                String referer=mediaHeaders.containsKey("Referer")?mediaHeaders.get("Referer"):api.base()+"/";if(!referer.isEmpty())connection.setRequestProperty("Referer",referer);
                for(Map.Entry<String,String> header:mediaHeaders.entrySet())if(!header.getValue().isEmpty())connection.setRequestProperty(header.getKey(),header.getValue());
                for(Map.Entry<String,String> header:spec.httpRequestHeaders.entrySet()){if(!header.getKey().equalsIgnoreCase("Cookie")&&!header.getKey().equalsIgnoreCase("Authorization"))connection.setRequestProperty(header.getKey(),header.getValue());}
                if(api.sameOrigin(url.toString())&&api.loggedIn())connection.setRequestProperty("Cookie",api.prefs.getString("cookie",""));
                if(spec.position!=0||spec.length!=C.LENGTH_UNSET){String range="bytes="+spec.position+"-"+(spec.length==C.LENGTH_UNSET?"":spec.position+spec.length-1);connection.setRequestProperty("Range",range);}
                int code=connection.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){String location=connection.getHeaderField("Location");if(location==null)throw new IOException("线路重定向缺少地址");URL next=new URL(url,location);if(!next.getProtocol().equals("http")&&!next.getProtocol().equals("https"))throw new IOException("无效的播放地址");connection.disconnect();connection=null;url=next;continue;}
                if(code<200||code>299)throw new HttpDataSource.InvalidResponseCodeException(code,connection.getResponseMessage(),null,connection.getHeaderFields(),spec,new byte[0]);
                long length=-1;try{String value=connection.getHeaderField("Content-Length");if(value!=null)length=Long.parseLong(value);}catch(NumberFormatException ignored){}long skip=code==200?spec.position:0;
                remaining=spec.length!=C.LENGTH_UNSET?spec.length:length<0?C.LENGTH_UNSET:Math.max(0,length-skip);
                input=connection.getInputStream();opened=true;transferStarted(spec);
                byte[] buffer=new byte[4096];while(skip>0){int n=input.read(buffer,0,(int)Math.min(skip,buffer.length));if(n<0)throw new EOFException("线路不支持这个续播位置");skip-=n;bytesTransferred(n);}
                return remaining;
            }
        }catch(IOException e){close();throw e;}
    }
    @Override public int read(byte[] buffer,int offset,int length)throws IOException{if(length==0)return 0;if(remaining==0)return C.RESULT_END_OF_INPUT;int n=input.read(buffer,offset,remaining==C.LENGTH_UNSET?length:(int)Math.min(length,remaining));if(n<0)return C.RESULT_END_OF_INPUT;if(remaining!=C.LENGTH_UNSET)remaining-=n;bytesTransferred(n);return n;}
    @Override public Uri getUri(){return connection==null?null:Uri.parse(connection.getURL().toString());}
    @Override public Map<String,List<String>> getResponseHeaders(){return connection==null?Collections.emptyMap():connection.getHeaderFields();}
    @Override public void close(){if(input!=null){try{input.close();}catch(IOException ignored){}input=null;}if(connection!=null){connection.disconnect();connection=null;}if(opened){opened=false;transferEnded();}}
}
