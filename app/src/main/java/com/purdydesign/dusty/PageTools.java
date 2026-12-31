package com.purdydesign.dusty;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Pure rules for the page tools, file picker and downloads (Dec 31, 2026). No Android classes. */
final class PageTools {
 private PageTools() {}

 /** The first https address in pasted text, or null. Mail apps often copy words around a link. */
 static String extractLink(String pasted) {
  if (pasted == null) return null;
  for (String word : pasted.trim().split("\\s+")) {
   int at = word.indexOf("https://");
   if (at < 0) continue;
   String link = word.substring(at);
   while (!link.isEmpty() && ">)]\"'.,".indexOf(link.charAt(link.length() - 1)) >= 0)
    link = link.substring(0, link.length() - 1);
   return link;
  }
  return null;
 }

 /** True only for a plain https address on one of these hosts or their subdomains. */
 static boolean onHosts(String url, String[] hosts) {
  if (url == null) return false;
  try {
   URI uri = new URI(url);
   String host = uri.getHost();
   if (!"https".equals(uri.getScheme()) || host == null || uri.getRawUserInfo() != null
       || (uri.getPort() != -1 && uri.getPort() != 443)) return false;
   host = host.toLowerCase(Locale.ROOT);
   for (String d : hosts) if (host.equals(d) || host.endsWith("." + d)) return true;
   return false;
  } catch (java.net.URISyntaxException e) { return false; }
 }

 /**
  * MIME types for a file input's accept list, or null for "any file". WebView's own
  * intent uses only the first entry, and an entry like ".md" matches no file.
  */
 static String[] mimeTypes(String[] accept, Function<String, String> byExtension) {
  if (accept == null) return null;
  List<String> out = new ArrayList<>();
  for (String group : accept) {
   if (group == null) continue;
   for (String part : group.split(",")) {
    String a = part.trim().toLowerCase(Locale.ROOT);
    if (a.isEmpty()) continue;
    String mime = a.startsWith(".") ? byExtension.apply(a.substring(1)) : a.contains("/") ? a : null;
    // One unknown type would grey out a file the site accepts, so allow everything instead.
    if (mime == null || "*/*".equals(mime)) return null;
    if (!out.contains(mime)) out.add(mime);
   }
  }
  return out.isEmpty() ? null : out.toArray(new String[0]);
 }

 /** A file name with no folders or control characters in it. */
 static String safeFileName(String name) {
  String n = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
  while (n.startsWith(".")) n = n.substring(1);
  if (n.length() > 120) n = n.substring(n.length() - 120);
  return n.isEmpty() ? "download" : n;
 }
}
