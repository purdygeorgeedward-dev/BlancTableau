package com.purdydesign.dusty;

/** Simple direct-link wrapper, independent start page, no injected rules. */
abstract class DirectSiteActivity extends MainActivity {
 @Override String rulesAsset() { return ""; }
 @Override String[] signInHosts() { return new String[0]; }
 @Override void filter() { /* Keep the provider page unmodified. */ }
 @Override void settings() {
  String providerId=apiProviderId();
  boolean hasApi=ApiProviders.find(providerId)!=null;
  String[] entries=hasApi?new String[]{"Start Page", "Browsing Mode", "API Chat"}:new String[]{"Start Page", "Browsing Mode"};
  new android.app.AlertDialog.Builder(this).setTitle(siteName() + " settings")
   .setItems(entries, (d, index) -> {
    if (index == 0) editStartPage();
    else if (index == 1) editBrowserMode();
    else if (hasApi) ApiChatActivity.open(this,providerId);
   }).setNegativeButton("Cancel", null).show();
 }
}
