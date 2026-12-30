package com.purdydesign.dusty;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

public final class OpenAiProviderTest {
 static int checked;
 static void check(boolean okay,String message){checked++;if(!okay)throw new AssertionError(message);}
 static void rejects(Throwing test,String label)throws Exception{boolean rejected=false;try{test.run();}catch(Exception e){rejected=true;}check(rejected,label);}
 interface Throwing{void run()throws Exception;}
 static final String KEY="fixture-key-not-real";
 static final OpenAiProvider provider=new OpenAiProvider();
 static final ApiProvider.Message USER=new ApiProvider.Message("user","Check data");
 static final ApiProvider.Request request=new ApiProvider.Request(provider.defaultModel(),
   Arrays.asList(new ApiProvider.Message("user","Hi"),new ApiProvider.Message("assistant","Hello"),USER),
   Arrays.asList(new ApiProvider.Attachment("sample.txt","text/plain","fixture".getBytes(StandardCharsets.UTF_8)),
     new ApiProvider.Attachment("sample.png","image/png",new byte[]{1,2,3})),
   EnumSet.of(ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.CODE,ApiProvider.Capability.IMAGE_GENERATION),
   "stable-opaque-id",2048);
 static class Captured implements ApiProvider.Listener{
  StringBuilder text=new StringBuilder();List<String> urls=new ArrayList<>(),files=new ArrayList<>(),statuses=new ArrayList<>();
  int complete;
  public void text(String s){text.append(s);}
  public void status(String s){statuses.add(s);}
  public void citation(String label,String url){urls.add(url);}
  public void artifact(String name,String mime,byte[] bytes){files.add(name+"|"+mime+"|"+bytes.length);}
  public void completed(){complete++;}
 }
 static final class FakeHttp extends ApiHttp{
  int calls; boolean fail,interrupt,failArtifact;
  FakeHttp(){super(provider.allowedHosts());}
  @Override JSONObject getJson(String endpoint,Map<String,String> headers)throws Exception{
   check(endpoint.equals("https://api.openai.com/v1/models"),"model endpoint");
   check(headers.get("Authorization").equals("Bearer "+KEY),"model auth header");
   return new JSONObject("{\"data\":[{\"id\":\"gpt-6-luna\"},{\"id\":\"gpt-6.3-astra\"},{\"id\":\"gpt-image-2\"}]}");
  }
  @Override void streamJson(String endpoint,Map<String,String> headers,JSONObject body,Event events)throws Exception{
   check(endpoint.equals("https://api.openai.com/v1/responses"),"response endpoint");
   check(headers.get("Authorization").equals("Bearer "+KEY),"response auth");
   check(!body.toString().contains(KEY),"key not in request JSON");
   calls++;events.accept("{\"type\":\"response.web_search_call.in_progress\"}");
   events.accept("{\"type\":\"response.output_text.delta\",\"delta\":\"First \"}");
   events.accept("{\"type\":\"response.output_text.delta\",\"delta\":\"response\"}");
   events.accept("{\"type\":\"response.output_text.annotation.added\",\"annotation\":{\"type\":\"url_citation\",\"title\":\"Fixture\",\"url\":\"https://example.com\"}}");
   if(fail){events.accept("{\"type\":\"response.failed\"}");return;}
   if(interrupt)return;
   JSONObject citation=new JSONObject().put("type","url_citation").put("url","https://example.com");
   JSONObject file=new JSONObject().put("type","container_file_citation").put("container_id","cntr_fixture").put("file_id","cfile_fixture").put("filename","report.csv");
   JSONObject malformed=new JSONObject().put("type","container_file_citation").put("container_id","cntr_../../evil").put("file_id","cfile_bad").put("filename","bad");
   JSONObject message=new JSONObject().put("type","message").put("content",new JSONArray().put(new JSONObject().put("type","output_text").put("text","First response").put("annotations",new JSONArray().put(citation).put(file).put(malformed))));
   JSONObject image=new JSONObject().put("id","ig_fixture").put("type","image_generation_call").put("result","AQID");
   events.accept(new JSONObject().put("type","response.completed").put("response",new JSONObject().put("status","completed").put("output",new JSONArray().put(message).put(image))).toString());
  }
  @Override byte[] getBytes(String endpoint,Map<String,String> headers,String accept,int cap)throws Exception{
   check(endpoint.equals("https://api.openai.com/v1/containers/cntr_fixture/files/cfile_fixture/content"),"safe file download");
   check(headers.get("Authorization").equals("Bearer "+KEY),"download auth");
   if(failArtifact)throw new IOException("mock error");
   return new byte[]{1,2,3,4};
  }
  @Override JSONObject multipart(String endpoint,Map<String,String> headers,Map<String,String> fields,String field,ApiProvider.Attachment audio)throws Exception{
   check(endpoint.equals("https://api.openai.com/v1/audio/transcriptions"),"transcribe endpoint");
   check(headers.get("Authorization").equals("Bearer "+KEY),"transcribe auth");
   check("gpt-transcribe".equals(fields.get("model"))&&"file".equals(field)&&audio.bytes.length==3,"transcribe form");
   return new JSONObject().put("text","Mock transcript");
  }
 }
 public static void main(String[] argv)throws Exception{
  JSONObject body=provider.buildRequest(request);
  check("gpt-6-luna".equals(body.getString("model")),"economical model");
  check(body.getBoolean("stream")&&!body.getBoolean("store"),"stream and no server response storage");
  check(body.getInt("max_output_tokens")==2048,"limit");
  check(body.getInt("max_tool_calls")==3,"tool cap");
  check(body.getString("safety_identifier").equals("stable-opaque-id"),"opaque identifier");
  check(body.getJSONArray("tools").length()==3,"tool selection");
  JSONArray input=body.getJSONArray("input");
  check(input.length()==3,"history replay");
  check("Hello".equals(input.getJSONObject(1).getString("content")),"assistant history message");
  JSONArray content=input.getJSONObject(2).getJSONArray("content");
  check(content.length()==3,"text and files");
  check("data:text/plain;base64,Zml4dHVyZQ==".equals(content.getJSONObject(1).getString("file_data")),"document content");
  check("input_image".equals(content.getJSONObject(2).getString("type")),"image input");
  check("low".equals(body.getJSONObject("reasoning").getString("effort")),"default efficient effort");
  JSONObject plain=provider.buildRequest(new ApiProvider.Request(provider.defaultModel(),Collections.singletonList(USER),Collections.emptyList(),EnumSet.noneOf(ApiProvider.Capability.class),"opaque",1000));
  check(!plain.has("tools")&&!plain.has("max_tool_calls"),"all optional tools off by default");
  FakeHttp http=new FakeHttp();Captured capture=new Captured();
  provider.stream(http,KEY,request,capture);
  check(capture.text.toString().equals("First response"),"streamed text no duplication");
  check(capture.urls.size()==1,"deduplicated linked citation");
  check(capture.files.size()==2,"decoded image and downloaded code output");
  check(capture.complete==1,"completion verified");
  check(capture.statuses.size()>=1,"status events");
  check(http.calls==1,"no extra request");
  check(provider.models(http,KEY).equals(Arrays.asList("gpt-6-luna","gpt-6.3-astra")),"filtered model picker");
  check(provider.transcribe(http,KEY,new ApiProvider.Attachment("voice.wav","audio/wav",new byte[]{1,2,3})).equals("Mock transcript"),"transcription");
  final FakeHttp failing=new FakeHttp();failing.fail=true;Captured fc=new Captured();rejects(()->provider.stream(failing,KEY,request,fc),"failed response");check(fc.complete==0,"failed not complete");
  final FakeHttp interrupted=new FakeHttp();interrupted.interrupt=true;Captured ic=new Captured();rejects(()->provider.stream(interrupted,KEY,request,ic),"interrupted response");check(ic.complete==0,"interruption not complete");
  Set<String> hosts=provider.allowedHosts();
  check(ApiHttp.validatedUrl("https://api.openai.com/v1/models",hosts).getHost().equals("api.openai.com"),"allowed TLS host");
  for(String bad:new String[]{"http://api.openai.com/v1/models","https://api.openai.com.evil/v1","https://evil/api.openai.com","https://api.openai.com@evil/v1","https://evil@api.openai.com/v1","https://api.openai.com:444/v1","https://api.openai.com/v1#fragment","file:///etc/passwd","https://api.openai.com/v1/models?key=secret","https://api.openai.com/v1/models?a=b&api_key=secret"})rejects(()->ApiHttp.validatedUrl(bad,hosts),"reject "+bad);
  List<String> frames=new ArrayList<>();
  ApiHttp.parseSse(new ByteArrayInputStream(":comment\r\nevent:delta\r\ndata: one\r\ndata: two\r\n\r\ndata: end\n\n".getBytes(StandardCharsets.UTF_8)),frames::add);
  check(frames.equals(Arrays.asList("one\ntwo","end")),"SSE multiline/CRLF");
  rejects(()->ApiHttp.readBounded(new ByteArrayInputStream(new byte[9]),8),"bounded data");
  check(ApiProviders.find("openai") instanceof OpenAiProvider&&ApiProviders.find("bad")==null,"internal provider routing");
  System.out.println("OpenAI API mock and transport: "+checked+" checks passed (no external network)");
 }
}
