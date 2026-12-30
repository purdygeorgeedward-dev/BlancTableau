package com.purdydesign.dusty;

final class BrowserModeTest {
 static int checks;
 static void check(boolean yes, String msg) {
  checks++;
  if (!yes) throw new AssertionError(msg);
 }
 public static void main(String[] args) {
  String[] activities = {"MainActivity","ClaudeActivity","ClaudeDuetActivity","GeminiActivity","GrokActivity","PerplexityActivity","DeepSeekActivity"};
  java.util.Set<String> keys = new java.util.HashSet<>();
  for (String a : activities) check(keys.add(BrowserMode.preferenceKey(a)), a+" preference");
  for (String v : new String[]{null, "", "webview", "Browser", "garbage"}) check(!BrowserMode.isBrowserBacked(v), "safe default");
  check(BrowserMode.isBrowserBacked("browser"), "browser selected");
  check(!BrowserMode.isBrowserBacked(BrowserMode.valueFor(false)), "switch back");
  check(BrowserMode.isBrowserBacked(BrowserMode.valueFor(true)), "switch to browser");
  String home = "https://chatgpt.com/";
  for (String v : new String[]{null, "", "  ", "javascript:alert(1)", "http://bad.test/", "https://someone@bad.test/"})
   check(home.equals(BrowserMode.launchUrl(home,v)), "invalid custom URL uses default");
  check("https://claude.ai/messages".equals(BrowserMode.launchUrl(home,"https://claude.ai/messages")), "custom start page");
  check(BrowserMode.launchUrl("file:///bad","") == null, "invalid default");
  for (boolean restored : new boolean[]{false,true})
   for (boolean changed : new boolean[]{false,true})
    for (boolean launcher : new boolean[]{false,true})
     check(BrowserMode.shouldAutoOpen(restored,changed,launcher)==(launcher&&(!restored||changed)), "launch policy");
  for (String h : new String[]{"accounts.google.com", "Accounts.Google.com", "appleid.apple.com", "login.microsoftonline.com", "login.live.com"})
   check(BrowserMode.isOutsideSignIn(h, "/"), "provider sign-in " + h);
  check(BrowserMode.isOutsideSignIn("x.com", "/i/oauth2/authorize"), "X oauth");
  check(BrowserMode.isOutsideSignIn("api.twitter.com", "/oauth/authenticate"), "Twitter oauth");
  check(!BrowserMode.isOutsideSignIn("x.com", "/someone/status/1"), "ordinary X link");
  for (String h : new String[]{null, "google.com", "accounts.google.com.bad.test", "chatgpt.com", "accounts.x.ai"})
   check(!BrowserMode.isOutsideSignIn(h, "/oauth"), "not a provider " + h);
  System.out.println(checks+" browsing-mode policy checks passed.");
 }
}
