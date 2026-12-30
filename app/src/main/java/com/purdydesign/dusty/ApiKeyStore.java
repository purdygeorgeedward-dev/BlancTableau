package com.purdydesign.dusty;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypts only the user's API key with a non-exportable Android Keystore key.
 * Chat history is app-private; no credentials are in the APK or repository. */
final class ApiKeyStore {
 private final String alias;
 private final SharedPreferences prefs;
 ApiKeyStore(Context context, String provider) {
  if(provider==null||!provider.matches("[a-z][a-z0-9_-]{0,40}"))throw new IllegalArgumentException("Invalid provider");
  alias="pww.api."+provider+".v1";prefs=context.getSharedPreferences("pww_api_key_"+provider,Context.MODE_PRIVATE);
 }
 private SecretKey key() throws Exception {
  KeyStore store = KeyStore.getInstance("AndroidKeyStore");
  store.load(null);
  if (store.containsAlias(alias)) return (SecretKey) store.getKey(alias, null);
  KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
  generator.init(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
   .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
  return generator.generateKey();
 }
 synchronized String read() {
  try {
   String iv = prefs.getString("iv", null), ciphertext = prefs.getString("value", null);
   if (iv == null || ciphertext == null) return null;
   Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
   cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
   return new String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), StandardCharsets.UTF_8);
  } catch (Exception e) { return null; }
 }
 synchronized boolean write(String value) {
  try {
   if (value == null || value.isEmpty()) return prefs.edit().clear().commit();
   if (value.length() > 4096) return false;
   Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
   cipher.init(Cipher.ENCRYPT_MODE, key());
   return prefs.edit().putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
     .putString("value", Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP)).commit();
  } catch (Exception e) { return false; }
 }
}
