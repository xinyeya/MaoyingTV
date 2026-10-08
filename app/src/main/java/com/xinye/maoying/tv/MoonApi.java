package com.xinye.maoying.tv;

import android.content.SharedPreferences;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Fixed first-party MoonTV service; login cookies never go to video providers. */
class MoonApi {
    static final String SERVER = "http://tv.xinyehome.top";
    static final String VIDEO_USER_AGENT = "Mozilla/5.0 (Linux; Android 9; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36";
    final SharedPreferences prefs;
    MoonApi(SharedPreferences prefs) {
        this.prefs = prefs;
        String previous=prefs.getString("server", SERVER);
        if(!previous.replaceAll("/+$", "").equals(SERVER)) prefs.edit().remove("cookie").remove("username").apply();
        prefs.edit().remove("server").apply();
    }
    String base() { return SERVER; }
    boolean loggedIn(){return !prefs.getString("cookie", "").isEmpty();}
    boolean sameOrigin(String address){try{URL a=new URL(SERVER),b=new URL(address);return a.getProtocol().equalsIgnoreCase(b.getProtocol())&&a.getHost().equalsIgnoreCase(b.getHost())&&a.getPort()==b.getPort();}catch(Exception e){return false;}}
    String absolute(String address)throws IOException {if(address==null||address.trim().isEmpty())throw new IOException("这条线路没有当前集，请切换线路");URL url=new URL(new URL(SERVER+"/"),address.trim());if(!url.getProtocol().equals("http")&&!url.getProtocol().equals("https"))throw new IOException("这条线路需要网页解析，请切换线路");return url.toString();}
    static String query(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch(Exception e) { throw new IllegalArgumentException(e); } }
    JSONObject request(String path, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base() + path).openConnection();
        TlsCompat.configure(c);
        c.setConnectTimeout(10000); c.setReadTimeout(path.startsWith("/api/enhanced/detail")?10000:45000); c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", "MaoyingTV/0.1 Android TV");
        c.setRequestProperty("Accept", "application/json");
        String cookie = prefs.getString("cookie", "");
        if (!cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
        try {
            if (body != null) {
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try(OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            InputStream stream = code >= 400 ? c.getErrorStream() : c.getInputStream();
            StringBuilder data = new StringBuilder();
            if (stream != null) try(BufferedReader r = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line; while((line = r.readLine()) != null) data.append(line);
            }
            if (code >= 300 && code < 400) throw new IOException("请使用服务器的最终地址（当前返回重定向）");
            if(code==401){rejectSession(path,cookie);throw new IOException(path.equals("/api/login")?"账号或密码错误":"服务器未接受当前登录，请重新登录");}
            JSONObject result;
            try { result = new JSONObject(data.toString()); } catch(JSONException e) { throw new IOException("服务响应异常，请稍后重试"); }
            if (code >= 400) throw new IOException(result.optString("error", "HTTP " + code));
            if (path.equals("/api/login")) {
                String auth = "";
                for (java.util.Map.Entry<String, java.util.List<String>> h : c.getHeaderFields().entrySet()) {
                    if (h.getKey() != null && h.getKey().equalsIgnoreCase("Set-Cookie")) {
                        for(String value : h.getValue()) {value=value.trim();if(value.startsWith("auth=")) auth = value.split(";", 2)[0];}
                    }
                }
                if(auth.length()<=5)throw new IOException("登录响应没有有效会话，请检查服务器登录配置");
                prefs.edit().putString("cookie", auth).apply();
            }
            return result;
        } finally { c.disconnect(); }
    }
    void rejectSession(String path,String sentCookie){
        // A request started before a new login must never delete the new session.
        if(!path.equals("/api/login")&&sentCookie.equals(prefs.getString("cookie","")))prefs.edit().remove("cookie").apply();
    }
    interface SearchUpdate { void accept(JSONObject event)throws Exception; }
    interface Cancelled { boolean get(); }
    void searchStream(String query,Cancelled cancelled,SearchUpdate update)throws Exception{
        if(cancelled.get())return;
        HttpURLConnection connection=(HttpURLConnection)new URL(base()+"/api/enhanced/search?stream=1&timeout=12&q="+MoonApi.query(query)).openConnection();
        String cookie=prefs.getString("cookie","");connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent",VIDEO_USER_AGENT);connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("Cookie",cookie);
        try{
            int code=connection.getResponseCode();if(code==401){rejectSession("/api/enhanced/search",cookie);throw new IOException("服务器未接受当前登录，请重新登录");}
            if(code!=200)throw new IOException("查找线路失败：HTTP "+code);
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(connection.getInputStream(),StandardCharsets.UTF_8))){readSearchEvents(reader,cancelled,update);}
        }finally{connection.disconnect();}
    }
    static void readSearchEvents(BufferedReader reader,Cancelled cancelled,SearchUpdate update)throws Exception{
        String line;while(!cancelled.get()&&(line=reader.readLine())!=null){if(!line.trim().isEmpty())update.accept(new JSONObject(line));}
    }
}
