package com.purdydesign.dusty;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** All provider HTTP requests use fixed provider hosts, TLS, and no redirect following. */
class ApiHttp {
 private final Set<String> hosts;
 private volatile HttpURLConnection active;
 private volatile boolean cancelled;
 ApiHttp(Set<String> allowedHosts) { hosts=new HashSet<>(allowedHosts); if(hosts.isEmpty())throw new IllegalArgumentException("No provider host"); }
 interface Event { void accept(String data) throws Exception; }
 static Map<String,String> bearer(String key) {
  return Collections.singletonMap("Authorization","Bearer "+key);
 }
 static URL validatedUrl(String raw,Set<String> hosts) throws Exception {
  URI uri=new URI(raw);
  if (!"https".equals(uri.getScheme())||uri.getHost()==null||!hosts.contains(uri.getHost().toLowerCase(Locale.ROOT))
      ||uri.getUserInfo()!=null||uri.getFragment()!=null||(uri.getPort()!=-1&&uri.getPort()!=443))throw new IOException("Blocked provider endpoint");
  String query=uri.getQuery();
  if(query!=null&&query.toLowerCase(Locale.ROOT).matches(".*(^|[&;])(key|api[_-]?key|access[_-]?token|token|authorization)=[^&;]*.*"))throw new IOException("Credentials must not appear in endpoint URLs");
  return uri.toURL();
 }
 boolean isCancelled(){return cancelled;}
 void cancel(){cancelled=true;HttpURLConnection c=active;if(c!=null)c.disconnect();}
 private HttpURLConnection connect(String endpoint,Map<String,String> headers,String method,String contentType,byte[] body,String accept) throws Exception{
  if(cancelled)throw new IOException("Request cancelled");
  URL url=validatedUrl(endpoint,hosts);
  HttpURLConnection c=(HttpURLConnection)url.openConnection();
  c.setInstanceFollowRedirects(false);c.setConnectTimeout(30000);c.setReadTimeout(180000);
  c.setUseCaches(false); c.setRequestMethod(method); c.setRequestProperty("Accept",accept);
  for(Map.Entry<String,String> h:headers.entrySet())c.setRequestProperty(h.getKey(),h.getValue());
  active=c;
  try {
   if(cancelled)throw new IOException("Request cancelled");
   if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type",contentType);c.setFixedLengthStreamingMode(body.length);try(OutputStream out=c.getOutputStream()){out.write(body);}}
   int code=c.getResponseCode();
   if(code<200||code>=300){
    // Provider response bodies can reflect prompts, files, or credentials. Never surface or log them.
    String help=code==401||code==403?"Check the API key and account permissions.":code==429?"Check credits, quota or rate limit.":code==400?"Check model and selected tools.":"Try again later.";
    throw new IOException("Provider HTTP "+code+". "+help);
   }
   return c;
  } catch(Exception e){c.disconnect();active=null;throw e;}
 }
 JSONObject getJson(String endpoint,Map<String,String> headers) throws Exception {
  return new JSONObject(new String(request(endpoint,headers,"GET",null,null,"application/json",4*1024*1024),StandardCharsets.UTF_8));
 }
 JSONObject postJson(String endpoint,Map<String,String> headers,JSONObject payload) throws Exception {
  return new JSONObject(new String(request(endpoint,headers,"POST","application/json",payload.toString().getBytes(StandardCharsets.UTF_8),"application/json",32*1024*1024),StandardCharsets.UTF_8));
 }
 byte[] postBytes(String endpoint,Map<String,String> headers,JSONObject payload,String accept,int cap) throws Exception {
  return request(endpoint,headers,"POST","application/json",payload.toString().getBytes(StandardCharsets.UTF_8),accept,cap);
 }
 byte[] getBytes(String endpoint,Map<String,String> headers,String accept,int cap) throws Exception {
  return request(endpoint,headers,"GET",null,null,accept,cap);
 }
 private byte[] request(String endpoint,Map<String,String> headers,String method,String contentType,byte[] body,String accept,int cap) throws Exception{
  HttpURLConnection c=connect(endpoint,headers,method,contentType,body,accept);
  try(InputStream in=c.getInputStream()){byte[] result=readBounded(in,cap);if(cancelled)throw new IOException("Request cancelled");return result;}finally{active=null;c.disconnect();}
 }
 static byte[] readBounded(InputStream in,int cap) throws IOException {
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
  while((n=in.read(buf))!=-1){if(n>cap-out.size())throw new IOException("Response or file exceeds size limit");out.write(buf,0,n);}
  return out.toByteArray();
 }
 void streamJson(String endpoint,Map<String,String> headers,JSONObject payload,Event events) throws Exception{
  HttpURLConnection c=connect(endpoint,headers,"POST","application/json",payload.toString().getBytes(StandardCharsets.UTF_8),"text/event-stream");
  try(InputStream in=c.getInputStream()){
   String type=c.getContentType();if(type==null||!type.toLowerCase(Locale.ROOT).startsWith("text/event-stream"))throw new IOException("Provider did not return a stream");
   parseSse(in,events);
   if(cancelled)throw new IOException("Request cancelled");
  }finally{active=null;c.disconnect();}
 }
 /** SSE data only; preserve multiline data, ignore comments, event names and ids; bound memory. */
 static void parseSse(InputStream in,Event events) throws Exception{
  Reader reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
  StringBuilder line=new StringBuilder(),data=new StringBuilder();int ch;
  while((ch=reader.read())!=-1){
   if(ch=='\n'){
    if(line.length()>0 && line.charAt(line.length()-1)=='\r')line.setLength(line.length()-1);
    if(line.length()==0){
     if(data.length()>0){events.accept(data.toString());data.setLength(0);}
    }else if(line.indexOf("data:")==0){
     int start=line.length()>5&&line.charAt(5)==' '?6:5;
     if(data.length()>0)data.append('\n');
     if(line.length()-start>32*1024*1024-data.length())throw new IOException("Event exceeds size limit");
     data.append(line,start,line.length());
    }
    line.setLength(0);
   }else{if(line.length()>=32*1024*1024)throw new IOException("Event line exceeds size limit");line.append((char)ch);}
  }
  if(line.indexOf("data:")==0){ if(data.length()>0)data.append('\n');int start=line.length()>5&&line.charAt(5)==' '?6:5;if(line.length()-start>32*1024*1024-data.length())throw new IOException("Event exceeds size limit");data.append(line,start,line.length());}
  if(data.length()>0)events.accept(data.toString());
 }
 JSONObject multipart(String endpoint,Map<String,String> headers,Map<String,String> fields,String fileField,ApiProvider.Attachment attachment) throws Exception{
  String boundary="pww-"+UUID.randomUUID();ByteArrayOutputStream out=new ByteArrayOutputStream();
  for(Map.Entry<String,String> field:fields.entrySet()){
   if(!field.getKey().matches("[a-zA-Z_]+"))throw new IllegalArgumentException("Invalid field");
   write(out,"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+field.getKey()+"\"\r\n\r\n"+field.getValue()+"\r\n");
  }
  if(!fileField.matches("[a-zA-Z_]+"))throw new IllegalArgumentException("Invalid file field");
  String filename=attachment.filename.replaceAll("[^a-zA-Z0-9_. -]","_");String mime=attachment.mime.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+")?attachment.mime:"application/octet-stream";
  write(out,"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+fileField+"\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n");
  out.write(attachment.bytes);write(out,"\r\n--"+boundary+"--\r\n");
  return new JSONObject(new String(request(endpoint,headers,"POST","multipart/form-data; boundary="+boundary,out.toByteArray(),"application/json",8*1024*1024),StandardCharsets.UTF_8));
 }
 private static void write(OutputStream out,String value)throws IOException{out.write(value.getBytes(StandardCharsets.UTF_8));}
}
