package com.purdydesign.dusty;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import org.json.*;

/** Grok's native Responses API; this adapter never sends a key to a web page. */
final class GrokApiProvider implements ApiProvider {
 private static final String HOST = "api.grok.com";
 private static final String BASE = "https://" + HOST + "/v1";
 private static final int MAX_FILE_BYTES = 24 * 1024 * 1024;
 private static final int MAX_IMAGE_BYTES = 16 * 1024 * 1024;
 @Override public String id(){return "grok";}
 @Override public String label(){return "Grok";}
 @Override public String defaultModel(){return "grok-4.7";}
 @Override public String keyHelpUrl(){return "https://console.x.ai/";}
 @Override public String disclosure(){
  return "Messages and chosen files go directly to Grok. API costs are separate from web subscriptions; search, code, images, attachment search and speech may cost extra. Uploaded documents request automatic expiry after 24 hours. Attachments are sent for the current turn only; reattach for later file questions. Read-aloud uses AI-generated speech. Web sign-in and history stay separate.";
 }
 @Override public Set<String> allowedHosts(){return Collections.singleton(HOST);}
 @Override public EnumSet<Capability> capabilities(){return EnumSet.of(Capability.WEB_SEARCH,Capability.X_SEARCH,
   Capability.CODE,Capability.IMAGE_GENERATION,Capability.FILE_INPUT,Capability.SPEECH,Capability.TRANSCRIPTION);}

 @Override public List<String> models(ApiHttp http,String key)throws Exception{
  // The language-models endpoint excludes the separate speech, image and video generation models.
  JSONArray values=http.getJson(BASE+"/language-models",ApiHttp.bearer(key)).getJSONArray("models");
  LinkedHashSet<String> ids=new LinkedHashSet<>();
  for(int i=0;i<values.length();i++){
   JSONObject m=values.optJSONObject(i);
   if(m==null)continue;
   addModel(ids,m.optString("id"));
   JSONArray aliases=m.optJSONArray("aliases");
   if(aliases!=null)for(int j=0;j<aliases.length();j++)addModel(ids,aliases.optString(j));
  }
  if(ids.isEmpty())throw new IOException("No Grok language models available for this key.");
  return new ArrayList<>(ids);
 }
 private static void addModel(Set<String> ids,String id){
  if(id.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,199}"))ids.add(id);
 }

 private static JSONObject tool(String type)throws JSONException{return new JSONObject().put("type",type);}
 private static boolean isImage(String mime){
  return mime.equals("image/jpeg")||mime.equals("image/png")||mime.equals("image/webp")||
         mime.equals("image/x-icon")||mime.equals("image/vnd.microsoft.icon")||mime.equals("image/ico");
 }
 private static void validateAttachment(Attachment a)throws IOException{
  if(a.bytes.length==0||a.bytes.length>MAX_FILE_BYTES)throw new IOException("Attachment is empty or exceeds the Grok client size limit.");
  if(a.mime.startsWith("image/")&&!isImage(a.mime))throw new IOException("Grok supports JPEG, PNG, WebP and ICO images.");
  if(a.mime.startsWith("audio/")||a.mime.startsWith("video/"))throw new IOException("Use transcription for audio. Direct video input is not supported in this chat mode.");
 }
 private JSONObject attachmentPart(ApiHttp http,String key,Attachment a,Listener listener)throws Exception{
  validateAttachment(a);
  if(isImage(a.mime)){
   String mime=a.mime.equals("image/ico")?"image/x-icon":a.mime;
   return tool("input_image").put("image_url","data:"+mime+";base64,"+Base64.getEncoder().encodeToString(a.bytes));
  }
  // Private document upload, not a public URL. Provider expires it automatically after 24 hours.
  listener.status("Uploading document to Grok…");
  Map<String,String> fields=new LinkedHashMap<>();
  fields.put("expires_after","86400");fields.put("purpose","assistants");
  JSONObject uploaded=http.multipart(BASE+"/files",ApiHttp.bearer(key),fields,"file",a);
  String id=uploaded.optString("id");
  if(!id.matches("[A-Za-z0-9_-]{1,200}"))throw new IOException("Grok did not return a valid document ID.");
  return tool("input_file").put("file_id",id);
 }

