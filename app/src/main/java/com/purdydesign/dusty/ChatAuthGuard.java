package com.purdydesign.dusty;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;

/** ChatGPT customization is never applied to known authentication URLs.
 * This is only a presentation guard; URL routing and provider authentication
 * are unchanged.
 */
final class ChatAuthGuard {
 private ChatAuthGuard() {}

 private static final Set<String> AUTH_SEGMENTS = new HashSet<>(Arrays.asList(
  "auth", "authentication", "login", "log-in", "signin", "sign-in",
  "signup", "sign-up", "logout", "log-out", "oauth", "oauth2",
  "authorize", "callback", "verify", "verification", "mfa", "sso",
  "challenge", "session", "reset-password", "password-reset"));
 private static final Set<String> AUTH_QUERY_KEYS = new HashSet<>(Arrays.asList(
  "client_id", "redirect_uri", "code_challenge", "code_verifier",
  "id_token", "access_token", "error_code", "login_hint", "code", "state",
  "response_type", "response_mode", "samlrequest", "samlresponse"));

 static boolean mayCustomize(String url) {
  if (url == null) return false;
  try {
   URI uri = new URI(url);
   String host = uri.getHost();
   if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
       || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443))
    return false;
   host = host.toLowerCase(Locale.ROOT);
   if (!"chatgpt.com".equals(host) && !"www.chatgpt.com".equals(host)) return false;
   String path = uri.getPath();
   if (path != null)
    for (String segment : path.toLowerCase(Locale.ROOT).split("/"))
     if (AUTH_SEGMENTS.contains(segment.split(";", 2)[0])) return false;
   String query = uri.getQuery();
   if (query != null)
    for (String field : query.split("&")) {
     String key = field.split("=", 2)[0].toLowerCase(Locale.ROOT);
     if (AUTH_QUERY_KEYS.contains(key)) return false;
    }
   return true;
  } catch (java.net.URISyntaxException e) {
   return false;
  }
 }
}
