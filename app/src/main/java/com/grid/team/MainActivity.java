package com.grid.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.Manifest;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.text.InputType;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String HOME = "https://pinokio732-hue.github.io/Grid/";
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private PermissionRequest pending;
    private GeolocationPermissions.Callback geo;
    private String geoOrigin;
    private boolean trusted(String url) {
        Uri u = Uri.parse(url == null ? "" : url);
        return "https".equals(u.getScheme()) && "pinokio732-hue.github.io".equals(u.getHost()) && u.getPath()!=null && u.getPath().startsWith("/Grid/");
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                if (trusted(r.getUrl().toString())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW,r.getUrl())); } catch(Exception e) { Toast.makeText(MainActivity.this,"Cannot open link",Toast.LENGTH_SHORT).show(); }
                return true;
            }
            @Override public void onPageFinished(WebView v,String url) {
                if (!trusted(url)) return;
                v.evaluateJavascript("if(!window.gridApkLogin){window.gridApkLogin=true;document.addEventListener('click',e=>{const b=e.target.closest('button');if(b&&/google/i.test(b.textContent)&&/sign in|войти|anmelden|piesl/i.test(b.textContent)){e.preventDefault();e.stopImmediatePropagation();location.href='https://pinokio732-hue.github.io/Grid/#apk-login';}},true);}",null);
            }
            @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload) {
                if (trusted(url)&&url.endsWith("#apk-login")) { v.evaluateJavascript("history.replaceState(null,'',location.pathname+location.search)",null); login(); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams p) {
                if(chooser!=null) chooser.onReceiveValue(null); chooser=cb;
                try { startActivityForResult(p.createIntent(),10); } catch(Exception e){chooser.onReceiveValue(null);chooser=null;} return true;
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback cb){
                if(!"https://pinokio732-hue.github.io".equals(origin)){cb.invoke(origin,false,false);return;}
                if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED){cb.invoke(origin,true,false);return;}
                geo=cb;geoOrigin=origin;requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},11);
            }
            @Override public void onPermissionRequest(PermissionRequest r){
                if(!"https://pinokio732-hue.github.io".equals(r.getOrigin().toString())&&!"https://pinokio732-hue.github.io/".equals(r.getOrigin().toString())){r.deny();return;}
                if(!java.util.Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)){r.deny();return;}
                if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else{pending=r;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},12);}
            }
        });
        if(state==null)web.loadUrl(HOME);else if(web.restoreState(state)==null)web.loadUrl(HOME);
    }
    private void login(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(32,16,32,8);
        EditText email=new EditText(this);email.setHint("Email");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);l.addView(email);
        EditText pass=new EditText(this);pass.setHint("Password");pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);l.addView(pass);
        new AlertDialog.Builder(this).setTitle("GRID · Email login").setMessage("Use the password linked to your GRID Google account in the web version.").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Sign in",(d,w)->{
            if(!trusted(web.getUrl()))return;
            String js="import('https://www.gstatic.com/firebasejs/13.4.0/firebase-auth.js').then(m=>m.signInWithEmailAndPassword(m.getAuth(),"+JSONObject.quote(email.getText().toString().trim())+","+JSONObject.quote(pass.getText().toString())+")).catch(e=>alert('GRID: '+e.code))";
            web.evaluateJavascript(js,null);pass.setText("");
        }).show();
    }
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==10&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(c,d));chooser=null;}}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==11&&geo!=null){geo.invoke(geoOrigin,checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED,false);geo=null;}if(r==12&&pending!=null){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)pending.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else pending.deny();pending=null;}}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);web.saveState(b);}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
}
