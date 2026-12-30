package com.purdydesign.dusty;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Deterministic contract test; never makes a real/paid request. */
public final class GeminiApiProviderTest {
 static int assertions=0;
 static void check(boolean ok,String name){assertions++;if(!ok)throw new AssertionError(name);}
 interface Action {void run()throws Exception;}
 static void reject(Action work,String name)throws Exception{
  boolean denied=false;try{work.run();}catch(IOException|IllegalArgumentException expected){denied=true;}
  check(denied,name);
 }
 static final String ENDPOINT="https://generativelanguage.googleapis.com/v1beta/interactions";
 static final GeminiApiProvider provider=new GeminiApiProvider();
 static final String KEY="fixture-only-not-a-real-key";
 static final byte[] fixtureImage={ (byte)0x89,80,78,71,13,10,26,10 };
 static final byte[] fixtureAudio={82,73,70,70,0,0,0,0,87,65,86,69};
 static final class Mock extends ApiHttp {
  int requests=0,pages=0; JSONObject payload; String fixture=""; JSONObject response;
  Mock(){super(provider.allowedHosts());}
  void verify(String endpoint,Map<String,String> headers)throws Exception{
   requests++;
   check(ApiHttp.validatedUrl(endpoint,provider.allowedHosts()).getHost().equals("generativelanguage.googleapis.com"),"provider host");
   check(!endpoint.contains(KEY)&&!endpoint.contains("key="),"credentials not in request URL");
   check(KEY.equals(headers.get("x-goog-api-key"))&&!headers.containsKey("Authorization"),"Google header key");
   check("2026-05-20".equals(headers.get("Api-Revision")),"pinned API revision");
  }
  @Override JSONObject getJson(String endpoint,Map<String,String> headers)throws Exception{
   verify(endpoint,headers);
   check(endpoint.contains("/v1beta/models?pageSize=100"),"list models endpoint");
   if(pages++==0)return new JSONObject("{\"models\":[{\"name\":\"models/gemini-4-carbon\"},{\"name\":\"models/gemini-nano-banana-2.1\"},{\"name\":\"models/gemma-4-31b-it\"}],\"nextPageToken\":\"abc+/=\"}");
   check(endpoint.endsWith("pageToken=abc%2B%2F%3D"),"page token encoded");
   return new JSONObject("{\"models\":[{\"name\":\"models/gemini-helium\"},{\"name\":\"models/gemini-4-carbon\"}]}");
  }
  @Override void streamJson(String endpoint,Map<String,String> headers,JSONObject p,Event events)throws Exception{
   verify(endpoint,headers);check(ENDPOINT.equals(endpoint),"stream endpoint");payload=p;
   parseSse(new ByteArrayInputStream(fixture.getBytes(StandardCharsets.UTF_8)),events);
  }
  @Override JSONObject postJson(String endpoint,Map<String,String> headers,JSONObject p)throws Exception{
   verify(endpoint,headers);check(ENDPOINT.equals(endpoint),"unary endpoint");payload=p;return response;
  }
 }
 static final class Listener implements ApiProvider.Listener{
  final StringBuilder text=new StringBuilder();
  final List<String> statuses=new ArrayList<>(),links=new ArrayList<>(),names=new ArrayList<>();
  final List<byte[]> data=new ArrayList<>();int completed=0;
  public void text(String chunk){text.append(chunk);}
  public void status(String s){statuses.add(s);}
  public void citation(String label,String url){links.add(label+"|"+url);}
  public void artifact(String filename,String mime,byte[] bytes){names.add(filename+"|"+mime);data.add(bytes);}
  public void completed(){completed++;}
 }
 static ApiProvider.Request req(EnumSet<ApiProvider.Capability> enabled,ApiProvider.Attachment... attachment){
  return new ApiProvider.Request("gemini-helium",Arrays.asList(
    new ApiProvider.Message("user","First"),new ApiProvider.Message("assistant","Answer"),
    new ApiProvider.Message("user","Please analyze.")),Arrays.asList(attachment),enabled,"pww-id",4096);
 }
 static String event(String type,String fields){
  return "event: "+type+"\r\ndata: {\"event_type\":\""+type+"\""+(fields.isEmpty()?"":","+fields)+"}\r\n\r\n";
 }
 static String start(int index,String type){return event("step.start","\"index\":"+index+",\"step\":{\"type\":\""+type+"\"}");}
 static String delta(int index,String json){return event("step.delta","\"index\":"+index+",\"delta\":"+json);}
 static String done(){return event("interaction.completed","\"interaction\":{\"id\":\"v1_fixture\",\"status\":\"completed\"}");}
 static JSONObject unary(String kind,String value,String mime)throws Exception{
  JSONObject block=new JSONObject().put("type",kind);
  if(kind.equals("text"))block.put("text",value);else block.put("data",value).put("mime_type",mime);
  return new JSONObject().put("status","completed").put("steps",new JSONArray().put(
     new JSONObject().put("type","model_output").put("content",new JSONArray().put(block))));
 }
 public static void main(String[] ignored)throws Exception{
  check(provider.id().equals("gemini"),"provider identity");
  check(!provider.capabilities().contains(ApiProvider.Capability.WEB_SEARCH),"Google Search withheld");
  check(provider.disclosure().contains("18+")&&provider.disclosure().contains("professional")&&provider.disclosure().contains("unpaid"),"provider disclosure");
  Mock mock=new Mock();
  check(provider.models(mock,KEY).equals(Arrays.asList("gemini-helium","gemini-4-carbon")),"model whitelist and pagination");
  EnumSet<ApiProvider.Capability> tools=EnumSet.of(ApiProvider.Capability.CODE,ApiProvider.Capability.URL_CONTEXT);
  ApiProvider.Attachment pdf=new ApiProvider.Attachment("a.pdf","application/pdf",new byte[]{1,2,3});
  ApiProvider.Attachment audio=new ApiProvider.Attachment("a.m4a","audio/mp4",new byte[]{4,5,6});
  ApiProvider.Attachment txt=new ApiProvider.Attachment("note.txt","text/plain","line one".getBytes(StandardCharsets.UTF_8));
  Listener listener=new Listener();
  mock.fixture=event("interaction.created","\"interaction\":{\"id\":\"v1_fixture\",\"status\":\"in_progress\"}")
    +start(0,"thought")+delta(0,"{\"type\":\"thought_signature\",\"signature\":\"never-render\"}")
    +delta(0,"{\"type\":\"text\",\"text\":\"never-render\"}")
    +start(1,"code_execution_call")+delta(1,"{\"type\":\"code_execution_call\",\"arguments\":{\"code\":\"print(2+2)\",\"language\":\"python\"}}")
    +start(2,"code_execution_result")+delta(2,"{\"type\":\"code_execution_result\",\"result\":\"4\",\"is_error\":false}")
    +start(3,"url_context_call")+start(4,"url_context_result")
    +delta(4,"{\"type\":\"url_context_result\",\"result\":[{\"url\":\"https://example.com\",\"status\":\"success\"}]}")
    +start(5,"model_output")+delta(5,"{\"type\":\"text\",\"text\":\"Four\"}")
    +delta(5,"{\"type\":\"text\",\"text\":\" total.\"}")
    +delta(5,"{\"type\":\"text_annotation_delta\",\"annotations\":[{\"type\":\"url_citation\",\"title\":\"Example\",\"url\":\"https://example.com\"},{\"type\":\"url_citation\",\"url\":\"https://example.com\"},{\"type\":\"url_citation\",\"url\":\"javascript:alert(1)\"}]}")
    +done();
  provider.stream(mock,KEY,req(tools,pdf,audio,txt),listener);
  JSONObject p=mock.payload;
  check(p.getString("model").equals("gemini-helium"),"chat model");
  check(p.getBoolean("stream")&&!p.getBoolean("store"),"streaming stateless");
  JSONArray history=p.getJSONArray("input");
  check(history.length()==3&&history.getJSONObject(1).getString("type").equals("model_output"),"ordered typed history");
  JSONArray last=history.getJSONObject(2).getJSONArray("content");
  check(last.length()==4&&last.getJSONObject(1).getString("type").equals("document")&&last.getJSONObject(1).getString("data").equals("AQID"),"inline PDF payload");
  check(last.getJSONObject(2).getString("mime_type").equals("audio/m4a"),"Android audio MIME normalization");
  check(last.getJSONObject(3).getString("text").contains("line one"),"UTF-8 text inline");
  check(p.getJSONArray("tools").getJSONObject(0).getString("type").equals("code_execution"),"server code");
  check(p.getJSONArray("tools").getJSONObject(1).getString("type").equals("url_context"),"URL context");
  check(!p.toString().contains("google_search"),"no hidden Google Search");
  check(p.getJSONObject("generation_config").getInt("max_output_tokens")==4096,"budget");
  check(listener.text.toString().equals("Four total."),"streamed model text only");
  check(listener.statuses.size()==5,"tool statuses");
  check(listener.links.equals(Collections.singletonList("Example|https://example.com")),"valid deduplicated citations only");
  check(listener.completed==1,"single completion");

  // Explicit image mode routes just the current prompt and optional image references.
  mock.fixture=start(0,"model_output")+delta(0,new JSONObject().put("type","image")
    .put("mime_type","image/png").put("data",Base64.getEncoder().encodeToString(fixtureImage)).toString())+done();
  Listener imageListener=new Listener();
  provider.stream(mock,KEY,req(EnumSet.of(ApiProvider.Capability.IMAGE_GENERATION),new ApiProvider.Attachment("ref.png","image/png",fixtureImage)),imageListener);
  check(mock.payload.getString("model").equals("gemini-nano-banana-2.1"),"dedicated image model");
  check(mock.payload.getJSONArray("input").length()==1&&!mock.payload.has("tools"),"image current turn only and no hidden tools");
  check(mock.payload.getJSONArray("response_format").getJSONObject(1).getString("image_size").equals("1K"),"explicit image size");
  check(imageListener.names.equals(Collections.singletonList("Gemini-image-1.png|image/png"))&&Arrays.equals(imageListener.data.get(0),fixtureImage),"decoded image artifact");
  check(imageListener.completed==1,"image completed");

  mock.response=unary("audio",Base64.getEncoder().encodeToString(fixtureAudio),"audio/wav");
  check(Arrays.equals(provider.speak(mock,KEY,"Speak this."),fixtureAudio),"TTS WAV");
  check(mock.payload.getString("model").equals("gemini-3.8-flash-lite-tts")&&!mock.payload.getBoolean("store")&&!mock.payload.getBoolean("stream"),"TTS payload");
  check(mock.payload.getJSONObject("response_format").getString("mime_type").equals("audio/wav"),"TTS wanted WAV");
  mock.response=unary("text","Hello there",null);
  check(provider.transcribe(mock,KEY,audio).equals("Hello there"),"transcription result");
  check(mock.payload.getString("model").equals("gemini-transcribe-1")&&mock.payload.getJSONObject("generation_config").getJSONObject("transcription_config").getString("mode").equals("verbatim"),"ASR config");

  int previous=mock.requests;
  reject(()->provider.stream(mock,KEY,req(EnumSet.of(ApiProvider.Capability.WEB_SEARCH)),new Listener()),"reject Google Search");
  reject(()->provider.stream(mock,KEY,req(EnumSet.of(ApiProvider.Capability.CODE,ApiProvider.Capability.IMAGE_GENERATION)),new Listener()),"image/code unsupported combination");
  reject(()->provider.stream(mock,KEY,req(EnumSet.of(ApiProvider.Capability.IMAGE_GENERATION),pdf),new Listener()),"image/non-image unsupported combination");
  reject(()->provider.stream(mock,KEY,req(EnumSet.noneOf(ApiProvider.Capability.class),new ApiProvider.Attachment("x.bin","application/octet-stream",new byte[]{1})),new Listener()),"unsupported mime");
  reject(()->provider.stream(mock,KEY,req(EnumSet.noneOf(ApiProvider.Capability.class),new ApiProvider.Attachment("x.pdf","application/pdf",new byte[12*1024*1024+1])),new Listener()),"size cap");
  reject(()->provider.transcribe(mock,KEY,pdf),"non-audio not sent to ASR");
  reject(()->provider.models(mock,"fake\nInjected: header"),"reject header injection");
  check(previous==mock.requests,"invalid requests make no network call");
  mock.fixture=start(0,"model_output")+delta(0,"{\"type\":\"text\",\"text\":\"Partial\"}");
  Listener truncated=new Listener();
  reject(()->provider.stream(mock,KEY,req(EnumSet.noneOf(ApiProvider.Capability.class)),truncated),"truncate incomplete stream");
  check(truncated.completed==0,"truncation cannot complete");
  mock.fixture=event("error","\"error\":{\"message\":\"fixture private prompt\",\"code\":\"gateway_timeout\"}");
  try{provider.stream(mock,KEY,req(EnumSet.noneOf(ApiProvider.Capability.class)),new Listener());throw new AssertionError("expected error");}
  catch(IOException e){check(!e.getMessage().contains("fixture private prompt"),"provider error body not exposed");}
  mock.fixture=done();
  reject(()->provider.stream(mock,KEY,req(EnumSet.noneOf(ApiProvider.Capability.class)),new Listener()),"empty output cannot complete");
  System.out.println("Passed "+assertions+" Gemini API adapter checks (mock transport; no API usage).");
 }
}
