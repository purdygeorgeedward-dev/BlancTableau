package com.purdydesign.dusty;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Real provider entry points with a fake network transport; no credentials or network calls. */
public class ClaudeApiProviderTest {
 private static int checks;
 private static void check(boolean pass,String label){checks++;if(!pass)throw new AssertionError(label);}
 private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
 private static JSONObject j(String s)throws JSONException{return new JSONObject(s);}
 private static String event(String kind,String data){return "event: "+kind+"\ndata: "+data+"\n\n";}
 private static final String START=event("message_start","{\"type\":\"message_start\",\"message\":{\"container\":{\"id\":\"container_12\"},\"usage\":{\"output_tokens\":1}}}");
 private static final String END=event("message_stop","{\"type\":\"message_stop\"}");
 private static String stop(String reason,int tokens){return event("message_delta","{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\""+reason+"\"},\"usage\":{\"output_tokens\":"+tokens+"}}")+END;}
 private static String block(int i,String body){return event("content_block_start","{\"type\":\"content_block_start\",\"index\":"+i+",\"content_block\":"+body+"}");}
 private static String delta(int i,String body){return event("content_block_delta","{\"type\":\"content_block_delta\",\"index\":"+i+",\"delta\":"+body+"}");}
 private static String finish(int i){return event("content_block_stop","{\"type\":\"content_block_stop\",\"index\":"+i+"}");}
 private static String textBlock(int i,String s)throws JSONException{return block(i,"{\"type\":\"text\",\"text\":\"\"}")+delta(i,new JSONObject().put("type","text_delta").put("text",s).toString())+finish(i);}

