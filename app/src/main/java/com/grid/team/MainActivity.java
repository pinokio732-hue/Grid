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
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.core.content.FileProvider;
import android.content.ClipData;
import android.util.Base64;
import java.io.*;
import java.util.Collections;
import java.util.UUID;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;

public class MainActivity extends Activity {
    private static final String HOME = "https://pinokio732-hue.github.io/Grid/index.html";
    private static final String FALLBACK = "https://pinokio732-hue.github.io/Grid/";
    private final android.os.Handler networkHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private int networkAttempt;
    private boolean networkFailed;
    private android.widget.FrameLayout root;
    private LinearLayout networkPanel;
    private android.widget.TextView networkStatus;
    private final Runnable retryTask = () -> loadNetworkAttempt();
    private void startNetworkLoad() {
        networkHandler.removeCallbacks(retryTask);
        networkAttempt = 0;
        loadNetworkAttempt();
    }
    private void loadNetworkAttempt() {
        if (isFinishing() || isDestroyed()) return;
        networkFailed = false;
        networkPanel.setVisibility(android.view.View.GONE);
        web.stopLoading();
        web.getSettings().setCacheMode(networkAttempt == 3 ? WebSettings.LOAD_CACHE_ELSE_NETWORK : WebSettings.LOAD_DEFAULT);
        web.loadUrl(networkAttempt == 2 ? FALLBACK : HOME);
    }
    private void networkError(String url, String detail) {
        if (!trusted(url) || networkFailed) return;
        networkFailed = true;
        networkPanel.setVisibility(android.view.View.VISIBLE);
        networkHandler.removeCallbacks(retryTask);
        if (networkAttempt < 3) {
            networkAttempt++;
            networkStatus.setText("Повторное подключение… " + networkAttempt + "/3");
            networkHandler.postDelayed(retryTask, 1800L);
        } else {
            networkStatus.setText("Нет подключения к GRID.\n" + detail + "\nПроверьте Wi-Fi и повторите попытку.");
        }
    }
    private void createNetworkPanel() {
        root = new android.widget.FrameLayout(this);
        root.addView(web, new android.widget.FrameLayout.LayoutParams(-1,-1));
        networkPanel = new LinearLayout(this);
        networkPanel.setOrientation(LinearLayout.VERTICAL);
        networkPanel.setGravity(android.view.Gravity.CENTER);
        networkPanel.setPadding(32,32,32,32);
        networkPanel.setBackgroundColor(0xff08131d);
        android.widget.TextView title = new android.widget.TextView(this);
        title.setText("GRID · NETWORK"); title.setTextSize(26); title.setTextColor(0xff65dcff);
        networkPanel.addView(title);
        networkStatus = new android.widget.TextView(this);
        networkStatus.setTextColor(0xffeeeeee); networkStatus.setTextSize(16);
        networkStatus.setGravity(android.view.Gravity.CENTER); networkStatus.setPadding(0,24,0,24);
        networkPanel.addView(networkStatus);
        android.widget.Button retry = new android.widget.Button(this);
        retry.setText("Повторить подключение"); retry.setOnClickListener(v -> startNetworkLoad());
        networkPanel.addView(retry);
        root.addView(networkPanel,new android.widget.FrameLayout.LayoutParams(-1,-1));
        networkPanel.setVisibility(android.view.View.GONE);
        // Fit the WebView inside real system bars, including Android 15+ edge-to-edge.
        root.setBackgroundColor(0xff0a1e29);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets safe = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars()
                | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, Math.max(safe.bottom, ime.bottom));
            return androidx.core.view.WindowInsetsCompat.CONSUMED;
        });
        setContentView(root);
        androidx.core.view.ViewCompat.requestApplyInsets(root);
    }
    private WebView web;
    private boolean radioVisible;
    @Override protected void onResume(){super.onResume();radioVisible=true;}
    @Override protected void onPause(){radioVisible=false;super.onPause();}
    static void voiceCommand(String command){MainActivity a=widgetActivity.get();if(a!=null&&!a.isDestroyed()&&a.trusted(a.web.getUrl()))a.web.evaluateJavascript("window.gridVoiceCommand?.("+JSONObject.quote(command)+")",null);}
    private void installVoiceBridge(){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return;
        WebViewCompat.addWebMessageListener(web,"gridVoiceNative",Collections.singleton("https://pinokio732-hue.github.io"),(v,msg,origin,main,reply)->{
            if(!main||!trusted(v.getUrl()))return;
            String command=msg.getData();
            if("stop".equals(command)){stopService(new Intent(this,GridVoiceService.class));return;}
            if("start".equals(command)&&radioVisible&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){
                try{startForegroundService(new Intent(this,GridVoiceService.class));if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},45);}catch(Exception e){Toast.makeText(this,"Radio background unavailable",Toast.LENGTH_LONG).show();}
            }
        });
    }
    private ValueCallback<Uri[]> chooser;
    private PermissionRequest pending;
    private GeolocationPermissions.Callback geo;
    private String geoOrigin;
    private static final int SAVE_PDF = 21;
    private static final long MAX_PDF = 40L * 1024 * 1024;
    private File pdfFile, pendingSave;
    private FileOutputStream pdfStream;
    private String pdfId, pdfMode;
    private long pdfExpected, pdfReceived;
    private boolean trusted(String url) {
        Uri u = Uri.parse(url == null ? "" : url);
        return "https".equals(u.getScheme()) && "pinokio732-hue.github.io".equals(u.getHost()) && u.getPath()!=null && u.getPath().startsWith("/Grid/");
    }
    private boolean trustedGeoOrigin(String origin) {
        Uri u = Uri.parse(origin == null ? "" : origin);
        return "https".equals(u.getScheme()) && "pinokio732-hue.github.io".equals(u.getHost())
            && (u.getPort() == -1 || u.getPort() == 443);
    }
    private boolean mediaStarted;
    private void initMedia() {}
    private void syncMedia(JSONObject o){
        boolean playing=o.optBoolean("playing");
        if(!playing&&!mediaStarted)return;
        Intent i=new Intent(this,GridMediaService.class).setAction("sync").putExtra("playing",playing).putExtra("title",o.optString("station","GRID Audio")).putExtra("position",o.optLong("position",-1)).putExtra("duration",o.optLong("duration",0));
        try { if(playing)startForegroundService(i);else startService(i);mediaStarted=true; }
        catch(Exception e){android.util.Log.e("GRID_MEDIA","Cannot start media service",e);}
    }
    private static java.lang.ref.WeakReference<MainActivity> widgetActivity = new java.lang.ref.WeakReference<>(null);
    static boolean widgetCommand(String cmd){MainActivity a=widgetActivity.get();if(a==null||a.isFinishing()||a.isDestroyed()||!a.trusted(a.web.getUrl())||!("play".equals(cmd)||"prev".equals(cmd)||"next".equals(cmd)))return false;a.seekHandler.removeCallbacks(a.seekTask);a.web.evaluateJavascript("window.gridAudioCommand?window.gridAudioCommand("+JSONObject.quote(cmd)+"):document.getElementById('gr-"+cmd+"')?.click()",null);return true;}
    // Coalesce rapid seek taps; only the newest target reaches the WebView.
    private final android.os.Handler seekHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private long seekTargetMs;
    private final Runnable seekTask = () -> {
        if(!isFinishing() && !isDestroyed() && web!=null && trusted(web.getUrl()))
            web.evaluateJavascript("window.gridAudioSeek?.("+seekTargetMs+")",null);
    };
    static void mediaSeek(long ms){
        MainActivity a=widgetActivity.get();if(a==null)return;
        a.runOnUiThread(()->{
            if(a.isFinishing()||a.isDestroyed())return;
            a.seekTargetMs=Math.max(0,ms);
            a.seekHandler.removeCallbacks(a.seekTask);
            a.seekHandler.postDelayed(a.seekTask,110L);
        });
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        androidx.core.view.WindowInsetsControllerCompat bars = androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);
        initMedia();
        web = new WebView(this);
        createNetworkPanel();
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        GeolocationPermissions.getInstance().clearAll();
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return musicResponse(r);}
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                if (trusted(r.getUrl().toString())) {
                    if ("apk-login".equals(r.getUrl().getFragment())) { login(); return true; }
                    return false;
                }
                try { startActivity(new Intent(Intent.ACTION_VIEW,r.getUrl())); } catch(Exception e) { Toast.makeText(MainActivity.this,"Cannot open link",Toast.LENGTH_SHORT).show(); }
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) networkError(r.getUrl().toString(), e.getDescription().toString());
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
                if (r.isForMainFrame()) networkError(r.getUrl().toString(), "HTTP " + e.getStatusCode());
            }
            @Override public void onPageFinished(WebView v,String url) {
                if (!trusted(url) || networkFailed) return;
                networkHandler.removeCallbacks(retryTask);
                networkPanel.setVisibility(android.view.View.GONE);
                v.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT);
                networkAttempt = 0;
                v.evaluateJavascript("if(!window.gridWidgetTimer){const sync=()=>{const a=document.getElementById('gr-audio');if(!window.gridWidget)return;const n=document.getElementById('gr-now');const station=(navigator.mediaSession?.metadata?.title||n?.textContent||'GRID RADIO').trim();const msg=JSON.stringify(window.gridAudioState?window.gridAudioState():{station,playing:!!a&&!a.paused&&!a.ended});if(msg!==window.gridWidgetLast){window.gridWidgetLast=msg;gridWidget.postMessage(msg)}};window.gridWidgetTimer=setInterval(sync,1000);document.addEventListener('play',sync,true);document.addEventListener('pause',sync,true);document.addEventListener('seeked',sync,true);sync()}",null);
                v.evaluateJavascript("if(!window.gridApkLogin){window.gridApkLogin=true;document.addEventListener('click',e=>{const b=e.target.closest('button');if(b&&/google/i.test(b.textContent)&&/sign in|войти|anmelden|piesl/i.test(b.textContent)){e.preventDefault();e.stopImmediatePropagation();location.hash='apk-login';}},true);}",null);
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
            @Override public void onPermissionRequestCanceled(PermissionRequest r){if(pending==r)pending=null;}
            @Override public void onPermissionRequest(PermissionRequest r){
                if(!trustedGeoOrigin(r.getOrigin().toString()) || !trusted(web.getUrl())){r.deny();return;}
                if(!java.util.Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)){r.deny();return;}
                if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});}else{if(pending!=null)pending.deny();pending=r;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},12);}
            }
        });
        new Thread(this::cleanOldPdfCache).start();
        installPdfBridge();
        installVoiceBridge();
        installMusicBridge();
        installSystemVolumeBridge();
        widgetActivity=new java.lang.ref.WeakReference<>(this);
        if(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) WebViewCompat.addWebMessageListener(web,"gridWidget",Collections.singleton("https://pinokio732-hue.github.io"),(view,message,origin,main,reply)->{if(!main||!trusted(view.getUrl()))return;try{JSONObject o=new JSONObject(message.getData());GridRadioWidget.refresh(this,o.optString("station","GRID RADIO"),o.optBoolean("playing"),o.optLong("position",-1),o.optLong("duration",0));syncMedia(o);}catch(Exception ignored){}});
        if(state!=null){String path=state.getString("gridPendingPdf");if(path!=null)pendingSave=new File(path);}
        if(state==null)startNetworkLoad();else if(web.restoreState(state)==null)startNetworkLoad();
    }

    // GRID V21.5: the native media stream is the shared source of truth.
    private void installSystemVolumeBridge(){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return;
        WebViewCompat.addWebMessageListener(web,"gridSystemVolume",Collections.singleton("https://pinokio732-hue.github.io"),(v,msg,origin,main,reply)->{
            if(!main||!trustedGeoOrigin(origin.toString())||!trusted(v.getUrl()))return;
            String command=msg.getData();
            if(command==null||(!"get".equals(command)&&!command.startsWith("set:")))return;
            try{
                android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
                if(audio==null)return;
                int stream=android.media.AudioManager.STREAM_MUSIC;
                int max=audio.getStreamMaxVolume(stream);
                if(command.startsWith("set:")&&!audio.isVolumeFixed()){
                    double requested=Double.parseDouble(command.substring(4));
                    if(Double.isNaN(requested)||Double.isInfinite(requested))return;
                    int target=(int)Math.round(Math.max(0.0,Math.min(1.0,requested))*max);
                    if(target!=audio.getStreamVolume(stream)|| (target>0&&audio.isStreamMute(stream))){
                        audio.setStreamVolume(stream,target,0);
                        if(target>0&&audio.isStreamMute(stream))audio.adjustStreamVolume(stream,android.media.AudioManager.ADJUST_UNMUTE,0);
                    }
                }
                double volume=audio.isStreamMute(stream)?0.0:((double)audio.getStreamVolume(stream)/Math.max(1,max));
                reply.postMessage(new JSONObject().put("protocol",2).put("volume",Math.max(0.0,Math.min(1.0,volume))).toString());
            }catch(Exception ignored){}
        });
    }
    private final java.util.concurrent.ConcurrentHashMap<String,Uri> musicFiles=new java.util.concurrent.ConcurrentHashMap<>();
    private void installMusicBridge(){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return;
        WebViewCompat.addWebMessageListener(web,"gridMusicNative",Collections.singleton("https://pinokio732-hue.github.io"),(v,m,o,main,reply)->{
            if(!main||!trusted(v.getUrl()))return;
            if("choose".equals(m.getData())){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,71);}
            else if("list".equals(m.getData()))scanMusic();
        });
    }
    private final java.util.concurrent.ConcurrentHashMap<String,String> musicTypes=new java.util.concurrent.ConcurrentHashMap<>();
    private static String musicType(String name){
        if(name==null)return null; int dot=name.lastIndexOf('.'); if(dot<0)return null;
        switch(name.substring(dot+1).toLowerCase(java.util.Locale.ROOT)){
            case "mp3": return "audio/mpeg";
            case "flac": return "audio/flac";
            case "wav": return "audio/wav";
            case "aac": return "audio/aac";
            case "m4a": return "audio/mp4";
            case "m4b": return "audio/mp4";
            case "ogg": return "audio/ogg";
            case "oga": return "audio/ogg";
            case "opus": return "audio/ogg";
            case "alac": return "audio/mp4";
            case "aif": return "audio/aiff";
            case "aiff": return "audio/aiff";
            case "amr": return "audio/amr";
            case "3ga": return "audio/3gpp";
            default: return null;
        }
    }
    private void scanMusic(){String saved=getPreferences(0).getString("musicTree",null);if(saved==null)return;new Thread(()->{try{
        Uri tree=Uri.parse(saved);String root=android.provider.DocumentsContract.getTreeDocumentId(tree);org.json.JSONArray rows=new org.json.JSONArray();walkMusic(tree,root,rows,0);String name=root.substring(root.lastIndexOf('/')+1);runOnUiThread(()->{if(!isDestroyed()&&trusted(web.getUrl()))web.evaluateJavascript("window.gridMusicLibrary?.("+rows.toString()+","+JSONObject.quote(name)+")",null);});
        }catch(Exception e){runOnUiThread(()->Toast.makeText(this,"Choose music folder again",Toast.LENGTH_SHORT).show());}}).start();}
    private void walkMusic(Uri tree,String parent,org.json.JSONArray rows,int depth)throws Exception{
        if(depth>32||rows.length()>=10000)return;Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
        try(android.database.Cursor c=getContentResolver().query(children,new String[]{"document_id","_display_name","mime_type"},null,null,null)){
            if(c==null)return;while(c.moveToNext()&&rows.length()<10000){String id=c.getString(0),name=c.getString(1),mime=c.getString(2);if("vnd.android.document/directory".equals(mime)){walkMusic(tree,id,rows,depth+1);continue;}String audioType=musicType(name);if(audioType==null)continue;
                String key=UUID.nameUUIDFromBytes((tree.toString()+id).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();musicFiles.put(key,android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,id));musicTypes.put(key,audioType);JSONObject row=new JSONObject();row.put("format",name.substring(name.lastIndexOf('.')+1).toUpperCase(java.util.Locale.ROOT));row.put("key",key);row.put("name",name);row.put("url","https://pinokio732-hue.github.io/Grid/__local_music/"+key);android.media.MediaMetadataRetriever mm=new android.media.MediaMetadataRetriever();try {
                    mm.setDataSource(this,musicFiles.get(key));
                    String[] fields={"title","artist","album","genre","year","bitrate"};
                    int[] codes={android.media.MediaMetadataRetriever.METADATA_KEY_TITLE,android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST,android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM,android.media.MediaMetadataRetriever.METADATA_KEY_GENRE,android.media.MediaMetadataRetriever.METADATA_KEY_YEAR,android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE};
                    for(int j=0;j<fields.length;j++){String value=mm.extractMetadata(codes[j]);if(value!=null)row.put(fields[j],value);}
                }catch(Exception e){android.util.Log.w("GridMusic","Metadata unavailable",e);}finally{try{mm.release();}catch(Exception ignored){}}rows.put(row);
            }
        }
    }
    private WebResourceResponse musicResponse(WebResourceRequest r){Uri u=r.getUrl();String path=u.getPath();if(!trusted(u.toString())||path==null||!path.startsWith("/Grid/__local_music/"))return null;
        Uri file=musicFiles.get(u.getLastPathSegment());if(file==null)return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
        String audioType=musicTypes.get(u.getLastPathSegment());if(audioType==null)audioType="audio/mpeg";
        InputStream in=null;
        try {
            android.content.res.AssetFileDescriptor fd=getContentResolver().openAssetFileDescriptor(file,"r");
            if(fd==null)throw new IOException("No descriptor");
            long size=fd.getLength();
            try { in=fd.createInputStream(); } catch(IOException e){fd.close();throw e;}
            java.util.Map<String,String> headers=new java.util.HashMap<>();
            headers.put("Cache-Control","no-store");
            String range=null;
            for(java.util.Map.Entry<String,String> e:r.getRequestHeaders().entrySet())if(e.getKey().equalsIgnoreCase("Range"))range=e.getValue();
            if(size>=0)headers.put("Accept-Ranges","bytes");
            long from=0,to=size-1;
            boolean partial=size>=0&&range!=null;
            if(partial){
                java.util.regex.Matcher m=java.util.regex.Pattern.compile("bytes=(\\d*)-(\\d*)",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(range.trim());
                boolean valid=m.matches();
                if(valid){try{
                    String first=m.group(1),last=m.group(2);
                    if(first.isEmpty()){long suffix=Long.parseLong(last);valid=suffix>0;from=Math.max(0,size-suffix);}
                    else {from=Long.parseLong(first);if(!last.isEmpty())to=Math.min(to,Long.parseLong(last));}
                }catch(NumberFormatException e){valid=false;}}
                if(!valid||from>to||from>=size){in.close();headers.put("Content-Range","bytes */"+size);return new WebResourceResponse(audioType,null,416,"Range Not Satisfiable",headers,new ByteArrayInputStream(new byte[0]));}
                long remaining=from;
                while(remaining>0){long n=in.skip(remaining);if(n==0){if(in.read()==-1)throw new java.io.EOFException("Music seek");n=1;}remaining-=n;}
                headers.put("Content-Range","bytes "+from+"-"+to+"/"+size);
            }
            final long length=size<0?-1:to-from+1;
            if(length>=0)headers.put("Content-Length",Long.toString(length));
            InputStream bounded=new FilterInputStream(new BufferedInputStream(in,128*1024)){
                long left=length;
                @Override public int read()throws IOException{if(left==0)return -1;int n=super.read();if(n>=0&&left>0)left--;return n;}
                @Override public int read(byte[] b,int off,int len)throws IOException{if(len==0)return 0;if(left==0)return -1;int n=super.read(b,off,left<0?len:(int)Math.min(left,len));if(n>0&&left>0)left-=n;return n;}
                @Override public long skip(long n)throws IOException{long k=super.skip(left<0?n:Math.min(n,left));if(left>0)left-=k;return k;}
                @Override public int available()throws IOException{return left<0?super.available():(int)Math.min(left,super.available());}
                @Override public boolean markSupported(){return false;}
                @Override public synchronized void mark(int n){}
                @Override public synchronized void reset()throws IOException{throw new IOException("mark unsupported");}
            };
            return new WebResourceResponse(audioType,null,partial?206:200,partial?"Partial Content":"OK",headers,bounded);
        }catch(Exception e){if(in!=null)try{in.close();}catch(IOException ignored){}android.util.Log.w("GridMusic","Local audio read failed",e);return new WebResourceResponse("text/plain","UTF-8",500,"Audio Read Error",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
    }
    private void cleanOldPdfCache(){
        File base=new File(getCacheDir(),"grid-pdf");
        File[] dirs=base.listFiles();if(dirs==null)return;
        long cutoff=System.currentTimeMillis()-7L*24*60*60*1000;
        for(File dir:dirs){if(!dir.isDirectory()||dir.lastModified()>=cutoff)continue;
            File[] files=dir.listFiles();if(files!=null)for(File file:files)if(file.isFile()&&file.lastModified()<cutoff)file.delete();
            dir.delete();
        }
    }
    private void abortPdf() {
        if(pdfStream!=null)try{pdfStream.close();}catch(IOException ignored){}
        pdfStream=null;
        if(pdfFile!=null)pdfFile.delete();
        pdfFile=null;pdfId=null;pdfMode=null;pdfReceived=0;pdfExpected=0;
    }
    private void installPdfBridge(){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return;
        WebViewCompat.addWebMessageListener(web,"gridNativePdf",Collections.singleton("https://pinokio732-hue.github.io"),
            (view,message,origin,isMainFrame,reply)->{
                if(!isMainFrame||!trustedGeoOrigin(origin.toString())||!trusted(view.getUrl()))return;
                JSONObject response=new JSONObject();
                String id="",stage="";
                try{
                    JSONObject m=new JSONObject(message.getData());
                    id=m.getString("id");stage=m.getString("stage");
                    if(!id.matches("[A-Za-z0-9_-]{1,80}"))throw new IOException("Invalid transfer ID");
                    if("begin".equals(stage)){
                        if(pendingSave!=null)throw new IOException("Finish the current download first");
                        abortPdf();
                        long size=m.getLong("size");String mode=m.getString("mode");
                        if(size<5||size>MAX_PDF||!("save".equals(mode)||"share".equals(mode)))throw new IOException("Invalid PDF export");
                        String name=m.getString("name").replaceAll("[^A-Za-z0-9._-]","_");
                        if(name.length()>140||!name.endsWith(".pdf")||name.startsWith("."))name="GRID-report.pdf";
                        File base=new File(getCacheDir(),"grid-pdf");
                        File dir=new File(base,UUID.randomUUID().toString());
                        if(!dir.mkdirs())throw new IOException("Cannot create PDF directory");
                        pdfFile=new File(dir,name);pdfStream=new FileOutputStream(pdfFile);
                        pdfId=id;pdfMode=mode;pdfExpected=size;pdfReceived=0;
                    }else if("chunk".equals(stage)){
                        if(!id.equals(pdfId)||pdfStream==null)throw new IOException("No active PDF export");
                        String chunk=m.getString("data");if(chunk.length()>100000)throw new IOException("PDF chunk too large");
                        byte[] bytes=Base64.decode(chunk,Base64.DEFAULT);
                        if(pdfReceived+bytes.length>pdfExpected)throw new IOException("Invalid PDF size");
                        pdfStream.write(bytes);pdfReceived+=bytes.length;
                    }else if("end".equals(stage)){
                        if(!id.equals(pdfId)||pdfStream==null||pdfReceived!=pdfExpected)throw new IOException("Incomplete PDF");
                        pdfStream.close();pdfStream=null;
                        try(FileInputStream in=new FileInputStream(pdfFile)){
                            byte[] header=new byte[5];if(in.read(header)!=5||!"%PDF-".equals(new String(header,java.nio.charset.StandardCharsets.US_ASCII)))throw new IOException("Not a PDF");
                        }
                        File file=pdfFile;
                        if("share".equals(pdfMode)){
                            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".gridpdf",file);
                            Intent send=new Intent(Intent.ACTION_SEND).setType("application/pdf");
                            send.putExtra(Intent.EXTRA_STREAM,uri);send.setClipData(ClipData.newRawUri(file.getName(),uri));
                            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(Intent.createChooser(send,"GRID · PDF"));
                        }else{
                            Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf");
                            save.addCategory(Intent.CATEGORY_OPENABLE);save.putExtra(Intent.EXTRA_TITLE,file.getName());
                            pendingSave=file;
                            try{startActivityForResult(save,SAVE_PDF);}catch(Exception e){pendingSave=null;throw e;}
                        }
                        pdfFile=null;pdfId=null;pdfMode=null;
                    }else if("cancel".equals(stage)){
                        if(id.equals(pdfId))abortPdf();
                    }else throw new IOException("Unknown PDF operation");
                    response.put("ok",true);
                }catch(Exception e){
                    if(id.equals(pdfId)||"begin".equals(stage))abortPdf();
                    try{response.put("ok",false);response.put("error",e.getMessage()==null?"PDF export failed":e.getMessage());}catch(Exception ignored){}
                }
                try{response.put("id",id);response.put("stage",stage);reply.postMessage(response.toString());}catch(Exception ignored){}
            });
    }
    private void savePdfResult(int result,Intent data){
        File file=pendingSave;pendingSave=null;
        if(file==null)return;
        if(result==RESULT_OK&&data!=null&&data.getData()!=null){
            new Thread(()->{
                try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(data.getData(),"w")){
                    if(out==null)throw new IOException("Cannot open destination");
                    byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
                    runOnUiThread(()->Toast.makeText(this,"PDF сохранён",Toast.LENGTH_SHORT).show());
                }catch(Exception e){runOnUiThread(()->Toast.makeText(this,"PDF: "+e.getMessage(),Toast.LENGTH_LONG).show());}
                finally{file.delete();}
            }).start();
        }else {file.delete();Toast.makeText(this,"Сохранение PDF отменено",Toast.LENGTH_SHORT).show();}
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
        if(r==71){if(c==RESULT_OK&&d!=null&&d.getData()!=null){try{Uri u=d.getData();getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);getPreferences(0).edit().putString("musicTree",u.toString()).apply();scanMusic();}catch(Exception e){Toast.makeText(this,"Music folder: "+e.getMessage(),Toast.LENGTH_LONG).show();}}return;}
        if(r==SAVE_PDF){savePdfResult(c,d);return;}
        if(r==10&&chooser!=null){chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(c,d));chooser=null;}
        if(r==13){try{
            String token=GoogleSignIn.getSignedInAccountFromIntent(d).getResult(ApiException.class).getIdToken();
            if(token==null)throw new IllegalStateException("No ID token");
            authJs("return m.signInWithCredential(m.getAuth(),m.GoogleAuthProvider.credential("+JSONObject.quote(token)+"))");
        }catch(Exception e){Toast.makeText(this,"Google: "+e.getMessage()+". Попробуйте Email.",Toast.LENGTH_LONG).show();}}
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==11&&geo!=null){geo.invoke(geoOrigin,checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED,false);geo=null;}if(r==12&&pending!=null){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)pending.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else pending.deny();pending=null;}}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);web.saveState(b);if(pendingSave!=null)b.putString("gridPendingPdf",pendingSave.getAbsolutePath());}
    @Override protected void onDestroy(){seekHandler.removeCallbacks(seekTask);stopService(new Intent(this,GridVoiceService.class));networkHandler.removeCallbacks(retryTask);if(widgetActivity.get()==this){widgetActivity.clear();GridRadioWidget.refresh(this,"GRID RADIO",false);}abortPdf();stopService(new Intent(this,GridMediaService.class));super.onDestroy();}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
}
