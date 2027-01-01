package com.purdydesign.dusty;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Separate bundled client. The ordinary PWW WebViews never receive its native bridge. */
public final class DeepSeekApiActivity extends Activity {
 private static final int PICK_FILES = 11, MIC_PERMISSION = 12, EXPORT_HISTORY = 13;
 private static final long MAX_EXPORT = 128L * 1024 * 1024;
 private WebView web;
 private PermissionRequest mic;
 private ValueCallback<Uri[]> chooser;
 private NativeBridge bridge;
 private volatile boolean foreground;
 private volatile File exportFile;

 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  LinearLayout root = new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);
  root.setBackgroundColor(Color.WHITE);
  File[] stale=getCacheDir().listFiles((dir,name)->name.startsWith("pww-deepseek-history-") && name.endsWith(".zip"));
  if(stale!=null) for(File file:stale) if(System.currentTimeMillis()-file.lastModified()>86400000L) file.delete();
  root.setOnApplyWindowInsetsListener((v,i)->{
   if (Build.VERSION.SDK_INT >= 30) {
    android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());
    v.setPadding(b.left,b.top,b.right,b.bottom);
    return new WindowInsets.Builder(i).setInsets(WindowInsets.Type.systemBars(),android.graphics.Insets.NONE)
     .setInsets(WindowInsets.Type.ime(),android.graphics.Insets.NONE).build();
   }
   v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
   return i.replaceSystemWindowInsets(0,0,0,0);
  });
  LinearLayout bar = new LinearLayout(this);
  bar.setGravity(Gravity.CENTER_VERTICAL);
  Button back = new Button(this);
  back.setText("Web mode"); back.setOnClickListener(v -> finish());
  TextView title = new TextView(this); title.setText("DeepSeek API • BYO key"); title.setTextSize(14);
  bar.addView(back); bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  Button forget=new Button(this); forget.setText("Forget key");
  forget.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("Forget API key?")
   .setMessage("Remove the saved key from this device. Existing local chats are kept.")
   .setNegativeButton("Cancel",null).setPositiveButton("Forget",(d,w)->{
    if(new DeepSeekApiKeyStore(this).write(null))web.reload();
    else Toast.makeText(this,"Could not remove key",Toast.LENGTH_SHORT).show();
   }).show());
  bar.addView(forget);
  root.addView(bar,new LinearLayout.LayoutParams(-1,-2));
  web = new WebView(this);
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
  setContentView(root);
  WebSettings settings=web.getSettings();
  settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true);
  settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
  settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  settings.setJavaScriptCanOpenWindowsAutomatically(false);
  settings.setSupportMultipleWindows(false);
  // Native two-finger page zoom; preserve the mobile viewport and text settings.
  settings.setSupportZoom(true);
  settings.setBuiltInZoomControls(true);
  settings.setDisplayZoomControls(false);
  settings.setMediaPlaybackRequiresUserGesture(true);
  if (Build.VERSION.SDK_INT >= 33) settings.setAlgorithmicDarkeningAllowed(false);
  CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
  bridge=new NativeBridge();
  web.addJavascriptInterface(bridge,"PwwNative");
  web.setWebViewClient(new WebViewClient() {
   @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
    String url=req.getUrl().toString();
    if (DeepSeekApiPolicy.local(url)) return serveAsset(url);
    if (!req.isForMainFrame() && DeepSeekApiPolicy.remote(url)) return null;
    return denied();
   }
   @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
    String url=req.getUrl().toString();
    if (req.isForMainFrame() && DeepSeekApiPolicy.home(url)) return false;
    if (req.isForMainFrame() && req.hasGesture() && DeepSeekApiPolicy.externalLink(url)) openLink(url);
    return true;
   }
   @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap icon) {
    if (!DeepSeekApiPolicy.home(url)) view.stopLoading();
   }
  });
  web.setWebChromeClient(new WebChromeClient() {
   @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
    if (chooser != null) chooser.onReceiveValue(null);
    chooser=callback;
    try { startActivityForResult(params.createIntent(),PICK_FILES); return true; }
    catch (Exception e) { chooser.onReceiveValue(null); chooser=null; return true; }
   }
   @Override public void onPermissionRequest(PermissionRequest request) {
    runOnUiThread(()->{
     if (!foreground || !DeepSeekApiPolicy.local(request.getOrigin().toString()) ||
         !Arrays.equals(request.getResources(),new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE})) {
      request.deny(); return;
     }
     if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
      request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
     else {
      if (mic!=null) mic.deny();
      mic=request;
      requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_PERMISSION);
     }
    });
   }
   @Override public void onPermissionRequestCanceled(PermissionRequest request) { if (mic==request) mic=null; }
  });
  web.loadUrl(DeepSeekApiPolicy.HOME);
  android.content.SharedPreferences info=getSharedPreferences("deepseek_api_info",MODE_PRIVATE);
  if(!info.getBoolean("explained",false))new android.app.AlertDialog.Builder(this)
    .setTitle("DeepSeek API")
    .setMessage("Use your own DeepSeek API key. Messages, chosen files and voice requests go directly to DeepSeek and may use your account balance. Your web sign-in and its chats stay separate.")
    .setPositiveButton("Continue",(d,w)->info.edit().putBoolean("explained",true).apply())
    .setNegativeButton("Web mode",(d,w)->finish()).show();
 }

 private void openLink(String url) {
  try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
  catch (Exception e) { Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show(); }
 }
 private WebResourceResponse denied() {
  return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
 }
 private WebResourceResponse serveAsset(String url) {
  String path=DeepSeekApiPolicy.assetPath(url);
  if (path==null) return denied();
  try {
   String mime=path.endsWith(".html")?"text/html":path.endsWith(".js")?"application/javascript":
    path.endsWith(".css")?"text/css":path.endsWith(".woff2")?"font/woff2":path.endsWith(".woff")?"font/woff":
    path.endsWith(".ttf")?"font/ttf":"application/octet-stream";
   Map<String,String> headers=new HashMap<>();
   headers.put("Content-Security-Policy",DeepSeekApiPolicy.CSP);
   headers.put("X-Content-Type-Options","nosniff");
   headers.put("Referrer-Policy","no-referrer");
   headers.put("Permissions-Policy","camera=(), microphone=(self), geolocation=()");
   return new WebResourceResponse(mime,"UTF-8",200,"OK",headers,getAssets().open("deepseek-api/"+path));
  } catch (IOException e) {
   return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",Collections.emptyMap(),
      new ByteArrayInputStream("DeepSeek API client assets missing. Reinstall a complete build.".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
  }
 }
 @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] grants) {
  super.onRequestPermissionsResult(req,permissions,grants);
  if (req==MIC_PERMISSION && mic!=null) {
   PermissionRequest pending=mic; mic=null;
   if (grants.length==1 && grants[0]==PackageManager.PERMISSION_GRANTED && !isFinishing())
    pending.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
   else pending.deny();
  }
 }
 @Override protected void onActivityResult(int req,int result,Intent data) {
  super.onActivityResult(req,result,data);
  if (req==PICK_FILES && chooser!=null) {
   chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data)); chooser=null;
  }
  if (req==EXPORT_HISTORY) {
   File file=exportFile; exportFile=null;
   if (file==null) return;
   Uri uri=result==RESULT_OK && data!=null?data.getData():null;
   if (uri==null) {file.delete();return;}
   new Thread(()->{
    boolean ok=false;
    try (InputStream in=new FileInputStream(file); OutputStream out=getContentResolver().openOutputStream(uri,"w")) {
     if (out!=null) {byte[] buf=new byte[65536];int count;while((count=in.read(buf))!=-1)out.write(buf,0,count);ok=true;}
    } catch(IOException ignored) {} finally {file.delete();}
    final boolean saved=ok;
    runOnUiThread(()->Toast.makeText(this,saved?"Chat history saved":"Could not save chat history",Toast.LENGTH_LONG).show());
   },"pww-history-export").start();
  }
 }
 @Override protected void onResume(){super.onResume();foreground=true;if(web!=null)web.onResume();}
 @Override protected void onPause(){foreground=false;if(web!=null)web.onPause();super.onPause();}
 @Override protected void onDestroy(){
  if(mic!=null){mic.deny();mic=null;}
  if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}
  if(bridge!=null)bridge.abortExport();
  if(exportFile!=null){exportFile.delete();exportFile=null;}
  if(web!=null){web.removeJavascriptInterface("PwwNative");web.stopLoading();web.destroy();web=null;}
  super.onDestroy();
 }

 /** The only JS bridge is on the bundled, CSP-restricted origin. No filesystem paths or URLs
  * can be supplied by scripts. The key is returned only to this local frontend. */
 public final class NativeBridge {
  private final DeepSeekApiKeyStore keys=new DeepSeekApiKeyStore(DeepSeekApiActivity.this);
  private File temp;
  private OutputStream stream;
  private long size;
  @JavascriptInterface public String readApiKey(){return keys.read();}
  @JavascriptInterface public boolean writeApiKey(String value){return keys.write(value);}
  @JavascriptInterface public synchronized boolean beginExport(){
   abortExport();
   if(!foreground || exportFile!=null)return false;
   try {temp=File.createTempFile("pww-deepseek-history-",".zip",getCacheDir());stream=new FileOutputStream(temp);size=0;return true;}
   catch(IOException e){abortExport();return false;}
  }
  @JavascriptInterface public synchronized boolean appendExport(String chunk){
   if(stream==null || chunk==null || chunk.length()>100000)return false;
   try {
    byte[] bytes=Base64.decode(chunk,Base64.DEFAULT);
    if (size+bytes.length>MAX_EXPORT) {abortExport();return false;}
    stream.write(bytes);size+=bytes.length;return true;
   } catch (Exception e){abortExport();return false;}
  }
  @JavascriptInterface public synchronized boolean finishExport(){
   if(stream==null || size==0 || !foreground){abortExport();return false;}
   try {stream.close();}catch(IOException e){abortExport();return false;}
   stream=null;File file=temp;temp=null;exportFile=file;
   runOnUiThread(()->{
    try {
     Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE)
      .putExtra(Intent.EXTRA_TITLE,"DeepSeek-history.zip");
     startActivityForResult(save,EXPORT_HISTORY);
    } catch(Exception e){file.delete();exportFile=null;Toast.makeText(DeepSeekApiActivity.this,"No file saver available",Toast.LENGTH_SHORT).show();}
   });
   return true;
  }
  @JavascriptInterface public synchronized void abortExport(){
   if(stream!=null)try{stream.close();}catch(IOException ignored){}
   stream=null;if(temp!=null)temp.delete();temp=null;size=0;
  }
 }
}