 private static class MockHttp extends ApiHttp{
  final List<JSONObject> requests=new ArrayList<>();
  final List<String> paths=new ArrayList<>();
  final Deque<String> responses=new ArrayDeque<>();
  int uploads=0;
  MockHttp(){super(Collections.singleton("api.anthropic.com"));}
  private void header(String endpoint,Map<String,String> auth)throws Exception{
   paths.add(endpoint);
   check(endpoint.startsWith("https://api.anthropic.com/v1/"),"fixed host");
   check("mock-secret".equals(auth.get("x-api-key")),"separate Claude key");
   check("2026-10-21".equals(auth.get("anthropic-version")),"current version");
   check(!endpoint.contains("mock-secret"),"no URL credential");
   check(!auth.containsKey("Authorization"),"not OpenAI auth");
  }
  @Override JSONObject getJson(String endpoint,Map<String,String> auth)throws Exception{
   header(endpoint,auth);
   if(endpoint.endsWith("/models?limit=100"))return j("{\"data\":[{\"id\":\"claude-sonnet-5-6\",\"lifecycle\":\"active\"},{\"id\":\"claude-dead\",\"lifecycle\":\"retired\"}],\"has_more\":true,\"last_id\":\"cursor /abc\"}");
   if(endpoint.endsWith("&after_id=cursor+%2Fabc"))return j("{\"data\":[{\"id\":\"claude-sonnet-5-6\"},{\"id\":\"claude-haiku-5-5\"}],\"has_more\":false}");
   if(endpoint.endsWith("/files/file_output1"))return j("{\"id\":\"file_output1\",\"filename\":\"report.csv\",\"mime_type\":\"text/csv\",\"size_bytes\":5,\"downloadable\":true}");
   throw new AssertionError("unexpected GET "+endpoint);
  }
  @Override JSONObject multipart(String endpoint,Map<String,String> auth,Map<String,String> fields,String fileField,ApiProvider.Attachment file)throws Exception{
   header(endpoint,auth);
   check(endpoint.endsWith("/files"),"upload endpoint");
   check("file".equals(fileField),"upload field");
   check("3600".equals(fields.get("expires_in_seconds")),"upload expiration");
   check("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet".equals(file.mime),"dataset MIME");
   uploads++;
   return j("{\"id\":\"file_input1\"}");
  }
  @Override void streamJson(String endpoint,Map<String,String> auth,JSONObject payload,Event consumer)throws Exception{
   header(endpoint,auth);
   check(endpoint.endsWith("/messages"),"Messages endpoint");
   requests.add(j(payload.toString()));
   if(responses.isEmpty())throw new AssertionError("unexpected stream call");
   // Uses the actual SSE parser, including CRLF and ignored ping/event names.
   ApiHttp.parseSse(new ByteArrayInputStream(bytes(responses.remove().replace("\n","\r\n"))),consumer);
  }
  @Override byte[] getBytes(String endpoint,Map<String,String> auth,String accept,int cap)throws Exception{
   header(endpoint,auth);
   check(endpoint.endsWith("/files/file_output1/content"),"bounded file GET");
   check(cap<=16*1024*1024,"artifact cap");
   return bytes("a,b\n1");
  }
 }
 private static class Sink implements ApiProvider.Listener {
  final StringBuilder txt=new StringBuilder();
  final List<String> statuses=new ArrayList<>(),citations=new ArrayList<>(),artifacts=new ArrayList<>();
  int completed;
  public void text(String s){txt.append(s);}
  public void status(String s){statuses.add(s);}
  public void citation(String label,String url){citations.add(label+"|"+url);}
  public void artifact(String filename,String mime,byte[] bytes){artifacts.add(filename+"|"+mime+"|"+new String(bytes,StandardCharsets.UTF_8));}
  public void completed(){completed++;}
 }
 private static ApiProvider.Request request(EnumSet<ApiProvider.Capability> capabilities,List<ApiProvider.Attachment> attachments){
  return new ApiProvider.Request("claude-sonnet-5-6",Arrays.asList(new ApiProvider.Message("user","Earlier prompt"),
    new ApiProvider.Message("assistant","Earlier answer"),new ApiProvider.Message("user","Review https://example.com/art")),attachments,capabilities,"mock_opaque_user_identifier",2000);
 }
 private static ApiProvider.Attachment attach(String filename,String mime,byte[] content){return new ApiProvider.Attachment(filename,mime,content);}
 private interface Call{void run()throws Exception;}
 private static void fails(Call c,String msg)throws Exception{
  try{c.run();throw new AssertionError("Unexpected success: "+msg);}catch(IOException|IllegalArgumentException expected){checks++;}
 }
 public static void main(String[] args)throws Exception{
  ClaudeApiProvider provider=new ClaudeApiProvider();
  check(provider.id().equals("claude"),"provider launcher key");
  check(provider.defaultModel().equals("claude-sonnet-5-6"),"documented default");
  check(provider.allowedHosts().size()==1&&provider.allowedHosts().contains("api.anthropic.com"),"one API host");
  check(provider.capabilities().equals(EnumSet.of(ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.URL_CONTEXT,ApiProvider.Capability.CODE,ApiProvider.Capability.FILE_INPUT)),"only implemented capabilities");
  MockHttp modelHttp=new MockHttp();
  check(provider.models(modelHttp,"mock-secret").equals(Arrays.asList("claude-sonnet-5-6","claude-haiku-5-5")),"available models, retire filter, pagination");
  MockHttp plain=new MockHttp();Sink plainSink=new Sink();
  plain.responses.add(START+textBlock(0,"Hello 🌟")+stop("end_turn",6));
  provider.stream(plain,"mock-secret",request(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),plainSink);
  JSONObject plainBody=plain.requests.get(0);
  check(plainSink.txt.toString().equals("Hello 🌟")&&plainSink.completed==1,"stream text UTF-8 and completion");
  check(!plainBody.has("tools"),"no tools by default");
  check(plainBody.getJSONArray("messages").length()==3,"prior visible history passed");
  check(plainBody.getJSONObject("metadata").getString("user_id").equals("mock_opaque_user_identifier"),"opaque safety ID");

  MockHttp http=new MockHttp();Sink sink=new Sink();
  String segment1=START
   +block(0,"{\"type\":\"thinking\",\"thinking\":\"\"}")
   +delta(0,"{\"type\":\"thinking_delta\",\"thinking\":\"Working\"}")
   +delta(0,"{\"type\":\"signature_delta\",\"signature\":\"opaque_sig\"}")+finish(0)
   +block(1,"{\"type\":\"server_tool_use\",\"id\":\"srvtoolu_1\",\"name\":\"web_search\",\"input\":{}}")
   +delta(1,"{\"type\":\"input_json_delta\",\"partial_json\":\"{\\\"query\\\":\"}")
   +delta(1,"{\"type\":\"input_json_delta\",\"partial_json\":\"\\\"sample\\\"}\"}")+finish(1)
   +block(2,"{\"type\":\"web_search_tool_result\",\"tool_use_id\":\"srvtoolu_1\",\"content\":[{\"type\":\"web_search_result\",\"title\":\"Sample\",\"url\":\"https://example.com/sample\",\"encrypted_content\":\"opaque\"}]}")+finish(2)
   +block(3,"{\"type\":\"text\",\"text\":\"\"}")
   +delta(3,"{\"type\":\"text_delta\",\"text\":\"Found it.\"}")
   +delta(3,"{\"type\":\"citations_delta\",\"citation\":{\"type\":\"web_search_result_location\",\"title\":\"Sample\",\"url\":\"https://example.com/sample\",\"encrypted_index\":\"opaque_idx\",\"cited_text\":\"Example\"}}")
   +finish(3)+stop("pause_turn",250);
  String segment2=START
   +block(0,"{\"type\":\"web_fetch_tool_result\",\"tool_use_id\":\"srvtoolu_2\",\"content\":{\"type\":\"web_fetch_result\",\"url\":\"https://example.com/art\",\"content\":{\"type\":\"document\",\"title\":\"Article\",\"source\":{\"type\":\"text\",\"media_type\":\"text/plain\",\"data\":\"Document\"}}}}")+finish(0)
   +block(1,"{\"type\":\"text\",\"text\":\"\"}")
   +delta(1,"{\"type\":\"text_delta\",\"text\":\" Reviewed article.\"}")
   +delta(1,"{\"type\":\"citations_delta\",\"citation\":{\"type\":\"char_location\",\"document_title\":\"Article\",\"document_index\":0,\"cited_text\":\"Document\"}}")
   +delta(1,"{\"type\":\"citations_delta\",\"citation\":{\"type\":\"web_search_result_location\",\"title\":\"bad\",\"url\":\"javascript:alert(1)\"}}")+finish(1)
   +block(2,"{\"type\":\"bash_code_execution_tool_result\",\"tool_use_id\":\"srvtoolu_3\",\"content\":{\"type\":\"bash_code_execution_result\",\"stdout\":\"\",\"stderr\":\"\",\"return_code\":0,\"content\":[{\"type\":\"bash_code_execution_output\",\"file_id\":\"file_output1\"},{\"type\":\"bash_code_execution_output\",\"file_id\":\"file_output1\"},{\"type\":\"bad\",\"file_id\":\"file_/../../evil\"}]}}")+finish(2)
   +stop("end_turn",350);
  http.responses.add(segment1);http.responses.add(segment2);
  List<ApiProvider.Attachment> attachments=Arrays.asList(attach("image.png","image/png",new byte[]{1,2,3}),
    attach("book.pdf","application/pdf",bytes("%PDF")),attach("notes.txt","text/plain",bytes("Hello notes")),
    attach("data.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",bytes("data")));
  provider.stream(http,"mock-secret",request(EnumSet.of(ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.URL_CONTEXT,ApiProvider.Capability.CODE),attachments),sink);
  check(http.requests.size()==2&&http.uploads==1,"bounded pause replay and explicit code dataset upload");
  JSONObject first=http.requests.get(0),second=http.requests.get(1);
  JSONArray tools=first.getJSONArray("tools");
  check(tools.length()==3&&tools.getJSONObject(0).getString("type").equals("web_search_20250305"),"documented search");
  check(tools.getJSONObject(1).getString("type").equals("web_fetch_20250910")&&tools.getJSONObject(1).getJSONObject("citations").getBoolean("enabled"),"documented fetch and citations");
  check(tools.getJSONObject(2).getString("type").equals("code_execution_20250825"),"documented code execution");
  JSONArray inputs=first.getJSONArray("messages").getJSONObject(2).getJSONArray("content");
  check(inputs.getJSONObject(1).getString("type").equals("image")&&inputs.getJSONObject(1).getJSONObject("source").getString("data").equals("AQID"),"inline vision");
  check(inputs.getJSONObject(2).getJSONObject("source").getString("media_type").equals("application/pdf"),"inline PDF");
  check(inputs.getJSONObject(3).getJSONObject("source").getString("data").equals("Hello notes"),"inline text");
  check(inputs.getJSONObject(4).getString("file_id").equals("file_input1"),"container attachment");
  check(second.getInt("max_tokens")==1750,"shared output limit");
  check(second.getString("container").equals("container_12"),"preserve container");
  JSONArray replay=second.getJSONArray("messages").getJSONObject(3).getJSONArray("content");
  check(replay.getJSONObject(0).getString("signature").equals("opaque_sig"),"preserve signed thinking for same-turn replay");
  check(replay.getJSONObject(1).getJSONObject("input").getString("query").equals("sample"),"assemble partial server tool input");
  check(replay.getJSONObject(2).getJSONArray("content").getJSONObject(0).getString("encrypted_content").equals("opaque"),"preserve search result payload");
  check(replay.getJSONObject(3).getJSONArray("citations").getJSONObject(0).getString("encrypted_index").equals("opaque_idx"),"preserve signed citation indices");
  check(sink.txt.toString().equals("Found it. Reviewed article."),"only answer content displayed; no thinking/tool data exposed");
  check(sink.citations.equals(Arrays.asList("Sample|https://example.com/sample","Article|https://example.com/art")),"real web source citations only");
  check(sink.artifacts.equals(Collections.singletonList("report.csv|text/csv|a,b\n1"))&&sink.completed==1,"sandbox file download, duplicate/invalid IDs ignored");

  MockHttp bad=new MockHttp();Sink badSink=new Sink();
  fails(()->provider.stream(bad,"mock-secret",request(EnumSet.noneOf(ApiProvider.Capability.class),Collections.singletonList(attach("x.xlsx","application/x-unknown",bytes("binary")))),badSink),"binary with no code");
  check(bad.paths.isEmpty(),"validate before external upload");
  MockHttp truncated=new MockHttp();truncated.responses.add(START+textBlock(0,"partial"));Sink truncatedSink=new Sink();
  fails(()->provider.stream(truncated,"mock-secret",request(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),truncatedSink),"truncated SSE");
  check(truncatedSink.completed==0,"never mark truncated completed");
  MockHttp errors=new MockHttp();errors.responses.add(START+event("error","{\"type\":\"error\",\"error\":{\"message\":\"secret content\"}}"));Sink errorSink=new Sink();
  fails(()->provider.stream(errors,"mock-secret",request(EnumSet.noneOf(ApiProvider.Capability.class),Collections.emptyList()),errorSink),"provider streaming error");
  check(errorSink.completed==0,"error isn't completion");
  MockHttp endless=new MockHttp();for(int i=0;i<3;i++)endless.responses.add(START+textBlock(0,"paused")+stop("pause_turn",3));Sink endlessSink=new Sink();
  fails(()->provider.stream(endless,"mock-secret",request(EnumSet.of(ApiProvider.Capability.CODE),Collections.emptyList()),endlessSink),"bounded paid pause loop");
  check(endless.requests.size()==3&&endlessSink.completed==0,"max three segments");
  MockHttp urlOnly=new MockHttp();urlOnly.responses.add(START+textBlock(0,"Read")+stop("end_turn",5));
  provider.stream(urlOnly,"mock-secret",request(EnumSet.of(ApiProvider.Capability.URL_CONTEXT),Collections.emptyList()),new Sink());
  JSONArray urlTools=urlOnly.requests.get(0).getJSONArray("tools");
  check(urlTools.length()==1&&urlTools.getJSONObject(0).getString("name").equals("web_fetch"),"URL tool independent");
  System.out.println("Claude API adapter: "+checks+" checks passed");
 }
}
