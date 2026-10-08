package com.xinye.maoying.tv;

import android.app.Instrumentation;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.*;
import javax.net.ssl.*;

final class TlsChecks {
    static void run(Instrumentation test)throws Exception {
        TlsCompat.initialize(test.getTargetContext());
        KeyStore store=KeyStore.getInstance(KeyStore.getDefaultType());store.load(null,null);X509Certificate isrg=null;int count=0;
        try(InputStream stream=test.getTargetContext().getResources().openRawResource(R.raw.modern_ca)){
            for(X509Certificate root:TlsCompat.readRoots(stream)){store.setCertificateEntry("root-"+(count++),root);if(root.getSubjectX500Principal().getName().contains("ISRG Root X1"))isrg=root;}
        }
        if(isrg==null||count<100)throw new AssertionError("verified public root bundle incomplete");
        X509TrustManager old=new X509TrustManager(){public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("simulated old OEM store");}public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("not accepted");}public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}};
        X509TrustManager combined=TlsCompat.combine(old,TlsCompat.manager(store));combined.checkServerTrusted(new X509Certificate[]{isrg},"RSA");
        try(InputStream stream=test.getContext().getAssets().open("unknown-root.pem")){
            X509Certificate rogue=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(stream);
            try{combined.checkServerTrusted(new X509Certificate[]{rogue},"RSA");throw new AssertionError("unknown self-signed certificate accepted");}catch(CertificateException expected){}
        }
        javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)new java.net.URL("https://example.invalid/").openConnection();HostnameVerifier verifier=connection.getHostnameVerifier();TlsCompat.configure(connection);
        if(verifier!=connection.getHostnameVerifier())throw new AssertionError("hostname verifier changed");connection.disconnect();
    }
}
