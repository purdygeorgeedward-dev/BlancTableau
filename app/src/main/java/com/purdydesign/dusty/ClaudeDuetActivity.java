package com.purdydesign.dusty;

/* Dusty Duet: Claude Duet on the web. Shares its sign-in and its switches
   with the Dusty Claude icon, since both are claude.ai. */
public class ClaudeDuetActivity extends ClaudeActivity {
 @Override String home() { return "https://claude.ai/messages"; }
 @Override String siteName() { return "PWW Duet"; }
 /* Signing in can end on the ordinary Claude chat; go back to Duet when it does. */
 private boolean sawSignIn = false;
 @Override void onPageChanged(String url) {
  super.onPageChanged(url);
  if (PageTools.isSignInPage(url)) sawSignIn = true;
  else if (sawSignIn && PageTools.isClaudeHome(url)) {
   sawSignIn = false;
   web.post(() -> { if (web != null) openStartPage(); });
  }
 }
}
