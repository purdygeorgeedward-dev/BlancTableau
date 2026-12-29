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
 static boolean shouldAutoOpen(boolean restored, boolean modeChanged, boolean launcherIntent) {
  return launcherIntent && (!restored || modeChanged);
 }
}
