package com.purdydesign.dusty;

/** Direct web entry point; no unverified provider-specific scripts or sign-in bypasses. */
public class GrokActivity extends DirectSiteActivity {
 @Override String home() { return "https://grok.com/"; }
 @Override String siteName() { return "PWW Grok"; }
 @Override String keyPrefix() { return "grok."; }
 @Override String apiProviderId() { return "grok"; }
 @Override String[] ruledHosts() { return new String[] { "grok.com" }; }
 /* Grok signs in on xAI's own pages, so they stay in the app (Dec 30, 2026).
    Hosts from https://docs.grok.com/x-subscription/sign-in-domains
    (auth.grok.com is already covered by grok.com). */
 // @Override String[] signInHosts() { return new String[] {
 //  "accounts.x.ai", "accounts.spacexsi.com", "auth.grokusercontent.com", "auth.grokipedia.com" }; }
 /* The same page recommends every address under these three, not only the four
    named hosts (checked Dec 31, 2026). */
 @Override String[] signInHosts() { return new String[] {
  "accounts.x.ai", "spacexsi.com", "grokusercontent.com", "grokipedia.com" }; }
}