 JSONObject payload(ApiHttp http,String key,Request request,Listener listener)throws Exception{
  long bytes=0;
  for(Attachment a:request.attachments){
   validateAttachment(a);
   bytes+=a.bytes.length;
   if(bytes>MAX_FILE_BYTES)throw new IOException("Attachments exceed the Grok client size limit.");
  }
  JSONArray input=new JSONArray();
  for(int i=0;i<request.messages.size();i++){
   Message m=request.messages.get(i);
   JSONObject item=new JSONObject().put("role",m.role);
   if(i==request.messages.size()-1&&!request.attachments.isEmpty()){
    JSONArray parts=new JSONArray();
    parts.put(tool("input_text").put("text",m.text));
    for(Attachment a:request.attachments)parts.put(attachmentPart(http,key,a,listener));
    item.put("content",parts);
   }else item.put("content",m.text);
   input.put(item);
  }
  JSONObject body=new JSONObject().put("model",request.model).put("input",input)
    .put("store",false).put("stream",true);
  if(request.maxOutputTokens>0)body.put("max_output_tokens",request.maxOutputTokens);
  JSONArray tools=new JSONArray();
  if(request.enabled.contains(Capability.WEB_SEARCH))tools.put(tool("web_search"));
  if(request.enabled.contains(Capability.X_SEARCH))tools.put(tool("x_search"));
  if(request.enabled.contains(Capability.CODE))tools.put(tool("code_interpreter"));
  if(request.enabled.contains(Capability.IMAGE_GENERATION))tools.put(tool("image_generation"));
  if(tools.length()>0)body.put("tools",tools);
  // Structured citations render as a separate list; suppress duplicate raw citation markdown.
  if(request.enabled.contains(Capability.WEB_SEARCH)||request.enabled.contains(Capability.X_SEARCH))
   body.put("include",new JSONArray().put("no_inline_citations"));
  return body;
 }

 @Override public void stream(ApiHttp http,String key,Request request,Listener listener)throws Exception{
  JSONObject body=payload(http,key,request,listener);
  StreamParser parser=new StreamParser(listener,request.enabled.contains(Capability.IMAGE_GENERATION));
  http.streamJson(BASE+"/responses",ApiHttp.bearer(key),body,parser::event);
  if(!parser.completed)throw new IOException("Grok response stopped before completion.");
  listener.completed();
 }

