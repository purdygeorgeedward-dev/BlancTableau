package com.purdydesign.dusty;

import java.io.*;
import java.util.*;
import org.json.*;

final class OpenAiProvider implements ApiProvider {
 static final String API="https://api.openai.com/v1";
 public String id(){return "openai";}
 public String label(){return "ChatGPT";}
 public String defaultModel(){return "gpt-6-luna";}
 public String keyHelpUrl(){return "https://platform.openai.com/api-keys";}
 public String disclosure(){return "This is an independent API client, not your ChatGPT subscription. Your OpenAI API account is billed separately for tokens and any selected tools. GPT-6 Luna is the low-cost default; other models and tools may cost more. Messages and selected files go straight to OpenAI.";}
 public Set<String> allowedHosts(){return Collections.singleton("api.openai.com");}
 public EnumSet<Capability> capabilities(){return EnumSet.of(Capability.WEB_SEARCH,Capability.FILE_INPUT,Capability.CODE,Capability.IMAGE_GENERATION,Capability.TRANSCRIPTION);}
 public List<String> models(ApiHttp http,String key)throws Exception{
  JSONArray data=http.getJson(API+"/models",ApiHttp.bearer(key)).getJSONArray("data");
  TreeSet<String> ids=new TreeSet<>();
  for(int i=0;i<data.length();i++){String model=data.getJSONObject(i).optString("id");if(model.startsWith("gpt-")&&!model.matches(".*(image|realtime|audio|transcrib|tts|embedding).*"))ids.add(model);}
  return new ArrayList<>(ids);
 }
 JSONObject buildRequest(Request request)throws JSONException{
  JSONObject result=new JSONObject().put("model",request.model).put("stream",true).put("store",false)
   .put("max_output_tokens",request.maxOutputTokens).put("safety_identifier",request.safetyId);
  JSONArray messages=new JSONArray();
  for(int i=0;i<request.messages.size();i++){
   Message m=request.messages.get(i);
   if(i!=request.messages.size()-1){messages.put(new JSONObject().put("role",m.role).put("content",m.text));continue;}
   JSONArray content=new JSONArray().put(new JSONObject().put("type","input_text").put("text",m.text));
   if(i==request.messages.size()-1){
    for(Attachment a:request.attachments){
     String encoded="data:"+a.mime+";base64,"+Base64.getEncoder().encodeToString(a.bytes);
     if(a.mime.matches("image/(png|jpeg|webp|gif)"))content.put(new JSONObject().put("type","input_image").put("image_url",encoded));
     else content.put(new JSONObject().put("type","input_file").put("filename",a.filename).put("file_data",encoded));
    }
   }
   messages.put(new JSONObject().put("role",m.role).put("content",content));
  }
  result.put("input",messages);
  if("gpt-6-luna".equals(request.model))result.put("reasoning",new JSONObject().put("effort","low"));
  JSONArray tools=new JSONArray();
  if(request.enabled.contains(Capability.WEB_SEARCH))tools.put(new JSONObject().put("type","web_search"));
  if(request.enabled.contains(Capability.CODE))tools.put(new JSONObject().put("type","code_interpreter").put("container",new JSONObject().put("type","auto")));
  if(request.enabled.contains(Capability.IMAGE_GENERATION))tools.put(new JSONObject().put("type","image_generation").put("model","gpt-image-2.5-flare"));
  if(tools.length()>0)result.put("tools",tools).put("max_tool_calls",3);
  return result;
 }
 public void stream(ApiHttp http,String key,Request request,Listener listener)throws Exception{
  EventReader events=new EventReader(listener);
  http.streamJson(API+"/responses",ApiHttp.bearer(key),buildRequest(request),events::accept);
  if(events.response==null)throw new IOException("OpenAI stream interrupted before completion");
  JSONArray output=events.response.optJSONArray("output");
  if(output!=null)for(int i=0;i<output.length();i++)events.output(output.getJSONObject(i));
  for(JSONObject file:events.files.values()){
   String container=file.optString("container_id"),id=file.optString("file_id");
   if(!container.matches("cntr_[A-Za-z0-9_-]+")||!id.matches("cfile_[A-Za-z0-9_-]+"))continue;
   String name=file.optString("filename","generated-file");
   try{
    byte[] content=http.getBytes(API+"/containers/"+container+"/files/"+id+"/content",ApiHttp.bearer(key),"application/octet-stream",12*1024*1024);
    listener.artifact(name,mimeFor(name),content);
   }catch(Exception e){if(http.isCancelled())throw new IOException("Request cancelled");listener.status("Generated file could not be downloaded.");}
  }
  if(http.isCancelled())throw new IOException("Request cancelled");
  listener.completed();
 }
 static final class EventReader {
  final Listener listener;JSONObject response;boolean streamedText;
  final Map<String,JSONObject> files=new LinkedHashMap<>();
  final Set<String> citations=new HashSet<>(),images=new HashSet<>();
  EventReader(Listener listener){this.listener=listener;}
  void accept(String raw)throws Exception{
   if("[DONE]".equals(raw))return;
   JSONObject event=new JSONObject(raw);String type=event.optString("type");
   if("response.output_text.delta".equals(type)||"response.refusal.delta".equals(type)){
    String chunk=event.optString("delta");if(!chunk.isEmpty()){listener.text(chunk);streamedText=true;}
   }else if("response.output_text.annotation.added".equals(type)){
    JSONObject tag=event.optJSONObject("annotation");if(tag!=null)annotation(tag);
   }else if("response.completed".equals(type)){
    response=event.getJSONObject("response");
    if(!"completed".equals(response.optString("status","completed")))throw new IOException("OpenAI response did not complete");
   }else if("error".equals(type)||"response.failed".equals(type)||"response.incomplete".equals(type)){
    throw new IOException("OpenAI response "+("response.incomplete".equals(type)?"incomplete. Check output limit.":"failed. Check model, tools and billing."));
   }else if(type.startsWith("response.web_search_call."))listener.status("Searching the web…");
   else if(type.startsWith("response.code_interpreter_call."))listener.status("Running code on OpenAI…");
   else if(type.startsWith("response.image_generation_call."))listener.status("Generating an image…");
  }
  void output(JSONObject item)throws Exception{
   String type=item.optString("type");
   if("message".equals(type)){
    JSONArray content=item.optJSONArray("content");if(content==null)return;
    for(int i=0;i<content.length();i++){
     JSONObject part=content.getJSONObject(i);
     if(!streamedText&&("output_text".equals(part.optString("type"))||"refusal".equals(part.optString("type"))))listener.text(part.optString("text",part.optString("refusal")));
     JSONArray annotations=part.optJSONArray("annotations");
     if(annotations!=null)for(int j=0;j<annotations.length();j++)annotation(annotations.getJSONObject(j));
    }
   }else if("image_generation_call".equals(type)&&!item.optString("result").isEmpty()){
    String id=item.optString("id","image"+images.size());
    if(images.add(id)){
     String raw=item.getString("result");if(raw.length()>20*1024*1024){listener.status("Generated image exceeds the local size limit.");return;}
     byte[] bytes=Base64.getDecoder().decode(raw);
     String mime="image/png",ext=".png";
     if(bytes.length>=3&&(bytes[0]&255)==255&&(bytes[1]&255)==216){mime="image/jpeg";ext=".jpg";}
     else if(bytes.length>=12&&bytes[0]=='R'&&bytes[1]=='I'&&bytes[8]=='W'&&bytes[9]=='E'){mime="image/webp";ext=".webp";}
     listener.artifact("OpenAI-image-"+images.size()+ext,mime,bytes);
    }
   }
  }
  void annotation(JSONObject a){
   String type=a.optString("type");
   if("url_citation".equals(type)){
    String url=a.optString("url");if(!url.isEmpty()&&citations.add(url))listener.citation(a.optString("title",url),url);
   }else if("container_file_citation".equals(type))files.put(a.optString("container_id")+":"+a.optString("file_id"),a);
  }
 }
 public String transcribe(ApiHttp http,String key,Attachment audio)throws Exception{
  return http.multipart(API+"/audio/transcriptions",ApiHttp.bearer(key),Collections.singletonMap("model","gpt-transcribe"),"file",audio).getString("text");
 }
 private static String mimeFor(String name){
  String n=name.toLowerCase(Locale.ROOT);if(n.endsWith(".png"))return "image/png";if(n.endsWith(".jpg")||n.endsWith(".jpeg"))return "image/jpeg";
  if(n.endsWith(".webp"))return "image/webp";if(n.endsWith(".pdf"))return "application/pdf";if(n.endsWith(".csv"))return "text/csv";
  if(n.endsWith(".txt"))return "text/plain";if(n.endsWith(".zip"))return "application/zip";return "application/octet-stream";
 }
}
