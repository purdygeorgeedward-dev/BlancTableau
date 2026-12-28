package com.purdydesign.dusty;

/** Direct web entry point; no unverified provider-specific scripts or sign-in bypasses. */
public class DeepSeekActivity extends DirectSiteActivity {
 @Override String home() { return "https://chat.deepseek.com/"; }
 @Override String siteName() { return "PWW DeepSeek"; }
 @Override String keyPrefix() { return "deepseek."; }
 @Override String[] ruledHosts() { return new String[] { "chat.deepseek.com" }; }
}
