package com.xinye.maoying.tv;

import android.content.Context;
import java.io.*;
import java.net.HttpURLConnection;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/** Supplements old OEM trust stores with verified Mozilla public roots. Hostname verification stays enabled. */
final class TlsCompat {
    private static volatile SSLSocketFactory factory;
    static synchronized void initialize(Context context)throws Exception {
        if(factory!=null)return;
        X509TrustManager system=manager(null);KeyStore roots=KeyStore.getInstance(KeyStore.getDefaultType());roots.load(null,null);
        try(InputStream stream=context.getResources().openRawResource(R.raw.modern_ca)){
            int i=0;for(java.security.cert.Certificate cert:readRoots(stream))roots.setCertificateEntry("mozilla-"+(i++),cert);
            if(i<100)throw new CertificateException("CA bundle incomplete");
        }
        SSLContext tls=SSLContext.getInstance("TLS");tls.init(null,new TrustManager[]{combine(system,manager(roots))},null);factory=tls.getSocketFactory();
    }
    static List<X509Certificate> readRoots(InputStream stream)throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=stream.read(buffer))!=-1)bytes.write(buffer,0,n);
        String pem=new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.US_ASCII);
        java.util.regex.Matcher blocks=java.util.regex.Pattern.compile("-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----",java.util.regex.Pattern.DOTALL).matcher(pem);
        ArrayList<X509Certificate> roots=new ArrayList<>();CertificateFactory parser=CertificateFactory.getInstance("X.509");
        while(blocks.find())roots.add((X509Certificate)parser.generateCertificate(new ByteArrayInputStream(blocks.group().getBytes(java.nio.charset.StandardCharsets.US_ASCII))));
        return roots;
    }
    static X509TrustManager manager(KeyStore roots)throws Exception {
        TrustManagerFactory managers=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());managers.init(roots);
        for(TrustManager value:managers.getTrustManagers())if(value instanceof X509TrustManager)return (X509TrustManager)value;
        throw new GeneralSecurityException("Missing X509 trust manager");
    }
    static X509TrustManager combine(X509TrustManager system,X509TrustManager modern){return new X509TrustManager(){
        public void checkClientTrusted(X509Certificate[] chain,String authType)throws CertificateException{system.checkClientTrusted(chain,authType);}
        public void checkServerTrusted(X509Certificate[] chain,String authType)throws CertificateException{
            try{system.checkServerTrusted(chain,authType);}catch(CertificateException oldStoreFailure){modern.checkServerTrusted(chain,authType);}
        }
        public X509Certificate[] getAcceptedIssuers(){ArrayList<X509Certificate> roots=new ArrayList<>(Arrays.asList(system.getAcceptedIssuers()));roots.addAll(Arrays.asList(modern.getAcceptedIssuers()));return roots.toArray(new X509Certificate[0]);}
    };}
    static void configure(HttpURLConnection connection){if(connection instanceof HttpsURLConnection&&factory!=null)((HttpsURLConnection)connection).setSSLSocketFactory(factory);}
}
