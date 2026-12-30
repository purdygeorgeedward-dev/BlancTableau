package com.purdydesign.dusty;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import org.json.*;

/** Claude's documented Messages API. Server tools run on Anthropic, never on Android. */
final class ClaudeApiProvider implements ApiProvider {
 private static final String ROOT = "https://api.anthropic.com/v1";
 private static final String API_VERSION = "2026-10-21";
 private static final int FILE_CAP = 8 * 1024 * 1024;
 private static final int INPUT_CAP = 12 * 1024 * 1024;
 private static final int OUTPUT_CAP = 16 * 1024 * 1024;
 private static final int MAX_STREAM_CHARS = 16 * 1024 * 1024;
 private static final int MAX_SEGMENTS = 3;
 private static final int MAX_BLOCKS = 512;
 private static final String SAFETY_TEXT = "API requests use your own Anthropic balance. Web login and history stay separate. "
  + "Messages and selected attachments are sent directly to Anthropic. Search and code may incur extra charges. "
  + "Code can upload datasets to Anthropic Files with a one-hour expiry; provider retention still applies.";

 @Override public String id(){return "claude";}
 @Override public String label(){return "Claude";}
 @Override public String defaultModel(){return "claude-sonnet-5-6";}
 @Override public String keyHelpUrl(){return "https://platform.claude.com/settings/keys";}
 @Override public String disclosure(){return SAFETY_TEXT;}
 @Override public Set<String> allowedHosts(){return Collections.singleton("api.anthropic.com");}
 @Override public EnumSet<Capability> capabilities(){return EnumSet.of(Capability.WEB_SEARCH,Capability.URL_CONTEXT,Capability.CODE,Capability.FILE_INPUT);}

 private static Map<String,String> headers(String key){
  Map<String,String> h=new LinkedHashMap<>();
  h.put("x-api-key",key);
  h.put("anthropic-version",API_VERSION);
  return h;
 }

 @Override public List<String> models(ApiHttp http,String key)throws Exception{
  LinkedHashSet<String> models=new LinkedHashSet<>();
  Set<String> visited=new HashSet<>();
  String next=ROOT+"/models?limit=100";
  // Models normally fit on one page. Bound pagination, and use only an encoded provider cursor.
  for(int i=0;i<5;i++){
   JSONObject response=http.getJson(next,headers(key));
   JSONArray data=response.getJSONArray("data");
   for(int j=0;j<data.length();j++){
    JSONObject m=data.getJSONObject(j);
    String id=m.getString("id");
    if(!id.isEmpty() && !"retired".equals(m.optString("lifecycle")))models.add(id);
   }
   if(!response.optBoolean("has_more"))break;
   String cursor=response.optString("last_id","");
   if(cursor.isEmpty() || !visited.add(cursor))throw new IOException("Invalid Claude model page");
   next=ROOT+"/models?limit=100&after_id="+URLEncoder.encode(cursor,"UTF-8");
  }
  return new ArrayList<>(models);
 }

 private static JSONObject object(String type)throws JSONException{return new JSONObject().put("type",type);}
 private static JSONObject message(String role,Object content)throws JSONException{return new JSONObject().put("role",role).put("content",content);}
 private static JSONObject citations()throws JSONException{return new JSONObject().put("enabled",true);}
 private static String mime(Attachment attachment){
  String m=attachment.mime.toLowerCase(Locale.ROOT).split(";",2)[0].trim();
  if(!m.equals("application/octet-stream"))return m;
  String name=attachment.filename.toLowerCase(Locale.ROOT);
  if(name.endsWith(".pdf"))return "application/pdf";
  if(name.endsWith(".png"))return "image/png";
  if(name.endsWith(".jpg")||name.endsWith(".jpeg"))return "image/jpeg";
  if(name.endsWith(".gif"))return "image/gif";
  if(name.endsWith(".webp"))return "image/webp";
  if(name.endsWith(".txt")||name.endsWith(".md"))return "text/plain";
  if(name.endsWith(".csv"))return "text/csv";
  if(name.endsWith(".json"))return "application/json";
  return m;
 }
 private static boolean image(String m){return m.equals("image/jpeg")||m.equals("image/png")||m.equals("image/webp")||m.equals("image/gif");}
 private static boolean text(String m){return m.startsWith("text/")||m.equals("application/json")||m.equals("application/xml");}
 private static boolean codeDataset(String m){return m.equals("text/csv")||m.equals("text/tab-separated-values")||m.equals("application/json")||m.equals("application/xml");}
 private static boolean useContainer(Attachment a,boolean code){
  String m=mime(a);
  return !image(m)&&!m.equals("application/pdf")&&code&&(!text(m)||codeDataset(m));
 }
 private static String utf8(byte[] bytes)throws CharacterCodingException{
  return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
 }
 private static String validFileId(String id)throws IOException{
  if(!id.matches("file_[A-Za-z0-9_-]{1,200}"))throw new IOException("Invalid Claude file identifier");
  return id;
 }
 private static String safeFilename(String raw){
  String filename=raw.replaceAll("[\\\\/\\p{Cntrl}]","_").trim();
  if(filename.isEmpty()||filename.equals(".")||filename.equals(".."))return "Claude-file";
  if(filename.length()>180)filename=filename.substring(0,180);
  return filename;
 }

