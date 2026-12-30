package com.purdydesign.dusty;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Google's documented Interactions API. Credentials never enter a URL or WebView. */
final class GeminiApiProvider implements ApiProvider {
 private static final String BASE="https://generativelanguage.googleapis.com";
 private static final String ENDPOINT=BASE+"/v1beta/interactions";
 private static final String DEFAULT_MODEL="gemini-helium";
 private static final String IMAGE_MODEL="gemini-nano-banana-2.1";
 private static final String SPEECH_MODEL="gemini-3.8-flash-lite-tts";
 private static final String TRANSCRIBE_MODEL="gemini-transcribe-1";
 private static final int INLINE_CAP=12*1024*1024, ARTIFACT_CAP=20*1024*1024;
 // Only stable, documented text-output models for which this adapter's tools are supported.
 private static final List<String> CHAT_MODELS=Collections.unmodifiableList(Arrays.asList(
   DEFAULT_MODEL,"gemini-4-neon","gemini-4-carbon","gemini-4-hydrogen","gemini-3.8-flash",
   "gemini-3.6-flash","gemini-3.5-flash-lite"));
 private static final Set<String> IMAGES=immutableSet("image/png","image/jpeg","image/webp","image/bmp","image/gif","image/heic","image/heif","image/tiff");
 private static final Set<String> AUDIO=immutableSet("audio/wav","audio/mp3","audio/aiff","audio/aac","audio/ogg",
   "audio/flac","audio/mpeg","audio/m4a","audio/l16","audio/opus","audio/alaw","audio/mulaw","audio/webm");
 private static final Set<String> VIDEO=immutableSet("video/mp4","video/mpeg","video/mpg","video/mov","video/avi",
   "video/x-flv","video/webm","video/wmv","video/3gpp","video/jpeg2000");
 private static final Set<String> DOCS=immutableSet("application/pdf","text/csv",
   "application/vnd.openxmlformats-officedocument.presentationml.presentation",
   "application/vnd.ms-powerpoint","application/vnd.oasis.opendocument.presentation",
   "application/vnd.openxmlformats-officedocument.wordprocessingml.document","application/msword",
   "application/vnd.openxmlformats-officedocument.wordprocessingml.template","application/vnd.oasis.opendocument.text",
   "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/vnd.ms-excel",
   "application/vnd.oasis.opendocument.spreadsheet");
 private static final Set<String> TEXTS=immutableSet("text/plain","text/markdown","text/html","text/css",
   "text/xml","application/xml","application/json","text/javascript","application/javascript","text/rtf");
 private static Set<String> immutableSet(String... values){return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));}
 public String id(){return "gemini";}
 public String label(){return "Gemini";}
 public String defaultModel(){return DEFAULT_MODEL;}
 public String keyHelpUrl(){return "https://aistudio.google.com/apikey";}
 public Set<String> allowedHosts(){return Collections.singleton("generativelanguage.googleapis.com");}
 public String disclosure(){
  return "Gemini API is for professional or business development use by adults age 18+ in supported regions. "
    +"Use paid service in the EEA, Switzerland and UK. Your API key is billed separately from Gemini web. "
    +"Your prompts and chosen files go directly to Google. Free-tier inputs and outputs may be human-reviewed and used to improve services; do not submit sensitive, confidential or personal information on unpaid service. "
    +"Google terms: https://aistudio.google.com/docs/terms";
 }
 public EnumSet<Capability> capabilities(){
  // Google Search and Maps grounding are deliberately not offered until their display and retention requirements can be met.
  return EnumSet.of(Capability.URL_CONTEXT,Capability.CODE,Capability.IMAGE_GENERATION,Capability.FILE_INPUT,Capability.SPEECH,Capability.TRANSCRIPTION);
 }
 private static Map<String,String> headers(String key) {
  if(key==null||key.trim().isEmpty()||key.indexOf('\r')>=0||key.indexOf('\n')>=0)throw new IllegalArgumentException("Enter a valid Gemini API key.");
  Map<String,String> h=new LinkedHashMap<>();
  h.put("x-goog-api-key",key);
  h.put("Api-Revision","2026-05-20");
  return h;
 }
 public List<String> models(ApiHttp http,String key)throws Exception{
  Set<String> available=new HashSet<>(), tokens=new HashSet<>();
  String token="";
  Map<String,String> h=headers(key);
  for(int page=0;page<10;page++){
   String url=BASE+"/v1beta/models?pageSize=100";
   if(!token.isEmpty())url+="&pageToken="+URLEncoder.encode(token,"UTF-8");
   JSONObject response=http.getJson(url,h);
   JSONArray entries=response.optJSONArray("models");
   if(entries!=null)for(int i=0;i<entries.length();i++){
    JSONObject model=entries.optJSONObject(i);if(model==null)continue;
    String name=model.optString("name");
    if(name.startsWith("models/"))name=name.substring(7);
    if(CHAT_MODELS.contains(name))available.add(name);
   }
   token=response.optString("nextPageToken");
   if(token.isEmpty())break;
   if(!tokens.add(token))throw new IOException("Gemini returned a repeated model page.");
   if(page==9)throw new IOException("Gemini model list exceeds page limit.");
  }
  List<String> result=new ArrayList<>();
  for(String model:CHAT_MODELS)if(available.contains(model))result.add(model);
  if(result.isEmpty())throw new IOException("No supported Gemini chat models available for this key.");
  return result;
 }
 private static JSONObject text(String value)throws JSONException{
  return new JSONObject().put("type","text").put("text",value);
 }
 private static String normalizeMime(String raw) {
  String mime=raw.split(";",2)[0].toLowerCase(Locale.ROOT).trim();
  switch(mime){
   case "audio/mp4": return "audio/m4a";
   case "audio/x-wav": return "audio/wav";
   case "audio/x-m4a": return "audio/m4a";
   case "video/quicktime": return "video/mov";
   default:return mime;
  }
 }
 private static JSONObject file(Attachment a,boolean imagesOnly)throws Exception {
  if(a.bytes.length==0||a.bytes.length>INLINE_CAP)throw new IOException("Gemini attachment is empty or exceeds the inline file limit.");
  String mime=normalizeMime(a.mime);
  String type=IMAGES.contains(mime)?"image":AUDIO.contains(mime)?"audio":VIDEO.contains(mime)?"video":
    DOCS.contains(mime)?"document":TEXTS.contains(mime)?"text":null;
  if(type==null)throw new IOException("Gemini does not support this attachment format. Choose a supported image, document, text, audio or video file.");
  if(imagesOnly&&!"image".equals(type))throw new IOException("Image generation accepts image attachments only.");
  if("text".equals(type)){
   String decoded;
   try {
    decoded=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(a.bytes)).toString();
   }catch(java.nio.charset.CharacterCodingException e){throw new IOException("Choose a UTF-8 text attachment.");}
   return text("Attached text file: "+a.filename.replaceAll("[\\r\\n]"," ")+"\n"+decoded);
  }
  return new JSONObject().put("type",type).put("mime_type",mime)
      .put("data",Base64.getEncoder().encodeToString(a.bytes));
 }
 private static JSONArray requestInput(Request request,boolean image)throws Exception{
  long bytes=0;
  for(Attachment attachment:request.attachments){
   bytes+=attachment.bytes.length;
   if(bytes>INLINE_CAP)throw new IOException("Gemini attachment total exceeds 12 MiB. Select smaller files.");
   String mime=normalizeMime(attachment.mime);
   if(!image&&request.model.startsWith("gemini-3.")&&DOCS.contains(mime)
       &&!mime.equals("application/pdf")&&!mime.equals("text/csv"))
    throw new IOException("Choose Gemini Helium or a Gemini 4 model for Office and OpenDocument files.");
  }
  JSONArray input=new JSONArray();
  for(int i=image?request.messages.size()-1:0;i<request.messages.size();i++){
   Message message=request.messages.get(i);
   JSONArray content=new JSONArray();
   if(!message.text.isEmpty())content.put(text(message.text));
   if(i==request.messages.size()-1)for(Attachment attachment:request.attachments)
    content.put(file(attachment,image));
   if(content.length()==0)content.put(text(" "));
   input.put(new JSONObject().put("type","user".equals(message.role)?"user_input":"model_output").put("content",content));
  }
  return input;
 }
 static JSONObject payload(Request request)throws Exception{
  if(!CHAT_MODELS.contains(request.model))throw new IOException("Choose a supported Gemini chat model from the model list.");
  // A separate explicit generation toggle intentionally invokes the dedicated image model.
  if(request.enabled.contains(Capability.WEB_SEARCH)||request.enabled.contains(Capability.X_SEARCH))
   throw new IOException("Google Search grounding is unavailable until PWW meets its display and retention requirements.");
  boolean image=request.enabled.contains(Capability.IMAGE_GENERATION);
  if(image&&(request.enabled.contains(Capability.CODE)||request.enabled.contains(Capability.URL_CONTEXT)))
   throw new IOException("Turn off code execution and URL context when generating images.");
  JSONObject p=new JSONObject().put("model",image?IMAGE_MODEL:request.model)
    .put("input",requestInput(request,image)).put("stream",true).put("store",false);
  JSONObject config=new JSONObject();
  if(!image){
   config.put("max_output_tokens",Math.max(1,Math.min(32768,request.maxOutputTokens)));
   JSONArray tools=new JSONArray();
   if(request.enabled.contains(Capability.CODE))tools.put(new JSONObject().put("type","code_execution"));
   if(request.enabled.contains(Capability.URL_CONTEXT))tools.put(new JSONObject().put("type","url_context"));
   if(tools.length()>0)p.put("tools",tools);
  }else{
   p.put("response_format",new JSONArray().put(new JSONObject().put("type","text"))
     .put(new JSONObject().put("type","image").put("image_size","1K")));
  }
  if(config.length()>0)p.put("generation_config",config);
  return p;
 }
 public void stream(ApiHttp http,String key,Request request,Listener listener)throws Exception{
  JSONObject p=payload(request);
  if(request.enabled.contains(Capability.IMAGE_GENERATION))listener.status("Generating image with Gemini Nano Banana 2.1…");
  Stream state=new Stream(listener);
  http.streamJson(ENDPOINT,headers(key),p,state::event);
  state.finish();
 }
 /** Parser trusts neither model content nor error messages to control the native client. */
 private static final class Stream{
  final Listener listener;
  final Set<String> citations=new LinkedHashSet<>();
  final Map<Integer,String> steps=new HashMap<>();
  int images=0;
  long artifactBytes=0;
  boolean terminal=false,hasOutput=false;
  Stream(Listener listener){this.listener=listener;}
  void event(String raw)throws Exception{
   if(terminal)return;
   JSONObject event;
   try{event=new JSONObject(raw);}catch(JSONException e){throw new IOException("Invalid Gemini stream event.");}
   String type=event.optString("event_type");
   if("error".equals(type))throw new IOException("Gemini reported an error. Check model, quota and selected tools.");
   if("interaction.completed".equals(type)){
    JSONObject interaction=event.optJSONObject("interaction");
    if(interaction==null||!"completed".equals(interaction.optString("status")))
     throw new IOException("Gemini did not complete the interaction.");
    terminal=true;return;
   }
   int index=event.optInt("index",-1);
   if("step.start".equals(type)){
    JSONObject step=event.optJSONObject("step");
    if(step!=null&&index>=0){
     if(steps.size()>=10000&&!steps.containsKey(index))throw new IOException("Gemini stream exceeds step limit.");
     String s=step.optString("type");steps.put(index,s);
     switch(s){
      case "code_execution_call":listener.status("Running code in Gemini's sandbox…");break;
      case "url_context_call":listener.status("Reading requested public URLs…");break;
      case "thought":listener.status("Thinking…");break;
      default:break;
     }
    }
    return;
   }
   if(!"step.delta".equals(type))return;
   JSONObject delta=event.optJSONObject("delta");if(delta==null)return;
   String kind=delta.optString("type"),step=steps.get(index);
   if("model_output".equals(step)){
    if("text".equals(kind)){
     String content=delta.optString("text");
     if(!content.isEmpty()){hasOutput=true;listener.text(content);}
    }else if("text_annotation_delta".equals(kind))readCitations(delta.optJSONArray("annotations"));
    else if("image".equals(kind)){
     String mime=delta.optString("mime_type"), encoded=delta.optString("data");
     if(!mime.equals("image/png")&&!mime.equals("image/jpeg")&&!mime.equals("image/webp"))throw new IOException("Unsupported Gemini image format.");
     byte[] data=decodeBounded(encoded,ARTIFACT_CAP-(int)artifactBytes);
     if(!imageMagic(data,mime))throw new IOException("Gemini returned an invalid image file.");
     artifactBytes+=data.length;hasOutput=true;
     String ext=mime.equals("image/png")?".png":mime.equals("image/jpeg")?".jpg":".webp";
     listener.artifact("Gemini-image-"+(++images)+ext,mime,data);
    }
   }else if("code_execution_result".equals(kind))listener.status(delta.optBoolean("is_error")?"Gemini code execution reported an error":"Gemini code execution completed");
   else if("url_context_result".equals(kind)){
    JSONArray result=delta.optJSONArray("result");int count=0;
    if(result!=null)for(int i=0;i<result.length();i++){
     JSONObject r=result.optJSONObject(i);if(r!=null&&"success".equals(r.optString("status")))count++;
    }
    listener.status("Gemini read "+count+" URL"+(count==1?"":"s"));
   }
  }
  void readCitations(JSONArray items){
   if(items==null)return;
   for(int i=0;i<items.length();i++){
    JSONObject citation=items.optJSONObject(i);
    if(citation==null||!"url_citation".equals(citation.optString("type")))continue;
    String url=citation.optString("url"),label=citation.optString("title");
    if(validLink(url)&&citations.add(url))listener.citation(label.isEmpty()?url:label,url);
   }
  }
  void finish()throws IOException{
   if(!terminal)throw new IOException("Gemini stream ended before completion.");
   if(!hasOutput)throw new IOException("Gemini completed without a displayable response.");
   listener.completed();
  }
 }
 private static boolean imageMagic(byte[] data,String mime){
  if(mime.equals("image/png"))return data.length>=8&&(data[0]&255)==137&&data[1]==80&&data[2]==78&&data[3]==71&&data[4]==13&&data[5]==10&&data[6]==26&&data[7]==10;
  if(mime.equals("image/jpeg"))return data.length>=3&&(data[0]&255)==255&&(data[1]&255)==216&&(data[2]&255)==255;
  return data.length>=12&&data[0]=='R'&&data[1]=='I'&&data[2]=='F'&&data[3]=='F'&&data[8]=='W'&&data[9]=='E'&&data[10]=='B'&&data[11]=='P';
 }
 private static boolean validLink(String url){
  try{
   URI uri=new URI(url);
   return "https".equalsIgnoreCase(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null;
  }catch(Exception e){return false;}
 }
 private static byte[] decodeBounded(String encoded,int limit)throws IOException{
  if(encoded.isEmpty()||limit<1||encoded.length()>((long)limit+2)/3*4)throw new IOException("Gemini artifact is empty or exceeds size limit.");
  try{
   byte[] b=Base64.getDecoder().decode(encoded);
   if(b.length==0||b.length>limit)throw new IOException("Gemini artifact is empty or exceeds size limit.");
   return b;
  }catch(IllegalArgumentException e){throw new IOException("Invalid Gemini artifact encoding.");}
 }
 private static JSONArray modelContents(JSONObject response)throws IOException{
  if(!"completed".equals(response.optString("status")))throw new IOException("Gemini did not complete the request.");
  JSONArray contents=new JSONArray(),steps=response.optJSONArray("steps");
  if(steps!=null)for(int i=0;i<steps.length();i++){
   JSONObject step=steps.optJSONObject(i);
   if(step!=null&&"model_output".equals(step.optString("type"))){
    JSONArray parts=step.optJSONArray("content");
    if(parts!=null)for(int j=0;j<parts.length();j++){JSONObject part=parts.optJSONObject(j);if(part!=null)contents.put(part);}
   }
  }
  return contents;
 }
 public byte[] speak(ApiHttp http,String key,String message)throws Exception{
  if(message==null||message.trim().isEmpty()||message.length()>16000)throw new IOException("Choose up to 16,000 characters to read aloud.");
  JSONArray content=new JSONArray().put(text(message));
  JSONObject p=new JSONObject().put("model",SPEECH_MODEL).put("input",content).put("store",false)
    .put("response_format",new JSONObject().put("type","audio").put("mime_type","audio/wav"))
    // Unary audio requests return a complete WAV; request a prebuilt voice from the documented speech guide.
    .put("generation_config",new JSONObject().put("speech_config",new JSONArray().put(new JSONObject().put("voice","Kore"))))
    .put("stream",false);
  JSONArray parts=modelContents(http.postJson(ENDPOINT,headers(key),p));
  for(int i=0;i<parts.length();i++){
   JSONObject part=parts.optJSONObject(i);
   if(part!=null&&"audio".equals(part.optString("type"))){
    if(!"audio/wav".equals(part.optString("mime_type")))throw new IOException("Gemini did not return WAV audio.");
    byte[] data=decodeBounded(part.optString("data"),ARTIFACT_CAP);
    if(data.length<12||data[0]!='R'||data[1]!='I'||data[2]!='F'||data[3]!='F'||data[8]!='W'||data[9]!='A'||data[10]!='V'||data[11]!='E')
     throw new IOException("Gemini returned an invalid WAV file.");
    return data;
   }
  }
  throw new IOException("Gemini did not return audio.");
 }
 public String transcribe(ApiHttp http,String key,Attachment audio)throws Exception{
  JSONObject part=file(audio,false);
  if(!"audio".equals(part.optString("type")))throw new IOException("Select a supported audio recording.");
  JSONObject p=new JSONObject().put("model",TRANSCRIBE_MODEL).put("input",new JSONArray().put(part))
    .put("generation_config",new JSONObject().put("transcription_config",new JSONObject().put("mode","verbatim")))
    .put("store",false).put("stream",false);
  JSONArray contents=modelContents(http.postJson(ENDPOINT,headers(key),p));
  StringBuilder out=new StringBuilder();
  for(int i=0;i<contents.length();i++){
   JSONObject block=contents.optJSONObject(i);
   if(block!=null&&"text".equals(block.optString("type")))out.append(block.optString("text"));
  }
  if(out.length()==0)throw new IOException("Gemini did not return a transcription.");
  return out.toString();
 }
}
