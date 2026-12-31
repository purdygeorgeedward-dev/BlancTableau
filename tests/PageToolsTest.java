package com.purdydesign.dusty;

final class PageToolsTest {
 static int checks;
 static void check(boolean yes, String msg) { checks++; if (!yes) throw new AssertionError(msg); }
 public static void main(String[] args) {
  check("https://claude.ai/magic-link#abc:def".equals(PageTools.extractLink("  Sign in: <https://claude.ai/magic-link#abc:def>  ")), "link inside words");
  check(PageTools.extractLink("http://claude.ai/x") == null, "http refused");
  check(PageTools.extractLink("no link") == null && PageTools.extractLink(null) == null, "no link");
  String[] hosts = {"claude.ai"};
  check(PageTools.onHosts("https://claude.ai/magic-link#a", hosts), "own host");
  check(PageTools.onHosts("https://www.claude.ai/x", hosts), "subdomain");
  for (String bad : new String[] {null, "http://claude.ai/", "https://claude.ai.bad.test/", "https://bad.test/?u=https://claude.ai/",
    "https://someone@claude.ai/", "https://claude.ai:8443/", "https://notclaude.ai/", "javascript:alert(1)"})
   check(!PageTools.onHosts(bad, hosts), "refused " + bad);
  java.util.function.Function<String, String> map = e -> e.equals("pdf") ? "application/pdf" : e.equals("png") ? "image/png" : null;
  check(java.util.Arrays.equals(new String[] {"application/pdf", "image/png", "text/*"},
    PageTools.mimeTypes(new String[] {".pdf,.png", "text/*", "image/png"}, map)), "several types");
  check(PageTools.mimeTypes(new String[] {".pdf,.weird"}, map) == null, "unknown type allows any");
  check(PageTools.mimeTypes(new String[] {""}, map) == null && PageTools.mimeTypes(null, map) == null, "no list");
  check(PageTools.mimeTypes(new String[] {"*/*"}, map) == null, "any");
  check("_.._etc_passwd".equals(PageTools.safeFileName("../../etc/passwd")), "no folders: " + PageTools.safeFileName("../../etc/passwd"));
  check("download".equals(PageTools.safeFileName("...")) && "download".equals(PageTools.safeFileName(null)), "empty name");
  for (String u : new String[] {"https://claude.ai/login", "https://claude.ai/login?returnTo=%2Fmessages", "https://claude.ai/magic-link#a:b"})
   check(PageTools.isSignInPage(u), "sign-in " + u);
  for (String u : new String[] {null, "https://claude.ai/new", "https://claude.ai/messages", "https://claude.ai/chat/abc", "https://claude.ai/"})
   check(!PageTools.isSignInPage(u), "not sign-in " + u);
  check(PageTools.isClaudeHome("https://claude.ai/new") && PageTools.isClaudeHome("https://claude.ai/?x=1"), "claude home");
  check(!PageTools.isClaudeHome("https://claude.ai/messages") && !PageTools.isClaudeHome("https://claude.ai/chat/a")
    && !PageTools.isClaudeHome("https://bad.test/new") && !PageTools.isClaudeHome(null), "not claude home");
  System.out.println(checks + " page tool checks passed.");
 }
}