 /** Precheck the complete attachment set before any upload; selected binary datasets are sent only
  * when server code execution is enabled. Images and PDFs use inline input, never remote URLs. */
 private static void validateAttachments(Request request)throws Exception{
  int remaining=INPUT_CAP;
  boolean code=request.enabled.contains(Capability.CODE);
  if(request.attachments.size()>8)throw new IOException("Use no more than eight Claude attachments per request");
  for(Attachment a:request.attachments){
   if(a.bytes.length==0||a.bytes.length>FILE_CAP||a.bytes.length>remaining)
    throw new IOException("Claude attachment size limit exceeded (8 MiB each, 12 MiB total)");
   remaining-=a.bytes.length;
   String m=mime(a);
   if(image(m)||m.equals("application/pdf")||useContainer(a,code))continue;
   if(text(m)){utf8(a.bytes);continue;}
   throw new IOException("This file type needs Claude Code enabled; use PDF, supported images, or UTF-8 text without Code");
  }
 }

 private static JSONObject attachmentBlock(ApiHttp http,Map<String,String> auth,Attachment a,boolean code,Listener listener)throws Exception{
  String m=mime(a);
  if(image(m)||m.equals("application/pdf")){
   JSONObject source=object("base64").put("media_type",m).put("data",Base64.getEncoder().encodeToString(a.bytes));
   JSONObject block=object(image(m)?"image":"document").put("source",source);
   if(!image(m))block.put("title",safeFilename(a.filename)).put("citations",citations());
   return block;
  }
  if(useContainer(a,code)){
   listener.status("Uploading selected file for Claude Code…");
   // Stable Files API: uploads expire in one hour. Expiry is not guaranteed immediate deletion.
   JSONObject uploaded=http.multipart(ROOT+"/files",auth,Collections.singletonMap("expires_in_seconds","3600"),
    "file",new Attachment(safeFilename(a.filename),m,a.bytes));
   return object("container_upload").put("file_id",validFileId(uploaded.getString("id")));
  }
  return object("document").put("title",safeFilename(a.filename)).put("citations",citations())
    .put("source",object("text").put("media_type","text/plain").put("data",utf8(a.bytes)));
 }

 static JSONObject buildPayload(ApiHttp http,Map<String,String> auth,Request request,Listener listener)throws Exception{
  validateAttachments(request);
  JSONArray conversation=new JSONArray();
  for(int i=0;i<request.messages.size()-1;i++){
   Message m=request.messages.get(i);
   if(!m.text.trim().isEmpty())conversation.put(message(m.role,m.text));
  }
  Message last=request.messages.get(request.messages.size()-1);
  boolean code=request.enabled.contains(Capability.CODE);
  JSONArray blocks=new JSONArray();
  if(!last.text.trim().isEmpty())blocks.put(object("text").put("text",last.text));
  for(Attachment a:request.attachments)blocks.put(attachmentBlock(http,auth,a,code,listener));
  if(blocks.length()==0)throw new IOException("Enter a message or select a file");
  if(last.text.trim().isEmpty())blocks.put(object("text").put("text","Review the attached material."));
  conversation.put(message("user",blocks));
  JSONObject payload=new JSONObject().put("model",request.model).put("max_tokens",Math.max(1,Math.min(128000,request.maxOutputTokens)))
    .put("stream",true).put("messages",conversation);
  // Shared safety ID is an opaque installation hash/UUID, never an email address or phone number.
  if(request.safetyId.matches("[A-Za-z0-9_-]{16,128}"))payload.put("metadata",new JSONObject().put("user_id",request.safetyId));
  JSONArray tools=new JSONArray();
  if(request.enabled.contains(Capability.WEB_SEARCH))tools.put(object("web_search_20250305")
     .put("name","web_search").put("max_uses",3));
  if(request.enabled.contains(Capability.URL_CONTEXT)||request.enabled.contains(Capability.WEB_SEARCH))
    tools.put(object("web_fetch_20250910").put("name","web_fetch").put("max_uses",3)
     .put("max_content_tokens",12000).put("citations",citations()));
  if(code)tools.put(object("code_execution_20250825").put("name","code_execution"));
  if(tools.length()>0)payload.put("tools",tools);
  return payload;
 }

