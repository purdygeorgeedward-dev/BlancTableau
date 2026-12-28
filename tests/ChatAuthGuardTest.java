package com.purdydesign.dusty;

final class ChatAuthGuardTest {
 public static void main(String[] args) {
  String[] protectedUrls = {
   null, "", "file:///tmp/example", "http://chatgpt.com/", "https://chatgpt.com.evil.test/",
   "https://chatgpt.com@evil.test/", "https://user@chatgpt.com/", "https://chatgpt.com:444/",
   "https://auth.openai.com/authorize", "https://auth0.openai.com/", "https://accounts.google.com/",
   "https://auth.chatgpt.com/", "https://chatgpt.com/auth/login", "https://chatgpt.com/auth/error",
   "https://chatgpt.com/login", "https://chatgpt.com/sign-in", "https://chatgpt.com/SIGNUP",
   "https://chatgpt.com/api/auth/callback", "https://chatgpt.com/oauth/authorize",
   "https://chatgpt.com/verify", "https://chatgpt.com/mfa", "https://chatgpt.com/LOGIN;foo",
   "https://chatgpt.com/%61uth/login", "https://chatgpt.com/?client_id=x",
   "https://chatgpt.com/?redirect_uri=x", "https://chatgpt.com/?state=x&code=y",
   "https://chatgpt.com/?error_code=client_id_not_found_in_session"
  };
  String[] allowed = {
   "https://chatgpt.com/", "https://chatgpt.com/c/123", "https://chatgpt.com/codex",
   "https://chatgpt.com/images", "https://chatgpt.com/library", "https://chatgpt.com/gpts",
   "https://chatgpt.com/?model=auto", "https://www.chatgpt.com/", "https://chatgpt.com:443/c/example",
   "https://chatgpt.com/c/123?foo=login", "https://chatgpt.com/c/123#my-heading"
  };
  for (String url : protectedUrls) if (ChatAuthGuard.mayCustomize(url)) throw new AssertionError("protected URL allowed: " + url);
  for (String url : allowed) if (!ChatAuthGuard.mayCustomize(url)) throw new AssertionError("chat URL blocked: " + url);
  System.out.println((protectedUrls.length + allowed.length) + " ChatGPT auth URL guards passed.");
 }
}
