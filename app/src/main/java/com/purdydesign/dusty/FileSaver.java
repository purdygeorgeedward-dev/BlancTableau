package com.purdydesign.dusty;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.webkit.WebView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * Saves a site's download to the phone's Downloads folder (Dec 31, 2026).
 * Before this, signed-in downloads went to the browser, which isn't signed in,
 * and files made by the page (blob: and data:) were refused.
 * Needs Android 10 or newer; older phones keep the old behaviour.
 */
final class FileSaver {
 private FileSaver() {}

 static boolean supported() { return Build.VERSION.SDK_INT >= 29; }

 static void save(Activity activity, WebView web, String url, String userAgent, String disposition, String mime) {
  if (!supported()) return;
  if (url.startsWith("data:")) saveDataUrl(activity, url, disposition, mime);
  else if (url.startsWith("blob:")) saveBlob(activity, web, url, disposition, mime);
  else if (url.startsWith("https://")) saveHttps(activity, url, userAgent, disposition, mime);
  else toast(activity, "This download type is not supported");
 }

 private static String name(String url, String disposition, String mime) {
  if (url.startsWith("https://")) return PageTools.safeFileName(URLUtil.guessFileName(url, disposition, mime));
  String ext = mime == null ? null : MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
  return "PWW-" + System.currentTimeMillis() + (ext == null ? "" : "." + ext);
 }

 // Each address gets only its own cookies, also after a redirect, so a sign-in
 // cookie is never sent on to another site.
 private static void saveHttps(Activity activity, String url, String userAgent, String disposition, String mime) {
  toast(activity, "Downloading");
  new Thread(() -> {
   try {
    String next = url;
    for (int hop = 0; hop < 8; hop++) {
     HttpURLConnection c = (HttpURLConnection) new URL(next).openConnection();
     c.setInstanceFollowRedirects(false);
     c.setConnectTimeout(20000);
     c.setReadTimeout(60000);
     if (userAgent != null) c.setRequestProperty("User-Agent", userAgent);
     String cookies = CookieManager.getInstance().getCookie(next);
     if (cookies != null) c.setRequestProperty("Cookie", cookies);
     int code = c.getResponseCode();
     if (code >= 300 && code < 400) {
      String to = c.getHeaderField("Location");
      c.disconnect();
      if (to == null) break;
      next = new URL(new URL(next), to).toString();
      if (!next.startsWith("https://")) break;
      continue;
     }
     if (code != 200) break;
     String header = c.getHeaderField("Content-Disposition");
     String type = c.getContentType() == null ? mime : c.getContentType().split(";")[0].trim();
     try (InputStream in = c.getInputStream()) {
      write(activity, name(next, header == null ? disposition : header, type), type, in);
     }
     return;
    }
    toast(activity, "Download failed");
   } catch (Exception e) { toast(activity, "Download failed"); }
  }).start();
 }

 private static void saveDataUrl(Activity activity, String url, String disposition, String mime) {
  new Thread(() -> {
   try {
    int comma = url.indexOf(',');
    String head = url.substring(5, comma);
    String body = url.substring(comma + 1);
    byte[] bytes = head.endsWith(";base64")
      ? Base64.decode(body, Base64.DEFAULT)
      : Uri.decode(body).getBytes("UTF-8");
    String type = head.split(";")[0];
    if (type.isEmpty()) type = mime;
    write(activity, name(url, disposition, type), type, new ByteArrayInputStream(bytes));
   } catch (Exception e) { toast(activity, "Download failed"); }
  }).start();
 }

 // A blob: address exists only inside the page, so the page reads it and the app
 // collects the result. No Java object is exposed to the site.
 private static void saveBlob(Activity activity, WebView web, String url, String disposition, String mime) {
  String key = "__pwwBlob" + System.currentTimeMillis();
  String start = "(function(){window." + key + "='';fetch(" + JSONObject.quote(url) + ")"
    + ".then(function(r){return r.blob()}).then(function(b){var f=new FileReader();"
    + "f.onload=function(){window." + key + "=f.result};f.onerror=function(){window." + key + "='error'};"
    + "f.readAsDataURL(b)}).catch(function(){window." + key + "='error'})})()";
  web.evaluateJavascript(start, null);
  collect(activity, web, key, disposition, mime, 0);
 }

 private static void collect(Activity activity, WebView web, String key, String disposition, String mime, int tries) {
  web.postDelayed(() -> {
   if (activity.isDestroyed() || !web.isAttachedToWindow()) return;
   web.evaluateJavascript("window." + key, raw -> {
    String value = "";
    try {
     Object o = new JSONTokener(raw).nextValue();
     if (o instanceof String) value = (String) o;
    } catch (Exception e) { value = "error"; }
    if (value.startsWith("data:")) {
     web.evaluateJavascript("delete window." + key, null);
     saveDataUrl(activity, value, disposition, mime);
    } else if ("error".equals(value) || tries >= 100) toast(activity, "Download failed");
    else collect(activity, web, key, disposition, mime, tries + 1);
   });
  }, 300);
 }

 private static void write(Activity activity, String name, String mime, InputStream in) throws Exception {
  ContentResolver resolver = activity.getApplicationContext().getContentResolver();
  ContentValues values = new ContentValues();
  values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
  if (mime != null && !mime.isEmpty()) values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
  values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
  values.put(MediaStore.MediaColumns.IS_PENDING, 1);
  Uri item = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
  if (item == null) throw new java.io.IOException("no file");
  try {
   try (OutputStream out = resolver.openOutputStream(item)) {
    byte[] buffer = new byte[16384];
    int n;
    while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
   }
   ContentValues done = new ContentValues();
   done.put(MediaStore.MediaColumns.IS_PENDING, 0);
   resolver.update(item, done, null, null);
   toast(activity, "Saved to Downloads: " + name);
  } catch (Exception e) {
   resolver.delete(item, null, null);
   throw e;
  }
 }

 private static void toast(Activity activity, String text) {
  activity.runOnUiThread(() -> Toast.makeText(activity.getApplicationContext(), text, Toast.LENGTH_LONG).show());
 }
}
