package com.purdydesign.dusty;

/** Pure browsing preference and launch policy. Credentials never enter this code. */
final class BrowserMode {
 private BrowserMode() {}
 static String preferenceKey(String activity) { return "browsing_mode." + activity; }
 static boolean isBrowserBacked(String saved) { return "browser".equals(saved); }
 static String valueFor(boolean browser) { return browser ? "browser" : "webview"; }
 static String launchUrl(String home, String saved) {
  String custom = StartPage.validate(saved == null ? "" : saved);
  if (custom != null && !custom.isEmpty()) return custom;
  String fallback = StartPage.validate(home == null ? "" : home);
  return fallback == null || fallback.isEmpty() ? null : fallback;
 }
 /** Sign-in pages of outside providers, which cannot finish inside a WebView. */
 static boolean isOutsideSignIn(String host, String path) {
  if (host == null) return false;
  String h = host.toLowerCase(java.util.Locale.ROOT);
  if (h.equals("accounts.google.com") || h.equals("appleid.apple.com")
      || h.equals("login.microsoftonline.com") || h.equals("login.live.com")) return true;
  // Ordinary links to X stay ordinary links; only its sign-in pages count.
  return (h.equals("x.com") || h.equals("twitter.com") || h.equals("api.x.com") || h.equals("api.twitter.com"))
   && path != null && (path.contains("/oauth") || path.startsWith("/i/flow/login"));
 }
 static boolean shouldAutoOpen(boolean restored, boolean modeChanged, boolean launcherIntent) {
  return launcherIntent && (!restored || modeChanged);
 }
}
