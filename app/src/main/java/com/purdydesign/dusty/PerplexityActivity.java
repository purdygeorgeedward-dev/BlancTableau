package com.purdydesign.dusty;

/** Direct web entry point; no unverified provider-specific scripts or sign-in bypasses. */
public class PerplexityActivity extends DirectSiteActivity {
 @Override String home() { return "https://www.perplexity.ai/"; }
 @Override String siteName() { return "PWW Perplexity"; }
 @Override String keyPrefix() { return "perplexity."; }
 @Override String apiProviderId() { return "perplexity"; }
 @Override String[] ruledHosts() { return new String[] { "perplexity.ai" }; }
 /* Perplexity's help describes emailed login links:
    https://www.perplexity.ai/help-center/en/articles/10354899-i-am-having-issues-signing-in */
 @Override boolean linkSignIn() { return true; }
}
