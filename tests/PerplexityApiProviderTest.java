package com.purdydesign.dusty;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** No network or API key required: exercises the same stream entry point as the Android UI. */
public final class PerplexityApiProviderTest {
 static int checks;
 static void check(boolean value,String msg){checks++;if(!value)throw new AssertionError(msg);}
 static void eq(Object expected,Object actual,String msg){check(Objects.equals(expected,actual),msg+": "+expected+" != "+actual);}
 public static void main(String[] args)throws Exception{
  PerplexityApiProvider p=new PerplexityApiProvider();
  eq("openai/gpt-6-luna",p.defaultModel(),"default model");
  eq(Collections.singleton("api.perplexity.ai"),p.allowedHosts(),"host allowlist");
  eq(EnumSet.of(ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.URL_CONTEXT,ApiProvider.Capability.CODE,ApiProvider.Capability.FILE_INPUT),p.capabilities(),"capabilities");
  MockHttp http=new MockHttp();
  eq(Arrays.asList("anthropic/claude-sonnet-5-6","openai/gpt-6-luna"),p.models(http,"fixture-key"),"model discovery");
  eq("https://api.perplexity.ai/v1/models",http.modelUrl,"model endpoint");
  eq("Bearer fixture-key",http.modelAuth,"auth header");
  List<ApiProvider.Message> messages=Arrays.asList(new ApiProvider.Message("user","Hello"),new ApiProvider.Message("assistant","Hi!"),new ApiProvider.Message("user","Search and make a CSV"));
  List<ApiProvider.Attachment> files=Arrays.asList(new ApiProvider.Attachment("spec.pdf","application/pdf",new byte[]{1,2,3}),new ApiProvider.Attachment("test.png","image/png",new byte[]{4,5,6}));
  ApiProvider.Request request=new ApiProvider.Request(p.defaultModel(),messages,files,EnumSet.of(ApiProvider.Capability.CODE,ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.URL_CONTEXT),"fixture-id",4096);
  JSONObject payload=PerplexityApiProvider.payload(request);
  eq(p.defaultModel(),payload.getString("model"),"selected model");
  check(payload.getBoolean("stream"),"stream");
  check(payload.getBoolean("store"),"code shared files are retrievable");
  eq(10,payload.getInt("max_steps"),"bounded code steps");
  eq(4096,payload.getInt("max_output_tokens"),"bounded token budget");
  eq("fixture-id",payload.getString("safety_identifier"),"safety id");
  eq(3,payload.getJSONArray("tools").length(),"three tools independently selected");
  eq("web_search",payload.getJSONArray("tools").getJSONObject(0).getString("type"),"search tool");
  eq("fast",payload.getJSONArray("tools").getJSONObject(0).getString("search_type"),"low cost search");
  eq("fetch_url",payload.getJSONArray("tools").getJSONObject(1).getString("type"),"fetch tool");
  eq("sandbox",payload.getJSONArray("tools").getJSONObject(2).getString("type"),"code tool");
  JSONArray replay=payload.getJSONArray("input");
  eq("Hi!",replay.getJSONObject(1).getString("content"),"assistant prior turn replayed");
  JSONArray content=replay.getJSONObject(2).getJSONArray("content");
  eq("input_file",content.getJSONObject(1).getString("type"),"document part");
  eq("AQID",content.getJSONObject(1).getString("file_data"),"file data");
  eq("spec.pdf",content.getJSONObject(1).getString("filename"),"document filename");
  eq("data:image/png;base64,BAUG",content.getJSONObject(2).getString("image_url"),"image data URI");
  ApiProvider.Request plain=new ApiProvider.Request(p.defaultModel(),messages,Collections.emptyList(),EnumSet.noneOf(ApiProvider.Capability.class),"",99);
  JSONObject noTools=PerplexityApiProvider.payload(plain);
  eq(1,noTools.getInt("max_steps"),"plain chat steps");
  check(!noTools.getBoolean("store"),"plain chat not stored for retrieval");
  check(!noTools.has("tools"),"no automatic billable tools");
  check(!noTools.has("safety_identifier"),"empty identifier omitted");
  check(PerplexityApiProvider.safeCitation("https://docs.example.org/research#part"),"URL citation safe");
  check(!PerplexityApiProvider.safeCitation("javascript:alert(1)"),"javascript rejected");
  check(!PerplexityApiProvider.safeCitation("https://name:secret@docs.example.org/"),"credential URL rejected");
  check(!PerplexityApiProvider.safeCitation("intent://example"),"intent rejected");
  try{
   PerplexityApiProvider.inputPart(new ApiProvider.Attachment("test.txt","application/pdf",new byte[]{1}));
   throw new AssertionError("extension mismatch accepted");
  }catch(IOException expected){checks++;}
  try{
   PerplexityApiProvider.inputPart(new ApiProvider.Attachment("test.zip","application/octet-stream",new byte[]{1}));
   throw new AssertionError("unsupported file accepted");
  }catch(IOException expected){checks++;}
  Listener response=new Listener();p.stream(http,"fixture-key",request,response);
  eq("https://api.perplexity.ai/v1/agent",http.streamUrl,"stream endpoint");
  eq("Bearer fixture-key",http.streamAuth,"stream auth");
  eq("Answer [1][web:2]",response.text.toString(),"stream deltas not duplicated");
  eq(Arrays.asList("[1] First|https://example.com/1","[2] Second|https://example.com/2","Read link|https://example.com/fetch"),response.citations,"all batches, final sources, dedup, URL checks");
  eq(1,response.complete,"completed callback exactly once");
  eq(1,response.artifacts,"downloaded one artifact");
  eq("report.csv",response.fileName,"artifact basename");
  eq("text/csv",response.mime,"artifact MIME");
  eq("x,y",new String(response.bytes,StandardCharsets.UTF_8),"artifact exact bytes");
  check(response.status.stream().anyMatch(s->s.contains("$0.00123")),"cost displayed");
  eq("https://api.perplexity.ai/v1/agent/resp_fixture/files/file-123/content",http.downloadUrl,"fixed host artifact endpoint");
  check(response.status.stream().anyMatch(s->s.contains("exceeded")),"oversize and path-injection artifacts skipped");
  Listener fallback=new Listener();http.events=Arrays.asList("{\"type\":\"response.completed\",\"response\":{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"Fallback complete\"}]}]}}");
  p.stream(http,"fixture-key",plain,fallback);
  eq("Fallback complete",fallback.text.toString(),"fallback output on no deltas");
  http.events=Arrays.asList("{\"type\":\"response.output_text.delta\",\"delta\":\"partial\"}");
  Listener partial=new Listener();
  try{p.stream(http,"fixture-key",plain,partial);throw new AssertionError("truncation returned success");}catch(IOException expected){checks++;}
  eq(0,partial.complete,"incomplete stream must not complete");
  http.events=Arrays.asList("{\"type\":\"response.failed\",\"response\":{\"error\":{\"message\":\"secret\"}}}");
  try{p.stream(http,"fixture-key",plain,new Listener());throw new AssertionError("provider error returned success");}catch(IOException expected){check(!expected.toString().contains("secret"),"provider body not exposed");}
  System.out.println("Perplexity API provider: "+checks+" checks passed.");
 }
 static class Listener implements ApiProvider.Listener{
  StringBuilder text=new StringBuilder();List<String> citations=new ArrayList<>(),status=new ArrayList<>();
  String mime,fileName;byte[] bytes;int complete,artifacts;
  public void text(String chunk){text.append(chunk);}
  public void status(String s){status.add(s);}
  public void citation(String label,String url){citations.add(label+"|"+url);}
  public void artifact(String f,String m,byte[] b){artifacts++;fileName=f;mime=m;bytes=b;}
  public void completed(){complete++;}
 }
 static class MockHttp extends ApiHttp {
  String modelUrl,modelAuth,streamUrl,streamAuth,downloadUrl;
  List<String> events=Arrays.asList(
   "{\"type\":\"response.created\",\"response\":{\"id\":\"resp_fixture\",\"status\":\"in_progress\"}}",
   "{\"type\":\"response.reasoning.search_results\",\"results\":[{\"id\":1,\"title\":\"First\",\"url\":\"https://example.com/1\"},{\"id\":3,\"title\":\"Unsafe\",\"url\":\"javascript:alert(1)\"}]}",
   "{\"type\":\"response.reasoning.search_results\",\"results\":[{\"id\":2,\"title\":\"Second\",\"url\":\"https://example.com/2\"}]}",
   "{\"type\":\"response.output_text.delta\",\"delta\":\"Answer [\"}",
   "{\"type\":\"response.output_text.delta\",\"delta\":\"1][web:2]\"}",
   "{\"type\":\"response.output_item.done\",\"item\":{\"type\":\"share_file\"}}",
   "{\"type\":\"response.completed\",\"response\":{\"id\":\"resp_fixture\",\"status\":\"completed\",\"usage\":{\"cost\":{\"currency\":\"USD\",\"total_cost\":0.00123}},\"output\":[{\"type\":\"search_results\",\"results\":[{\"id\":1,\"title\":\"First\",\"url\":\"https://example.com/1\"}]},{\"type\":\"fetch_url_results\",\"contents\":[{\"title\":\"Read link\",\"url\":\"https://example.com/fetch\"}]},{\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"Answer [1][web:2]\",\"annotations\":[{\"type\":\"url_citation\",\"title\":\"Repeat\",\"url\":\"https://example.com/1\"}]}]}]}}");
  MockHttp(){super(Collections.singleton("api.perplexity.ai"));}
  @Override JSONObject getJson(String url,Map<String,String> headers)throws Exception{
   if(url.endsWith("/models")){
    modelUrl=url;modelAuth=headers.get("Authorization");return new JSONObject("{\"data\":[{\"id\":\"openai/gpt-6-luna\"},{\"id\":\"anthropic/claude-sonnet-5-6\"},{\"id\":\"openai/gpt-6-luna\"},{\"id\":\"invalid\"}]}");
   }
   if(url.equals("https://api.perplexity.ai/v1/agent/resp_fixture/files"))return new JSONObject("{\"data\":[{\"id\":\"file-123\",\"filename\":\"../report.csv\",\"bytes\":3},{\"id\":\"../../malicious\",\"filename\":\"bad.csv\",\"bytes\":1},{\"id\":\"huge\",\"filename\":\"huge.csv\",\"bytes\":999999999}]}");
   throw new AssertionError("unexpected GET");
  }
  @Override void streamJson(String url,Map<String,String> headers,JSONObject payload,Event receiver)throws Exception{
   streamUrl=url;streamAuth=headers.get("Authorization");
   StringBuilder sse=new StringBuilder();
   for(String event:events)sse.append("event: fixture\ndata: ").append(event).append("\n\n");
   ApiHttp.parseSse(new ByteArrayInputStream(sse.toString().getBytes(StandardCharsets.UTF_8)),receiver);
  }
  @Override byte[] getBytes(String url,Map<String,String> headers,String accept,int cap){
   downloadUrl=url;
   return "x,y".getBytes(StandardCharsets.UTF_8);
  }
 }
}
