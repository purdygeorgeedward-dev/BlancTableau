package com.purdydesign.dusty;

import java.net.URI;

/** The bundled client has its own origin and never navigates to untrusted HTML. */
final class DeepSeekApiPolicy {
 static final String ORIGIN = "https://pww-deepseek.invalid";
 static final String HOME = ORIGIN + "/index.html";
 static final String API_HOST = "api.deepseek.com";
 static final String CSP = "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
  + "img-src 'self' data: blob: https://cdn.deepseek.com; font-src 'self' data:; "
  + "connect-src https://api.deepseek.com; media-src 'self' blob: data:; "
  + "worker-src 'self' blob:; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";
 private DeepSeekApiPolicy() {}
 static URI parse(String url) {
  if (url == null) return null;
  try { return URI.create(url); } catch (IllegalArgumentException e) { return null; }
 }
 static boolean exactHttps(URI u, String host) {
  return u != null && "https".equalsIgnoreCase(u.getScheme()) && host.equalsIgnoreCase(u.getHost())
   && u.getRawUserInfo() == null && (u.getPort() == -1 || u.getPort() == 443);
 }
 static boolean local(String url) { return exactHttps(parse(url), "pww-deepseek.invalid"); }
 static boolean home(String url) {
  URI u = parse(url);
  return local(url) && ("/index.html".equals(u.getPath()) || "/".equals(u.getPath()))
   && u.getRawQuery() == null;
 }
 static boolean remote(String url) {
  URI u = parse(url);
  return exactHttps(u, API_HOST) || exactHttps(u, "cdn.deepseek.com");
 }
 static boolean externalLink(String url) {
  URI u = parse(url);
  return u != null && ("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()))
   && u.getHost() != null && u.getRawUserInfo() == null && !local(url);
 }
 static String assetPath(String url) {
  if (!local(url)) return null;
  URI u = parse(url);
  if (u.getRawQuery() != null) return null;
  String path = u.getRawPath();
  if (path == null || path.equals("/") || path.isEmpty()) return "index.html";
  if (u.getRawQuery() != null || !path.matches("/[A-Za-z0-9_./-]+") || path.contains("..")) return null;
  String relative = path.substring(1);
  return relative.equals("index.html") || relative.equals("LICENSE") || relative.startsWith("static/") ? relative : null;
 }
}
