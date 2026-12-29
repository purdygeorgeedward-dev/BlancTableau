package com.purdydesign.dusty;

/** Simple direct-link wrapper, independent start page, no injected rules. */
abstract class DirectSiteActivity extends MainActivity {
 @Override String rulesAsset() { return ""; }
 @Override String[] signInHosts() { return new String[0]; }
 @Override void filter() { /* Keep the provider page unmodified. */ }
 @Override void settings() {
  new android.app.AlertDialog.Builder(this).setTitle(siteName() + " settings")
   .setItems(new String[]{"Start Page", "Browsing Mode"}, (d, index) -> {
    if (index == 0) editStartPage(); else editBrowserMode();
   }).setNegativeButton("Cancel", null).show();
 }
}