 private static boolean safeLink(String url){
  try{
   URI u=new URI(url);
   return ("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))&&u.getHost()!=null&&u.getUserInfo()==null;
  }catch(Exception e){return false;}
 }

 /** A turn may pause while Anthropic is still running server tools. Keep the raw ordered
  * content blocks and continuation container ID for the current turn only; chat history
  * in the common UI retains visible text rather than server tool payloads. */
 private static final class StreamState {
  final Listener listener;
  final Map<String,String> fetchedUrls;
  final Set<String> cited;
  final Set<String> outputFiles;
  final JSONArray blocks=new JSONArray();
  final Map<Integer,StringBuilder> partialInputs=new HashMap<>();
  final Map<Integer,StringBuilder> partialTexts=new HashMap<>(),partialThinking=new HashMap<>(),partialSignatures=new HashMap<>();
  String stop="",container="";
  int chars=0,outputTokens=-1;
  boolean finished=false,incomplete=false;
  StreamState(Listener l,Map<String,String> fetchedUrls,Set<String> cited,Set<String> outputFiles){
   this.listener=l;this.fetchedUrls=fetchedUrls;this.cited=cited;this.outputFiles=outputFiles;
  }
  private void emitCitation(JSONObject citation)throws JSONException{
   if(citation==null)return;
   String label=citation.optString("title",citation.optString("document_title","Source"));
   String url=citation.optString("url","");
   if(url.isEmpty()&&fetchedUrls.containsKey(label))url=fetchedUrls.get(label);
   if(safeLink(url)){
    if(cited.add(url))listener.citation(label,url);
   }else if(citation.has("document_title")){
    // Document citations are not web links. Keep their labels in visible text.
    String key=label+"|"+citation.optInt("document_index",-1)+"|"+citation.optInt("start_page_number",-1);
    if(cited.add(key))listener.text(" [Document: "+label+"]");
   }
  }
  private void blockResult(JSONObject b)throws JSONException{
   String type=b.optString("type");
   JSONObject content=b.optJSONObject("content");
   if("web_fetch_tool_result".equals(type)&&content!=null&&"web_fetch_result".equals(content.optString("type"))){
    JSONObject document=content.optJSONObject("content");
    String url=content.optString("url","");
    String title=document==null?"":document.optString("title","");
    // Avoid assigning a source to two different fetched documents with identical titles.
    if(!title.isEmpty()&&safeLink(url)){
     String old=fetchedUrls.get(title);
     fetchedUrls.put(title,old==null||old.equals(url)?url:"");
    }
    // A fetched source without a returned document title still needs a usable source link.
    if(title.isEmpty()&&safeLink(url)&&cited.add(url))listener.citation(url,url);
   }
   if(("bash_code_execution_tool_result".equals(type)||"code_execution_tool_result".equals(type)
      ||"text_editor_code_execution_tool_result".equals(type))&&content!=null
      &&"bash_code_execution_result".equals(content.optString("type"))){
    JSONArray outputs=content.optJSONArray("content");
    if(outputs!=null)for(int i=0;i<outputs.length();i++){
     JSONObject entry=outputs.optJSONObject(i);
     if(entry!=null&&"bash_code_execution_output".equals(entry.optString("type"))){
      String id=entry.optString("file_id","");
      if(outputFiles.size()<8&&id.matches("file_[A-Za-z0-9_-]{1,200}"))outputFiles.add(id);
     }
    }
   }
   if(content!=null&&content.optString("type").endsWith("_error"))listener.status("A Claude server tool reported an error.");
   JSONArray items=b.optJSONArray("content");
   if(items!=null&&items.length()>0){
    JSONObject first=items.optJSONObject(0);
    if(first!=null&&first.optString("type").endsWith("_error"))listener.status("A Claude server tool reported an error.");
   }
  }
  private void readContainer(JSONObject item){
   JSONObject c=item.optJSONObject("container");
   if(c!=null&&!c.optString("id","").isEmpty())container=c.optString("id");
  }
  void accept(String data)throws Exception{
   if(finished)return;
   if(data.length()>MAX_STREAM_CHARS-chars)throw new IOException("Claude stream exceeds size limit");
   chars+=data.length();
   JSONObject e=new JSONObject(data);
   String type=e.optString("type");
   if("error".equals(type))throw new IOException("Claude reported an API stream error. Check model, permissions or rate limits.");
   if("message_start".equals(type)){
    JSONObject m=e.optJSONObject("message");
    if(m!=null){readContainer(m);JSONObject usage=m.optJSONObject("usage");if(usage!=null)outputTokens=usage.optInt("output_tokens",-1);}
   }else if("content_block_start".equals(type)){
    int i=e.getInt("index");
    if(i<0||i>=MAX_BLOCKS||i!=blocks.length())throw new IOException("Unexpected Claude block index");
    JSONObject b=e.getJSONObject("content_block");
    blocks.put(b);
    String bt=b.optString("type");
    if("text".equals(bt)){
     String initial=b.optString("text","");
     if(!initial.isEmpty())listener.text(initial);
     JSONArray initialCitations=b.optJSONArray("citations");
     if(initialCitations!=null)for(int j=0;j<initialCitations.length();j++)emitCitation(initialCitations.optJSONObject(j));
    }else if("server_tool_use".equals(bt)){
     String name=b.optString("name");
     if("web_search".equals(name))listener.status("Searching the web…");
     else if("web_fetch".equals(name))listener.status("Reading a webpage…");
     else listener.status("Running Claude server tool…");
    }else if("thinking".equals(bt))listener.status("Thinking…");
   }else if("content_block_delta".equals(type)){
    int i=e.getInt("index");
    JSONObject b=blocks.optJSONObject(i),d=e.getJSONObject("delta");
    if(b==null)throw new IOException("Claude stream missing block start");
    switch(d.optString("type")){
     case "text_delta":
      String text=d.getString("text");
      partialTexts.computeIfAbsent(i,n->new StringBuilder(b.optString("text",""))).append(text);listener.text(text);break;
     case "input_json_delta":
      partialInputs.computeIfAbsent(i,n->new StringBuilder()).append(d.getString("partial_json"));break;
     case "citations_delta":
      JSONObject citation=d.getJSONObject("citation");
      JSONArray citations=b.optJSONArray("citations");
      if(citations==null){citations=new JSONArray();b.put("citations",citations);}
      citations.put(citation);emitCitation(citation);break;
     case "thinking_delta":
      partialThinking.computeIfAbsent(i,n->new StringBuilder(b.optString("thinking",""))).append(d.getString("thinking"));break;
     case "signature_delta":
      partialSignatures.computeIfAbsent(i,n->new StringBuilder(b.optString("signature",""))).append(d.getString("signature"));break;
     default:
      // Ignore unknown fields for a completed response but do not replay a mutated partial block.
      incomplete=true;
    }
   }else if("content_block_stop".equals(type)){
    int i=e.getInt("index");JSONObject b=blocks.optJSONObject(i);
    if(b==null)throw new IOException("Claude stream missing block");
    StringBuilder input=partialInputs.remove(i);
    if(input!=null&&input.length()>0)b.put("input",new JSONObject(input.toString()));
    StringBuilder t=partialTexts.remove(i),think=partialThinking.remove(i),sig=partialSignatures.remove(i);
    if(t!=null)b.put("text",t.toString());
    if(think!=null)b.put("thinking",think.toString());
    if(sig!=null)b.put("signature",sig.toString());
    blockResult(b);
   }else if("message_delta".equals(type)){
    JSONObject d=e.optJSONObject("delta");
    if(d!=null){stop=d.optString("stop_reason",stop);readContainer(d);}
    JSONObject usage=e.optJSONObject("usage");if(usage!=null)outputTokens=usage.optInt("output_tokens",outputTokens);
    readContainer(e);
   }else if("message_stop".equals(type)){
    finished=true;
   }
  }
 }

 @Override public void stream(ApiHttp http,String key,Request request,Listener listener)throws Exception{
  Map<String,String> auth=headers(key);
  JSONObject payload=buildPayload(http,auth,request,listener);
  JSONArray messages=payload.getJSONArray("messages");
  Map<String,String> fetchedUrls=new HashMap<>();
  // A local document and a fetched document with the same title must not be conflated.
  for(Attachment a:request.attachments)fetchedUrls.put(safeFilename(a.filename),"");
  Set<String> cited=new LinkedHashSet<>(),files=new LinkedHashSet<>();
  int left=payload.getInt("max_tokens");
  for(int segment=0;segment<MAX_SEGMENTS;segment++){
   StreamState state=new StreamState(listener,fetchedUrls,cited,files);
   payload.put("max_tokens",left);
   if(payload.toString().length()>28*1024*1024)throw new IOException("Claude request exceeds size limit");
   http.streamJson(ROOT+"/messages",auth,payload,state::accept);
   if(!state.finished||state.stop.isEmpty()||!state.partialInputs.isEmpty()||!state.partialTexts.isEmpty()
      ||!state.partialThinking.isEmpty()||!state.partialSignatures.isEmpty())
     throw new IOException("Claude stream ended before completion");
   if("pause_turn".equals(state.stop)){
    if(state.incomplete||state.outputTokens<0||segment+1>=MAX_SEGMENTS||state.outputTokens>=left)
      throw new IOException("Claude paused after reaching the continuation or output limit. Try a narrower request.");
    left-=Math.max(1,state.outputTokens);
    messages.put(message("assistant",state.blocks));
    if(!state.container.isEmpty())payload.put("container",state.container);
    listener.status("Continuing Claude server tools…");
    continue;
   }
   if("max_tokens".equals(state.stop))listener.text("\n[Claude reached the output limit.]");
   else if("refusal".equals(state.stop))listener.text("\n[Claude declined this request.]");
   else if(!"end_turn".equals(state.stop)&&!"stop_sequence".equals(state.stop))
      throw new IOException("Claude paused or requested an unsupported client tool.");
   // No network request during the SSE connection. Only documented sandbox output file IDs
   // may trigger metadata and content reads, using the same exact API host and key.
   if(request.enabled.contains(Capability.CODE))downloadArtifacts(http,auth,files,listener);
   if(http.isCancelled())throw new IOException("Request cancelled");
   listener.completed();return;
  }
  throw new IOException("Claude continuation limit reached");
 }

 private static void downloadArtifacts(ApiHttp http,Map<String,String> auth,Set<String> files,Listener listener)throws Exception{
  int remaining=OUTPUT_CAP, count=0;
  for(String file:files){
   if(count>=4||remaining<=0){listener.text("\n[Additional Claude files exceed the download limit.]");break;}
   count++;
   String path=ROOT+"/files/"+validFileId(file);
   try {
    JSONObject meta=http.getJson(path,auth);
    if(!meta.optBoolean("downloadable")||!file.equals(meta.optString("id"))){listener.text("\n[Claude file is not available to download.]");continue;}
    long size=meta.optLong("size_bytes",-1);
    if(size<0||size>remaining){listener.text("\n[Claude file exceeds the download limit.]");continue;}
    String filename=safeFilename(meta.optString("filename","Claude-file"));
    String mimetype=meta.optString("mime_type","application/octet-stream");
    if(!mimetype.matches("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+"))mimetype="application/octet-stream";
    listener.status("Downloading Claude sandbox file…");
    byte[] bytes=http.getBytes(path+"/content",auth,"application/octet-stream",remaining);
    if(bytes.length!=size)throw new IOException("Claude file length differs from its metadata");
    remaining-=bytes.length;
    listener.artifact(filename,mimetype,bytes);
   } catch(IOException e){
    if(http.isCancelled())throw new IOException("Request cancelled");
    listener.text("\n[Unable to download a Claude sandbox file.]");
   }
  }
 }
}
