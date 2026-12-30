package com.purdydesign.dusty;

public final class DeepSeekApiPolicyTest {
 private static int checks;
 private static void check(boolean value,String label) { checks++; if(!value)throw new AssertionError(label); }
 public static void main(String[] args) {
  String origin=DeepSeekApiPolicy.ORIGIN;
  check(DeepSeekApiPolicy.home(DeepSeekApiPolicy.HOME),"local home");
  check(DeepSeekApiPolicy.home(origin+"/"),"root");
  check(!DeepSeekApiPolicy.home(origin+"/evil.html"),"other document denied");
  check(!DeepSeekApiPolicy.home(origin+"/index.html?redirect=bad"),"query");
  check("static/js/main.abcd.js".equals(DeepSeekApiPolicy.assetPath(origin+"/static/js/main.abcd.js")),"bundle JS");
  for(String suffix:new String[]{"/../index.html","/static/../../etc","/static/%2e%2e/x","/static/a%2fb","/secret","/static/x?query=yes","/static/..x"})
   check(DeepSeekApiPolicy.assetPath(origin+suffix)==null,suffix);
  for(String url:new String[]{"https://pww-deepseek.invalid.evil.com/index.html","https://evil@pww-deepseek.invalid/index.html","http://pww-deepseek.invalid/index.html","https://pww-deepseek.invalid:444/index.html","javascript:alert(1)","file:///index.html","content://example/index.html","intent://pww-deepseek.invalid","https://[",""})
   check(!DeepSeekApiPolicy.local(url),url);
  for(String url:new String[]{"https://api.deepseek.com/models","https://api.deepseek.com/anthropic/v1/messages","https://api.deepseek.com/anthropic/v1/files","https://api.deepseek.com/v1/tools/asr","https://api.deepseek.com/v1/tools/tts","https://cdn.deepseek.com/site-icons/deepseek.com"})
   check(DeepSeekApiPolicy.remote(url),url);
  for(String url:new String[]{"https://api.deepseek.com.evil.com","https://api.deepseek.com@evil.com","https://evil.com/?api.deepseek.com","https://api.deepseek.com:8443","http://api.deepseek.com","https://example.org","file:///etc/passwd"})
   check(!DeepSeekApiPolicy.remote(url),url);
  check(DeepSeekApiPolicy.externalLink("https://example.org/article"),"source link");
  check(!DeepSeekApiPolicy.externalLink(origin+"/index.html"),"not external");
  check(!DeepSeekApiPolicy.externalLink("javascript:alert(1)"),"javascript rejected");
  check(DeepSeekApiPolicy.CSP.contains("connect-src https://api.deepseek.com;"),"only API connection");
  check(DeepSeekApiPolicy.CSP.contains("frame-src 'none'"),"no embedded foreign documents");
  check(!DeepSeekApiPolicy.CSP.contains("unsafe-eval"),"no unsafe eval");
  System.out.println("PASS: "+checks+" DeepSeek API isolation checks");
 }
}
