package com.purdydesign.dusty;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.system.Os;
import java.io.*;

/** A user-selected local raster. Never sends image bytes or paths into the web page. */
final class BackgroundImage {
 static final long MAX_BYTES = 16L * 1024 * 1024;
 private static final long MAX_PIXELS = 64_000_000L;
 private static final int MAX_RENDER_SIDE = 2048;
 private BackgroundImage() {}

 static File current(Context context, String prefix) {
  String key = "claude.".equals(prefix) ? "claude" : "gemini.".equals(prefix) ? "gemini" : "chatgpt";
  return new File(context.getFilesDir(), "visual-background-" + key);
 }

 static final class Draft {
  final File file;
  final Bitmap bitmap;
  Draft(File file, Bitmap bitmap) { this.file = file; this.bitmap = bitmap; }
  void discard() { if (file.exists()) file.delete(); }
 }

 static Draft importRaster(Context context, Uri uri) throws IOException {
  // A temporary file on the same filesystem allows atomic replacement on Apply.
  File file = File.createTempFile("visual-draft-", ".raster", context.getFilesDir());
  boolean ok = false;
  try {
   try (InputStream in = context.getContentResolver().openInputStream(uri);
        OutputStream out = new FileOutputStream(file)) {
    if (in == null) throw new IOException("Unable to open image");
    byte[] buffer = new byte[16384];
    long total = 0;
    int n;
    while ((n = in.read(buffer)) != -1) {
     if (n == 0) continue;
     total += n;
     if (total > MAX_BYTES) throw new IOException("Image exceeds 16 MB");
     out.write(buffer, 0, n);
    }
   }
   Bitmap bitmap = decode(file);
   if (bitmap == null) throw new IOException("Choose a valid JPG, PNG or WebP image (up to 64 megapixels)");
   ok = true;
   return new Draft(file, bitmap);
  } finally {
   if (!ok) file.delete();
  }
 }

 static Bitmap decode(File file) {
  if (!file.isFile() || file.length() <= 0 || file.length() > MAX_BYTES) return null;
  BitmapFactory.Options options = new BitmapFactory.Options();
  options.inJustDecodeBounds = true;
  BitmapFactory.decodeFile(file.getPath(), options);
  String mime = options.outMimeType;
  if (!("image/jpeg".equals(mime) || "image/png".equals(mime) || "image/webp".equals(mime))) return null;
  if (options.outWidth <= 0 || options.outHeight <= 0 ||
      (long) options.outWidth * options.outHeight > MAX_PIXELS) return null;
  int sample = 1;
  while (Math.max(options.outWidth, options.outHeight) / sample > MAX_RENDER_SIDE) sample *= 2;
  options.inJustDecodeBounds = false;
  options.inSampleSize = sample;
  try { return BitmapFactory.decodeFile(file.getPath(), options); }
  catch (OutOfMemoryError | RuntimeException e) { return null; }
 }

 static void commit(Draft draft, File current) throws IOException {
  try { Os.rename(draft.file.getPath(), current.getPath()); }
  catch (android.system.ErrnoException e) { throw new IOException("Could not save background image", e); }
 }
 static void clear(File current) throws IOException {
  if (current.exists() && !current.delete()) throw new IOException("Could not remove background image");
 }

 /** Center-crop to the view's bounds without stretching or changing the raster. */
 static Drawable preview(Bitmap bitmap) {
  return new Drawable() {
   private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
   @Override public void draw(Canvas canvas) {
    Rect b = getBounds();
    float scale = Math.max(b.width()/(float)bitmap.getWidth(), b.height()/(float)bitmap.getHeight());
    float w = bitmap.getWidth()*scale, h = bitmap.getHeight()*scale;
    float x = b.exactCenterX()-w/2, y = b.exactCenterY()-h/2;
    int checkpoint = canvas.save();
    canvas.clipRect(b);
    canvas.drawBitmap(bitmap,null,new RectF(x,y,x+w,y+h),paint);
    canvas.restoreToCount(checkpoint);
   }
   @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
   @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
   @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
  };
 }
}
