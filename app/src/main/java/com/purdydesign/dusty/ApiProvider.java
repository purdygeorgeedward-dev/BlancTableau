package com.purdydesign.dusty;

import java.util.*;

/** Narrow, native API contract. Implementations decide their documented endpoints/headers. */
interface ApiProvider {
 enum Capability { WEB_SEARCH, CODE, IMAGE_GENERATION, FILE_INPUT, SPEECH, TRANSCRIPTION, URL_CONTEXT, X_SEARCH }
 String id();
 String label();
 String defaultModel();
 String keyHelpUrl();
 default String disclosure(){ return "API requests use your own account balance. Web sign-in and web history stay separate. Messages and chosen files are sent directly to the provider."; }
 /** Providers may disallow local retention/replay for specific tool responses. */
 default boolean retainReply(Request request){return true;}
 Set<String> allowedHosts();
 EnumSet<Capability> capabilities();
 List<String> models(ApiHttp http, String key) throws Exception;
 void stream(ApiHttp http, String key, Request request, Listener listener) throws Exception;
 default byte[] speak(ApiHttp http, String key, String text) throws Exception { throw new UnsupportedOperationException(); }
 default String transcribe(ApiHttp http, String key, Attachment audio) throws Exception { throw new UnsupportedOperationException(); }
 default String speechMime() { return "audio/wav"; }
 default String speechExtension() { return ".wav"; }
 interface Listener {
  void text(String chunk);
  void status(String status);
  void citation(String label, String url);
  void artifact(String filename, String mime, byte[] bytes);
  void completed();
 }
 final class Message {
  final String role, text;
  Message(String role, String text) {
   if (!"user".equals(role) && !"assistant".equals(role)) throw new IllegalArgumentException("Unsupported message role");
   this.role=role; this.text=Objects.requireNonNull(text);
  }
 }
 final class Attachment {
  final String filename, mime;
  final byte[] bytes;
  Attachment(String filename, String mime, byte[] bytes) {
   this.filename=Objects.requireNonNull(filename); this.mime=Objects.requireNonNull(mime); this.bytes=Objects.requireNonNull(bytes);
  }
 }
 final class Request {
  final String model, safetyId;
  final List<Message> messages;
  final List<Attachment> attachments;
  final EnumSet<Capability> enabled;
  final int maxOutputTokens;
  Request(String model,List<Message> messages,List<Attachment> attachments,EnumSet<Capability> enabled,String safetyId,int maxOutputTokens) {
   this.model=Objects.requireNonNull(model); this.messages=Collections.unmodifiableList(new ArrayList<>(messages));
   this.attachments=Collections.unmodifiableList(new ArrayList<>(attachments));this.enabled=enabled.clone();
   this.safetyId=Objects.requireNonNull(safetyId);this.maxOutputTokens=maxOutputTokens;
   if(this.messages.isEmpty()||!"user".equals(this.messages.get(this.messages.size()-1).role))throw new IllegalArgumentException("Last message must be user");
  }
 }
}
