package com.purdydesign.dusty;

/** Direct web entry point; no unverified provider-specific scripts or sign-in bypasses. */
public class DeepSeekActivity extends DirectSiteActivity {
 @Override String home() { return "https://chat.deepseek.com/"; }
 @Override String siteName() { return "PWW DeepSeek"; }
 @Override String keyPrefix() { return "deepseek."; }
 @Override void settings() {
  new android.app.AlertDialog.Builder(this).setTitle(siteName() + " settings")
   // .setItems(new String[]{"Start Page", "Browsing Mode", "Open DeepSeek API Chat"}, (d, index) -> {
   .setItems(web != null ? new String[]{"Start Page", "Browsing Mode", "Open DeepSeek API Chat", "Page tools"}
     : new String[]{"Start Page", "Browsing Mode", "Open DeepSeek API Chat"}, (d, index) -> {
    if (index == 0) editStartPage();
    else if (index == 1) editBrowserMode();
    else if (index == 3) pageTools();
    else startActivity(new android.content.Intent(this, DeepSeekApiActivity.class));
   }).setNegativeButton("Cancel", null).show();
 }
 @Override String[] ruledHosts() { return new String[] { "chat.deepseek.com" }; }
}
