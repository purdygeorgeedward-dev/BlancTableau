package com.purdydesign.dusty;

/* Dusty Claude: regular claude.ai chat. Rules: assets/dusty-rules-claude.css.
   Sign-in: the emailed code works inside the app. Google and Apple sign-in
   pages open in the phone's browser, so they don't sign the app in. */
public class ClaudeActivity extends MainActivity {
 @Override String home() { return "https://claude.ai/"; }
 @Override String siteName() { return "PWW Claude"; }
 @Override String rulesAsset() { return "dusty-rules-claude.css"; }
 @Override String keyPrefix() { return "claude."; }
 @Override String apiProviderId() { return "claude"; }
 @Override String[] ruledHosts() { return new String[] { "claude.ai" }; }
 @Override String[] signInHosts() { return new String[0]; }
 @Override String[] resetHosts() { return linkHosts(); }
 /* Claude emails a link, not a code, when you ask on the same phone:
    https://support.claude.com/en/articles/13189465-log-in-to-your-claude-account */
 @Override boolean linkSignIn() { return true; }
 /* No app styles or script while signing in, as ChatGPT already does. */
 @Override boolean skipPage(String url) { return PageTools.isSignInPage(url); }
}
