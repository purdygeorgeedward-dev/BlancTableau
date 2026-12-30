package com.purdydesign.dusty;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

public final class GrokApiProviderTest {
 static int checks;
 static void check(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
 static class Capture implements ApiProvider.Listener {
  final StringBuilder answer=new StringBuilder();
  final List<String> citations=new ArrayList<>(), statuses=new ArrayList<>(), artifacts=new ArrayList<>();
  int done;
  public void text(String text){answer.append(text);}
  public void status(String status){statuses.add(status);}
  public void citation(String label,String url){citations.add(url);}
  public void artifact(String name,String mime,byte[] bytes){
   check(name.equals("grok-image-1.jpg")&&mime.equals("image/jpeg"),"Image filename and mime");
   check(Arrays.equals(bytes,new byte[]{(byte)255,(byte)216,(byte)255,(byte)217}),"Image bytes are decoded byte-exactly");
   artifacts.add(name);
  }
  public void completed(){done++;}
 }
 static class FakeHttp extends ApiHttp {
  JSONObject body; String events; int uploads, stts, speaks, streams, modelLists;
  FakeHttp(Set<String> hosts){super(hosts);}
  private void endpoint(String url,Map<String,String> headers,String path)throws Exception{
   check(validatedUrl(url,Collections.singleton("api.grok.com")).toString().equals("https://api.grok.com/v1/"+path),"Exact official Grok endpoint");
   check(headers.size()==1&&"Bearer fixture-key".equals(headers.get("Authorization")),"Scoped Bearer key");
   check(!url.contains("fixture-key"),"No credential in URL");
  }
  @Override JSONObject getJson(String url,Map<String,String> headers)throws Exception{
   endpoint(url,headers,"language-models");modelLists++;
   return new JSONObject("{\"models\":[{\"id\":\"grok-4.7\",\"aliases\":[\"grok-4.7\",\"latest\",\"bad/path\"]},{\"id\":\"grok-4.3\"}]}");
  }
  @Override JSONObject multipart(String url,Map<String,String> headers,Map<String,String> fields,String field,ApiProvider.Attachment a)throws Exception{
   check("file".equals(field),"multipart file field");
   if(url.endsWith("/stt")){
    endpoint(url,headers,"stt");stts++;
    check("grok-voice-transcribe-2.0".equals(fields.get("model")),"Documented transcription model");
    check(a.mime.equals("audio/mpeg"),"Audio received");
    return new JSONObject().put("text","Dictated text");
   }
   endpoint(url,headers,"files");uploads++;
   check("assistants".equals(fields.get("purpose"))&&"86400".equals(fields.get("expires_after")),"Private document expires after a day");
   check(fields.keySet().iterator().next().equals("expires_after"),"Expiry precedes multipart file");
   check("sample.txt".equals(a.filename)&&new String(a.bytes,StandardCharsets.UTF_8).equals("private file"),"Exact selected file");
   return new JSONObject().put("id","file_fixture");
  }
  @Override void streamJson(String url,Map<String,String> headers,JSONObject payload,Event callback)throws Exception{
   endpoint(url,headers,"responses");streams++;body=payload;
   parseSse(new ByteArrayInputStream(events.getBytes(StandardCharsets.UTF_8)),callback);
  }
  @Override byte[] postBytes(String url,Map<String,String> headers,JSONObject payload,String accept,int cap)throws Exception{
   endpoint(url,headers,"tts");speaks++;
   check("eve".equals(payload.getString("voice_id"))&&"auto".equals(payload.getString("language"))&&"Answer".equals(payload.getString("text")),"Official speech parameters");
   check(accept.equals("audio/mpeg")&&cap>0,"Bounded MP3 response");
   return new byte[]{1,2,3};
  }
 }
 static String event(String obj){return "data: "+obj+"\r\n\r\n";}
 static String fixtures(){
  String item="{\"type\":\"image_generation_call\",\"id\":\"ig_fixture\",\"status\":\"completed\",\"result\":\"/9j/2Q==\"}";
  String annotation="{\"type\":\"url_citation\",\"title\":\"1\",\"url\":\"https://example.com/source\"}";
  String second="{\"type\":\"url_citation\",\"title\":\"2\",\"url\":\"https://x.com/i/status/123\"}";
  String rejected="{\"type\":\"url_citation\",\"title\":\"malicious\",\"url\":\"javascript:alert(1)\"}";
  String content="{\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"Live result.\",\"annotations\":["+annotation+","+second+","+rejected+"]}]}";
  return ": keepalive\r\n\r\n"+event("{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"web_search_call\"}}")+
   event("{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"custom_tool_call\",\"name\":\"x_keyword_search\"}}")+
   event("{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"code_interpreter_call\"}}")+
   event("{\"type\":\"response.output_text.delta\",\"output_index\":0,\"content_index\":0,\"delta\":\"Live \"}")+
   event("{\"type\":\"response.output_text.delta\",\"output_index\":0,\"content_index\":0,\"delta\":\"result.\"}")+
   event("{\"type\":\"response.output_text.annotation.added\",\"annotation\":"+annotation+"}")+
   event("{\"type\":\"response.output_item.done\",\"output_index\":0,\"item\":"+content+"}")+
   event("{\"type\":\"response.image_generation_call.generating\"}")+
   event("{\"type\":\"response.output_item.done\",\"output_index\":1,\"item\":"+item+"}")+
   event("{\"type\":\"response.completed\",\"response\":{\"status\":\"completed\",\"output\":["+content+","+item+"],\"citations\":[\"https://example.com/source\"]}}")+
   event("[DONE]");
 }
 static ApiProvider.Request req(EnumSet<ApiProvider.Capability> tools,List<ApiProvider.Attachment> files){
  return new ApiProvider.Request("grok-4.7",Arrays.asList(new ApiProvider.Message("user","First"),new ApiProvider.Message("assistant","Prior response"),new ApiProvider.Message("user","Find the answer")),files,tools,"fixture-safety-id",4096);
 }
 static Set<String> toolTypes(JSONObject body)throws Exception{
  Set<String> types=new HashSet<>();
  JSONArray tools=body.optJSONArray("tools");
  if(tools!=null)for(int i=0;i<tools.length();i++)types.add(tools.getJSONObject(i).getString("type"));
  return types;
 }
 public static void main(String[] args)throws Exception{
  GrokApiProvider grok=new GrokApiProvider();FakeHttp http=new FakeHttp(grok.allowedHosts());Capture listener=new Capture();
  check(grok.id().equals("grok")&&grok.defaultModel().equals("grok-4.7"),"Provider identity");
  check(grok.capabilities().containsAll(EnumSet.of(ApiProvider.Capability.X_SEARCH,ApiProvider.Capability.IMAGE_GENERATION,ApiProvider.Capability.SPEECH,ApiProvider.Capability.TRANSCRIPTION)),"Features declared");
  check(grok.models(http,"fixture-key").equals(Arrays.asList("grok-4.7","latest","grok-4.3")),"Model discovery deduplicates IDs and aliases");
  http.events=fixtures();
  EnumSet<ApiProvider.Capability> active=EnumSet.of(ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.X_SEARCH,ApiProvider.Capability.CODE,ApiProvider.Capability.IMAGE_GENERATION);
  List<ApiProvider.Attachment> files=Arrays.asList(new ApiProvider.Attachment("sample.txt","text/plain","private file".getBytes(StandardCharsets.UTF_8)),new ApiProvider.Attachment("picture.png","image/png",new byte[]{1,2}));
  grok.stream(http,"fixture-key",req(active,files),listener);
  check(http.body.getBoolean("stream")&&!http.body.getBoolean("store"),"Streaming and no stored responses");
  check(http.body.getInt("max_output_tokens")==4096,"Output limit");
  check(http.body.getString("model").equals("grok-4.7"),"Typed model");
  check(!http.body.toString().contains("fixture-key"),"No key in request payload");
  check(toolTypes(http.body).equals(new HashSet<>(Arrays.asList("web_search","x_search","code_interpreter","image_generation"))),"All requested and only requested tools");
  check(http.body.getJSONArray("include").getString(0).equals("no_inline_citations"),"Separate citations UI");
  JSONArray messages=http.body.getJSONArray("input");check(messages.length()==3&&messages.getJSONObject(1).getString("role").equals("assistant"),"Conversation history");
  JSONArray parts=messages.getJSONObject(2).getJSONArray("content");
  check(parts.length()==3&&parts.getJSONObject(0).getString("text").equals("Find the answer"),"Prompt with chosen files");
  check(parts.getJSONObject(1).getString("type").equals("input_file")&&parts.getJSONObject(1).getString("file_id").equals("file_fixture"),"Uploaded document referenced");
  check(parts.getJSONObject(2).getString("type").equals("input_image")&&parts.getJSONObject(2).getString("image_url").equals("data:image/png;base64,AQI="),"Image encoded inline");
  check(http.uploads==1&&http.streams==1,"Exactly one document upload and chat request");
  check(listener.answer.toString().equals("Live result."),"Text never repeats on final envelope");
  check(listener.citations.equals(Arrays.asList("https://example.com/source","https://x.com/i/status/123")),"Citations deduplicated and unsafe link rejected");
  check(listener.artifacts.size()==1&&listener.done==1,"One image and completion");
  check(listener.statuses.size()>=5,"Tool and upload progress");
  Capture plain=new Capture();http.events=fixtures();grok.stream(http,"fixture-key",req(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),plain);
  check(toolTypes(http.body).isEmpty(),"Default chat does not enable paid tools");
  check(plain.artifacts.isEmpty(),"Unsolicited image never delivered");
  Capture search=new Capture();JSONObject searchBody=grok.payload(http,"fixture-key",req(EnumSet.of(ApiProvider.Capability.X_SEARCH),Collections.emptyList()),search);
  check(toolTypes(searchBody).equals(Collections.singleton("x_search")),"X search independently selectable");
  Capture fallback=new Capture();
  http.events=event("{\"type\":\"response.completed\",\"response\":{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Final only\"}]}]}}");
  grok.stream(http,"fixture-key",req(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),fallback);
  check(fallback.answer.toString().equals("Final only")&&fallback.done==1,"Final-only output fallback");
  Capture incomplete=new Capture();
  http.events=event("{\"type\":\"response.output_text.delta\",\"delta\":\"partial\"}");
  try{grok.stream(http,"fixture-key",req(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),incomplete);throw new AssertionError("Truncated stream accepted");}
  catch(IOException e){check(incomplete.done==0&&incomplete.answer.toString().equals("partial"),"Truncated stream never reported complete");}
  http.events=event("{\"type\":\"response.failed\",\"error\":{\"message\":\"secret prompt\"}}");
  try{grok.stream(http,"fixture-key",req(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),new Capture());throw new AssertionError("Failed stream accepted");}
  catch(IOException e){check(!e.toString().contains("secret prompt"),"Raw error sanitized");}
  check(Arrays.equals(grok.speak(http,"fixture-key","Answer"),new byte[]{1,2,3}),"Speech bytes returned");
  check("audio/mpeg".equals(grok.speechMime())&&".mp3".equals(grok.speechExtension()),"MP3 metadata");
  check("Dictated text".equals(grok.transcribe(http,"fixture-key",new ApiProvider.Attachment("voice.mp3","audio/mpeg",new byte[]{4}))),"Transcription result");
  int before=http.uploads;
  try{grok.payload(http,"fixture-key",req(active,Arrays.asList(files.get(0),new ApiProvider.Attachment("bad.svg","image/svg+xml",new byte[]{1}))),new Capture());throw new AssertionError("Unsupported image accepted");}
  catch(IOException e){check(http.uploads==before,"All attachments validated before any upload");}
  System.out.println("Grok API provider: "+checks+" mock checks passed.");
 }
}
