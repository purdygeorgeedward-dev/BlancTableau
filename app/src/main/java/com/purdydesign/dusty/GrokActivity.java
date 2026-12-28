package com.purdydesign.dusty;

/** Direct web entry point; no unverified provider-specific scripts or sign-in bypasses. */
public class GrokActivity extends DirectSiteActivity {
 @Override String home() { return "https://grok.com/"; }
 @Override String siteName() { return "PWW Grok"; }
 @Override String keyPrefix() { return "grok."; }
 @Override String[] ruledHosts() { return new String[] { "grok.com" }; }
}
