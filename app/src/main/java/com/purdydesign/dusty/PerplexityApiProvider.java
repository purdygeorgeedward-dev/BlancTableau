package com.purdydesign.dusty;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Hosted Perplexity Agent API. No browser, connector, or custom-function access. */
final class PerplexityApiProvider implements ApiProvider {
 private static final String BASE="https://api.perplexity.ai/v1";
 private static final int MAX_FILE_BYTES=16*1024*1024, MAX_ATTACH_BYTES=16*1024*1024;
 private static final int MAX_ARTIFACTS=4, MAX_SOURCES=250;
 @Override public String id(){return "perplexity";}
 @Override public String label(){return "Perplexity";}
 @Override public String disclosure(){return "Your messages and selected files go to Perplexity and its selected model provider, using your own API balance. Optional code execution can access the internet and use paid tools; when enabled, the request is stored to retrieve generated files. Other chat requests ask for store:false, which does not guarantee zero retention. Attachments are current-turn only; reattach as needed.";}
 @Override public String defaultModel(){return "openai/gpt-6-luna";}
 @Override public String keyHelpUrl(){return "https://console.perplexity.ai/project/keys";}
 @Override public Set<String> allowedHosts(){return Collections.singleton("api.perplexity.ai");}
 @Override public EnumSet<Capability> capabilities(){
  return EnumSet.of(Capability.WEB_SEARCH,Capability.URL_CONTEXT,Capability.CODE,Capability.FILE_INPUT);
 }
 @Override public List<String> models(ApiHttp http,String key)throws Exception{
  JSONArray data=http.getJson(BASE+"/models",ApiHttp.bearer(key)).getJSONArray("data");
  SortedSet<String> rows=new TreeSet<>();
  for(int i=0;i<data.length();i++){
   JSONObject model=data.optJSONObject(i);
   if(model==null)continue;
   String id=model.optString("id","");
   if(validModel(id))rows.add(id);
  }
  return new ArrayList<>(rows);
 }
 private static boolean validModel(String model){
  return model!=null && model.length()<=200 && model.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.:-]+");
 }
 private static JSONObject obj(String key,Object value)throws JSONException{return new JSONObject().put(key,value);}
 static JSONObject payload(Request request)throws Exception{
  if(!validModel(request.model))throw new IOException("Choose a Perplexity API model from the provider/model list.");
  JSONArray input=new JSONArray();
  for(int i=0;i<request.messages.size();i++){
   Message message=request.messages.get(i);
   JSONObject turn=new JSONObject().put("type","message").put("role",message.role);
   if(i==request.messages.size()-1 && !request.attachments.isEmpty()){
    if(request.attachments.size()>30)throw new IOException("A maximum of 30 attachment parts is supported.");
    JSONArray content=new JSONArray().put(obj("type","input_text").put("text",message.text));
    long total=0;
    for(Attachment file:request.attachments){
     total+=file.bytes.length;
     if(file.bytes.length==0 || total>MAX_ATTACH_BYTES)throw new IOException("Attachments exceed the 16 MiB combined app limit or are empty.");
     content.put(inputPart(file));
    }
    turn.put("content",content);
   }else turn.put("content",message.text);
   input.put(turn);
  }
  JSONArray tools=new JSONArray();
  if(request.enabled.contains(Capability.WEB_SEARCH))
   tools.put(obj("type","web_search").put("search_type","fast"));
  if(request.enabled.contains(Capability.URL_CONTEXT))
   tools.put(obj("type","fetch_url"));
  boolean code=request.enabled.contains(Capability.CODE);
  if(code)tools.put(obj("type","sandbox"));
  JSONObject payload=new JSONObject().put("model",request.model).put("input",input)
    .put("stream",true).put("max_output_tokens",Math.max(1,request.maxOutputTokens))
    .put("store",code).put("max_steps",code?10:(tools.length()>0?5:1));
  if(tools.length()>0)payload.put("tools",tools);
  if(!request.safetyId.isEmpty() && request.safetyId.length()<=64)payload.put("safety_identifier",request.safetyId);
  return payload;
 }
 static JSONObject inputPart(Attachment file)throws Exception{
  String mime=file.mime.toLowerCase(Locale.ROOT);
  String filename=safeName(file.filename);
  String lower=filename.toLowerCase(Locale.ROOT);
  if(Arrays.asList("image/png","image/jpeg","image/webp","image/gif").contains(mime)){
   String b64=Base64.getEncoder().encodeToString(file.bytes);
   return obj("type","input_image").put("image_url","data:"+mime+";base64,"+b64);
  }
  String extension;
  switch(mime){
   case "application/pdf": extension=".pdf";break;
   case "application/msword": extension=".doc";break;
   case "application/vnd.openxmlformats-officedocument.wordprocessingml.document": extension=".docx";break;
   case "text/plain": extension=".txt";break;
   case "application/rtf":case "text/rtf": extension=".rtf";break;
   case "application/octet-stream":
    if(lower.endsWith(".pdf"))extension=".pdf";
    else if(lower.endsWith(".docx"))extension=".docx";
    else if(lower.endsWith(".doc"))extension=".doc";
    else if(lower.endsWith(".txt"))extension=".txt";
    else if(lower.endsWith(".rtf"))extension=".rtf";
    else throw new IOException("Perplexity accepts PDF, DOC, DOCX, TXT, RTF, PNG, JPEG, WEBP and GIF; check selected model.");
    break;
   default:throw new IOException("Perplexity accepts PDF, DOC, DOCX, TXT, RTF, PNG, JPEG, WEBP and GIF; check selected model.");
  }
  if(!lower.endsWith(extension)){
   if(filename.indexOf('.')>=0)throw new IOException("Attachment extension and media type do not match.");
   filename=filename+extension;
  }
  if(filename.getBytes(StandardCharsets.UTF_8).length>255)throw new IOException("Attachment filename is too long.");
  return obj("type","input_file").put("filename",filename).put("file_data",Base64.getEncoder().encodeToString(file.bytes));
 }
 private static String safeName(String file){
  // Never permit directories, control characters, or filenames that represent paths.
  String filename=file.replace('\\','/');
  filename=filename.substring(filename.lastIndexOf('/')+1).replaceAll("[\\p{Cc}\\p{Cf}]","_").trim();
  if(filename.isEmpty()||filename.equals(".")||filename.equals(".."))return "document";
  return filename;
 }
 static boolean safeCitation(String raw){
  if(raw==null||raw.length()>4096)return false;
  try{
   URI uri=new URI(raw);
   return ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))
    && uri.getHost()!=null && uri.getUserInfo()==null && (uri.getPort()==-1||uri.getPort()==443||uri.getPort()==80);
  }catch(Exception ignored){return false;}
 }
 @Override public void stream(ApiHttp http,String key,Request request,Listener listener)throws Exception{
  Map<String,String> headers=ApiHttp.bearer(key);
  Stream state=new Stream(listener);
  if(request.enabled.contains(Capability.CODE))listener.status("Using optional cloud sandbox; additional charges may apply.");
  http.streamJson(BASE+"/agent",headers,payload(request),state::consume);
  if(!state.complete)throw new IOException("Perplexity stream ended before a completed response.");
  state.deliverSources();
  if(state.sharedFile && request.enabled.contains(Capability.CODE)){
   try{downloadFiles(http,headers,state.responseId,listener);}
   catch(Exception e){listener.status("Response completed, but some generated files could not be downloaded.");}
  }
  JSONObject usage=state.usage;
  if(usage!=null){
   JSONObject cost=usage.optJSONObject("cost");
   if(cost!=null && "USD".equals(cost.optString("currency")) && cost.has("total_cost")){
    double total=cost.optDouble("total_cost",Double.NaN);
    if(Double.isFinite(total)&&total>=0)listener.status(String.format(Locale.US,"API-reported cost: $%.5f",total));
   }
  }
  listener.completed();
 }
 private static boolean safeId(String id){
  return id!=null && id.length()>0 && id.length()<=200 && id.matches("[A-Za-z0-9_-]+");
 }
 private static void downloadFiles(ApiHttp http,Map<String,String> headers,String responseId,Listener listener)throws Exception{
  if(!safeId(responseId))throw new IOException("Invalid response identifier.");
  String root=BASE+"/agent/"+responseId+"/files";
  JSONArray data=http.getJson(root,headers).getJSONArray("data");
  long available=MAX_FILE_BYTES;
  int downloaded=0;
  boolean skipped=false;
  for(int i=0;i<data.length();i++){
   JSONObject file=data.optJSONObject(i);
   if(file==null){skipped=true;continue;}
   String fileId=file.optString("id"), filename=safeName(file.optString("filename","generated-file"));
   long length=file.optLong("bytes",-1);
   if(!safeId(fileId) || filename.getBytes(StandardCharsets.UTF_8).length>255 ||
      length<0 || length>available || downloaded>=MAX_ARTIFACTS){skipped=true;continue;}
   byte[] bytes=http.getBytes(root+"/"+fileId+"/content",headers,"application/octet-stream",(int)available);
   available-=bytes.length;
   if(bytes.length!=length){skipped=true;continue;}
   listener.artifact(filename,mime(filename),bytes);
   downloaded++;
  }
  if(skipped)listener.status("Some generated files exceeded the app limits or did not match their metadata.");
 }
 private static String mime(String filename){
  String lower=filename.toLowerCase(Locale.ROOT);
  if(lower.endsWith(".csv"))return "text/csv";
  if(lower.endsWith(".txt")||lower.endsWith(".md"))return "text/plain";
  if(lower.endsWith(".json"))return "application/json";
  if(lower.endsWith(".pdf"))return "application/pdf";
  if(lower.endsWith(".png"))return "image/png";
  if(lower.endsWith(".jpg")||lower.endsWith(".jpeg"))return "image/jpeg";
  if(lower.endsWith(".docx"))return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  return "application/octet-stream";
 }
 static final class Stream {
  private final Listener listener;
  private final Set<String> sources=new LinkedHashSet<>();
  private final Map<String,String[]> citations=new LinkedHashMap<>();
  private boolean gotDelta, complete, sharedFile;
  private String responseId="";
  private JSONObject usage;
  Stream(Listener listener){this.listener=listener;}
  void consume(String raw)throws Exception{
   if(raw.equals("[DONE]")||raw.trim().isEmpty()||complete)return;
   JSONObject event=new JSONObject(raw);
   String t=event.optString("type");
   switch(t){
    case "response.output_text.delta":
     String delta=event.optString("delta","");
     if(!delta.isEmpty()){gotDelta=true;listener.text(delta);}
     break;
    case "response.reasoning.search_results":
     readSources(event.optJSONArray("results"),true);break;
    case "response.reasoning.fetch_url_results":
     readSources(event.optJSONArray("contents"),false);break;
    case "response.output_text.annotation.added":
     annotation(event.optJSONObject("annotation"));break;
    case "response.output_item.done":
     item(event.optJSONObject("item"),false);break;
    case "response.completed":
     JSONObject response=event.optJSONObject("response");
     if(response==null||!"completed".equals(response.optString("status","completed")))throw new IOException("Perplexity returned an incomplete response.");
     responseId=response.optString("id","");
     usage=response.optJSONObject("usage");
     JSONArray output=response.optJSONArray("output");
     if(output!=null)for(int i=0;i<output.length();i++)item(output.optJSONObject(i),!gotDelta);
     complete=true;break;
    case "response.incomplete":throw new IOException("Perplexity response incomplete; check token budget and tool limits.");
    case "response.failed": case "response.cancelled": case "error":
     throw new IOException("Perplexity could not complete the response. Check model, tools, credits and quota.");
    default:break;
   }
  }
  private void item(JSONObject item,boolean fallback){
   if(item==null)return;
   switch(item.optString("type")){
    case "search_results":readSources(item.optJSONArray("results"),true);break;
    case "fetch_url_results":readSources(item.optJSONArray("contents"),false);break;
    case "share_file":sharedFile=true;break;
    case "message":
     if(!"assistant".equals(item.optString("role")))break;
     JSONArray content=item.optJSONArray("content");
     if(content!=null)for(int j=0;j<content.length();j++){
      JSONObject part=content.optJSONObject(j);
      if(part==null||!"output_text".equals(part.optString("type")))continue;
      if(fallback){String value=part.optString("text","");if(!value.isEmpty())listener.text(value);}
      JSONArray annotations=part.optJSONArray("annotations");
      if(annotations!=null)for(int k=0;k<annotations.length();k++)annotation(annotations.optJSONObject(k));
     }
     break;
    default:break;
   }
  }
  private void annotation(JSONObject annotation){
   if(annotation==null||!"url_citation".equals(annotation.optString("type")))return;
   addSource(annotation.optString("title"),annotation.optString("url"),"");
  }
  private void readSources(JSONArray list,boolean numbered){
   if(list==null)return;
   for(int i=0;i<list.length();i++){
    JSONObject entry=list.optJSONObject(i);
    if(entry==null)continue;
    int id=numbered?entry.optInt("id",-1):-1;
    if(!numbered && entry.optString("snippet").contains("no_result_returned"))continue;
    addSource(entry.optString("title"),entry.optString("url"),id>0?String.valueOf(id):"");
   }
  }
  private void addSource(String title,String url,String id){
   if(!safeCitation(url))return;
   String key=id.isEmpty()?url:id+"|"+url;
   if(sources.size()>=MAX_SOURCES||!sources.add(key))return;
   String label=title.trim();
   if(label.isEmpty())label=url;
   if(label.length()>512)label=label.substring(0,512);
   citations.put(key,new String[]{(id.isEmpty()?"":"["+id+"] ")+label,url});
  }
  void deliverSources(){
   // Prefer the numbered sources. Unnumbered citations/fetched URLs already
   // present among numbered sources are redundant.
   HashSet<String> numberedUrls=new HashSet<>();
   for(Map.Entry<String,String[]> entry:citations.entrySet())if(!entry.getKey().equals(entry.getValue()[1]))numberedUrls.add(entry.getValue()[1]);
   for(Map.Entry<String,String[]> entry:citations.entrySet()){
    String[] c=entry.getValue();
    if(entry.getKey().equals(c[1])&&numberedUrls.contains(c[1]))continue;
    listener.citation(c[0],c[1]);
   }
  }
 }
}
