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
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;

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
    private boolean trustedGeoOrigin(String origin) {
        Uri u = Uri.parse(origin == null ? "" : origin);
        return "https".equals(u.getScheme()) && "pinokio732-hue.github.io".equals(u.getHost())
            && (u.getPort() == -1 || u.getPort() == 443);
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
        GeolocationPermissions.getInstance().clearAll();
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                if (trusted(r.getUrl().toString())) {
                    if ("apk-login".equals(r.getUrl().getFragment())) { login(); return true; }
                    return false;
                }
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
                if(!trustedGeoOrigin(origin) || !trusted(web.getUrl())){cb.invoke(origin,false,false);return;}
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
        new AlertDialog.Builder(this).setTitle("GRID · Вход")
            .setItems(new String[]{"Google", "Email и пароль", "Забыли пароль?"}, (d,i)->{
                if(i==0) googleLogin(); else emailLogin(i==2);
            }).setNegativeButton("Отмена",null).show();
    }
    private void googleLogin(){
        try {
            GoogleSignInOptions opts = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail().requestIdToken(getString(R.string.grid_web_client_id)).build();
            startActivityForResult(GoogleSignIn.getClient(this,opts).getSignInIntent(),13);
        } catch(Exception e){Toast.makeText(this,"Google: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void authJs(String operation){
        if(!trusted(web.getUrl()))return;
        web.evaluateJavascript("import('https://www.gstatic.com/firebasejs/13.4.0/firebase-auth.js').then(m=>{"+operation+"}).catch(e=>alert('GRID: '+(e.code||e.message)))",null);
    }
    private void emailLogin(boolean reset){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(32,16,32,8);
        EditText email=new EditText(this);email.setHint("Email");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);l.addView(email);
        EditText pass=new EditText(this);pass.setHint("Пароль GRID");pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);if(!reset)l.addView(pass);
        new AlertDialog.Builder(this).setTitle(reset?"Восстановление пароля":"GRID · Email").setView(l).setNegativeButton("Отмена",null).setPositiveButton(reset?"Отправить письмо":"Войти",(d,w)->{
            String address=JSONObject.quote(email.getText().toString().trim());
            if(reset)authJs("return m.sendPasswordResetEmail(m.getAuth(),"+address+").then(()=>alert('Проверьте почту, включая спам.'))");
            else authJs("return m.signInWithEmailAndPassword(m.getAuth(),"+address+","+JSONObject.quote(pass.getText().toString())+")");
            pass.setText("");
        }).show();
    }
    @Override protected void onActivityResult(int r,int c,Intent d){
        super.onActivityResult(r,c,d);
        if(r==10&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(c,d));chooser=null;}
        if(r==13){try{
            String token=GoogleSignIn.getSignedInAccountFromIntent(d).getResult(ApiException.class).getIdToken();
            if(token==null)throw new IllegalStateException("No ID token");
            authJs("return m.signInWithCredential(m.getAuth(),m.GoogleAuthProvider.credential("+JSONObject.quote(token)+"))");
        }catch(Exception e){Toast.makeText(this,"Google: "+e.getMessage()+". Попробуйте Email.",Toast.LENGTH_LONG).show();}}
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==11&&geo!=null){geo.invoke(geoOrigin,checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED,false);geo=null;}if(r==12&&pending!=null){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)pending.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else pending.deny();pending=null;}}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);web.saveState(b);}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
}