 private static boolean safeCitation(String url){
  try {
   URI uri=new URI(url);
   return ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))&&
         uri.getHost()!=null&&uri.getUserInfo()==null;
  }catch(Exception e){return false;}
 }
 /** Reads typed SSE events; never treats model-created hyperlinks as API destinations. */
 static final class StreamParser {
  private final Listener listener;
  private final boolean imagesEnabled;
  private final Set<String> sources=new HashSet<>();
  private final Set<String> images=new HashSet<>();
  private final Set<String> textStreams=new HashSet<>();
  private int artifactNumber;
  private boolean unindexedText;
  boolean completed;
  StreamParser(Listener listener,boolean imagesEnabled){this.listener=listener;this.imagesEnabled=imagesEnabled;}
  private void cite(String label,String url){
   if(safeCitation(url)&&sources.add(url)){
    if(label.isEmpty()||label.matches("[0-9]+"))label=url;
    listener.citation(label,url);
   }
  }
  private void annotation(JSONObject a){
   if(a!=null&&"url_citation".equals(a.optString("type")))cite(a.optString("title"),a.optString("url"));
  }
  private void annotations(JSONArray list){
   if(list!=null)for(int n=0;n<list.length();n++)annotation(list.optJSONObject(n));
  }
  private String partKey(JSONObject event){
   return event.optInt("output_index",-1)+":"+event.optInt("content_index",-1);
  }
  private void image(JSONObject item)throws IOException{
   if(!imagesEnabled)return;
   String result=item.optString("result","");
   if(result.isEmpty())return;
   String id=item.optString("id","");
   if(result.length()>((MAX_IMAGE_BYTES+2L)/3L)*4L)throw new IOException("Grok image exceeds the client size limit.");
   // A completed output item is repeated in the final response; require the documented ID.
   if(!id.matches("[A-Za-z0-9_-]{1,200}"))throw new IOException("Grok returned an invalid image ID.");
   if(!images.add(id))return;
   byte[] bytes;
   try{bytes=Base64.getDecoder().decode(result);}catch(IllegalArgumentException e){throw new IOException("Grok returned invalid image data.");}
   if(bytes.length>MAX_IMAGE_BYTES)throw new IOException("Grok image exceeds the client size limit.");
   String suffix,mime;
   if(bytes.length>=3&&(bytes[0]&255)==255&&(bytes[1]&255)==216&&(bytes[2]&255)==255){suffix=".jpg";mime="image/jpeg";}
   else if(bytes.length>=8&&(bytes[0]&255)==137&&bytes[1]=='P'&&bytes[2]=='N'&&bytes[3]=='G'&&bytes[4]==13&&bytes[5]==10&&bytes[6]==26&&bytes[7]==10){suffix=".png";mime="image/png";}
   else throw new IOException("Grok returned an unsupported image format.");
   listener.artifact("grok-image-"+(++artifactNumber)+suffix,mime,bytes);
  }
  private void item(JSONObject item,int outputIndex,boolean finalResponse)throws Exception{
   if(item==null)return;
   String type=item.optString("type");
   if("image_generation_call".equals(type)){image(item);return;}
   if(!"message".equals(type))return;
   JSONArray content=item.optJSONArray("content");
   if(content==null)return;
   for(int j=0;j<content.length();j++){
    JSONObject part=content.optJSONObject(j);
    if(part==null)continue;
    if("output_text".equals(part.optString("type"))){
     annotations(part.optJSONArray("annotations"));
     String partKey=outputIndex+":"+j;
     // Most SSE streams include text deltas; final-only messages remain supported without repeating deltas.
     if(finalResponse&&!unindexedText&&textStreams.add(partKey)){
      String text=part.optString("text","");
      if(!text.isEmpty())listener.text(text);
     }
    }
   }
  }
  private void response(JSONObject response)throws Exception{
   if(response==null)throw new IOException("Grok returned an incomplete response.");
   JSONArray output=response.optJSONArray("output");
   if(output!=null)for(int i=0;i<output.length();i++)item(output.optJSONObject(i),i,true);
   JSONArray all=response.optJSONArray("citations");
   if(all!=null)for(int i=0;i<all.length();i++){
    Object raw=all.opt(i);
    if(raw instanceof String)cite((String)raw,(String)raw);
    else if(raw instanceof JSONObject)annotation((JSONObject)raw);
   }
  }
  void event(String data)throws Exception{
   if(data.equals("[DONE]"))return;
   if(completed)return;
   JSONObject event=new JSONObject(data);
   String type=event.optString("type");
   switch(type){
    case "response.output_text.delta":
     String delta=event.optString("delta","");
     if(!delta.isEmpty()){
      if(event.optInt("output_index",-1)<0||event.optInt("content_index",-1)<0)unindexedText=true;
      textStreams.add(partKey(event));listener.text(delta);
     }
     break;
    case "response.output_text.annotation.added":
     annotation(event.optJSONObject("annotation"));break;
    case "response.output_item.added":
     JSONObject started=event.optJSONObject("item");
     if(started!=null){
      switch(started.optString("type")){
       case "web_search_call":listener.status("Searching the web…");break;
       case "code_interpreter_call":listener.status("Running code on Grok…");break;
       case "custom_tool_call":
        if(started.optString("name").startsWith("x_"))listener.status("Searching X…");
        break;
       case "image_generation_call":listener.status("Generating image…");break;
       default:break;
      }
     }
     break;
    case "response.image_generation_call.in_progress":
    case "response.image_generation_call.generating":
     if(imagesEnabled)listener.status("Generating image…");break;
    case "response.output_item.done":
     item(event.optJSONObject("item"),event.optInt("output_index",-1),false);break;
    case "response.completed":
     JSONObject finalResponse=event.optJSONObject("response");
     if(finalResponse==null||!"completed".equals(finalResponse.optString("status","completed")))
      throw new IOException("Grok response was not completed.");
     response(finalResponse);completed=true;break;
    case "response.incomplete":
     response(event.optJSONObject("response"));
     throw new IOException("Grok returned a partial answer. Check the output limit.");
    case "response.failed":
    case "error":
     // Provider error payloads can contain a user's prompt/files. Do not surface raw details.
     throw new IOException("Grok could not complete the response.");
    default:break;
   }
  }
 }

 @Override public byte[] speak(ApiHttp http,String key,String text)throws Exception{
  if(text.isEmpty()||text.length()>60000)throw new IOException("Grok speech requires 1–60,000 characters.");
  return http.postBytes(BASE+"/tts",ApiHttp.bearer(key),new JSONObject()
    .put("text",text).put("voice_id","eve").put("language","auto"),"audio/mpeg",MAX_FILE_BYTES);
 }
 @Override public String speechMime(){return "audio/mpeg";}
 @Override public String speechExtension(){return ".mp3";}
 @Override public String transcribe(ApiHttp http,String key,Attachment audio)throws Exception{
  if(audio.bytes.length==0||audio.bytes.length>MAX_FILE_BYTES)throw new IOException("Audio is empty or exceeds the Grok client size limit.");
  // ApiHttp writes all text parameters first, then the file, as the Grok STT API requires.
  Map<String,String> fields=new LinkedHashMap<>();
  fields.put("model","grok-voice-transcribe-2.0");
  JSONObject result=http.multipart(BASE+"/stt",ApiHttp.bearer(key),fields,"file",audio);
  if(!result.has("text"))throw new IOException("Grok did not return transcription text.");
  return result.getString("text");
 }
}
