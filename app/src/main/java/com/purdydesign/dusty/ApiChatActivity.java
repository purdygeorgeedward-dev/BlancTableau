package com.purdydesign.dusty;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Isolated native API client. No remote scripts, WebView credentials, or browser cookies. */
public final class ApiChatActivity extends Activity {
 private static final int PICK_ATTACHMENT=42,PICK_AUDIO=43,SAVE_ARTIFACT=44;
 private static final int ATTACHMENT_CAP=8*1024*1024,AUDIO_CAP=12*1024*1024;
 private static final int MAX_HISTORY_CHARS=250000,MAX_MESSAGE_CHARS=50000,MAX_ARTIFACT_BYTES=24*1024*1024;
 private ApiProvider provider;
 private ApiKeyStore keys;
 private SharedPreferences preferences;
 private final List<ApiProvider.Message> history=new ArrayList<>();
 private final List<ApiProvider.Attachment> attachments=new ArrayList<>();
 private final List<View> idleOnly=new ArrayList<>();
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private ApiHttp http;
 private boolean busy,alive,accepted;
 private TextView status,attachmentLabel;
 private EditText composer,model;
 private LinearLayout transcript;
 private ScrollView conversation;
 private Button send,stop;
 private byte[] saveBytes;
 private int artifactBytes;
 private final List<byte[]> liveArtifacts=new ArrayList<>();
 private TextToSpeech tts;
 private boolean ttsReady;

 static void open(Activity caller,String providerId){
  if(ApiProviders.find(providerId)==null)throw new IllegalArgumentException("Unregistered API provider");
  caller.startActivity(new Intent(caller,ApiChatActivity.class).putExtra("provider",providerId));
 }
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  provider=ApiProviders.find(getIntent().getStringExtra("provider"));
  if(provider==null){finish();return;}
  alive=true;keys=new ApiKeyStore(this,provider.id());
  preferences=getSharedPreferences("pww_api_chat_"+provider.id(),MODE_PRIVATE);
  accepted=preferences.getBoolean("disclosed",false);
  final LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setBackgroundColor(Color.WHITE);
  root.setOnApplyWindowInsetsListener((v,i)->{
   if(Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());v.setPadding(b.left,b.top,b.right,b.bottom);return new WindowInsets.Builder(i).setInsets(WindowInsets.Type.systemBars(),android.graphics.Insets.NONE).setInsets(WindowInsets.Type.ime(),android.graphics.Insets.NONE).build();}
   v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i.replaceSystemWindowInsets(0,0,0,0);
  });
  TextView title=text(provider.label()+" API • BYO key",16);title.setGravity(Gravity.CENTER);root.addView(title);
  root.addView(row(button("Web mode",v->leave()),idleButton("API key",v->editKey()),idleButton("New chat",v->newChat()),idleButton("Options",v->options())));
  model=edit(preferences.getString("model",provider.defaultModel()),"Exact model ID");model.setSingleLine(true);idleOnly.add(model);
  root.addView(row(model,idleButton("Models",v->loadModels())));
  status=text("API calls may incur charges. Web account is separate.",12);root.addView(status);
  conversation=new ScrollView(this);conversation.setFillViewport(true);
  transcript=new LinearLayout(this);transcript.setOrientation(LinearLayout.VERTICAL);transcript.setPadding(dp(8),dp(4),dp(8),dp(4));
  conversation.addView(transcript);root.addView(conversation,new LinearLayout.LayoutParams(-1,0,1));
  composer=edit("","Type a message");composer.setMinLines(2);composer.setMaxLines(4);composer.setGravity(Gravity.TOP);
  root.addView(composer,new LinearLayout.LayoutParams(-1,-2));
  attachmentLabel=text("No files attached",12);root.addView(attachmentLabel);
  LinearLayout actions=new LinearLayout(this);
  if(provider.capabilities().contains(ApiProvider.Capability.FILE_INPUT))actions.addView(idleButton("Attach",v->pick(PICK_ATTACHMENT,"*/*")),new LinearLayout.LayoutParams(0,-2,1));
  if(provider.capabilities().contains(ApiProvider.Capability.TRANSCRIPTION))actions.addView(idleButton("Transcribe",v->pick(PICK_AUDIO,"audio/*")),new LinearLayout.LayoutParams(0,-2,1));
  if(provider.capabilities().contains(ApiProvider.Capability.SPEECH))actions.addView(idleButton("AI voice",v->cloudSpeech()),new LinearLayout.LayoutParams(0,-2,1));
  send=idleButton("Send",v->send());actions.addView(send,new LinearLayout.LayoutParams(0,-2,1));
  stop=button("Stop",v->cancel());stop.setEnabled(false);actions.addView(stop,new LinearLayout.LayoutParams(0,-2,1));
  root.addView(actions);
  setContentView(root);refreshToolStatus();loadHistory();
  if(!accepted)new AlertDialog.Builder(this).setTitle(provider.label()+" API")
   .setMessage(provider.disclosure()+"\n\nAPI key handling: your key is encrypted on this device. Your provider account is responsible for any charges. There are no automatic paid calls.")
   .setCancelable(false).setNegativeButton("Web mode",(d,w)->finish()).setPositiveButton("Continue",(d,w)->{accepted=true;preferences.edit().putBoolean("disclosed",true).apply();}).show();
  if(state!=null)composer.setText(state.getString("draft",""));
 }
 private int dp(int value){return (int)(getResources().getDisplayMetrics().density*value+0.5f);}
 private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(Color.BLACK);t.setPadding(dp(5),dp(5),dp(5),dp(5));return t;}
 private EditText edit(String value,String hint){EditText e=new EditText(this);e.setText(value);e.setHint(hint);e.setTextSize(14);return e;}
 private Button button(String label,View.OnClickListener click){Button b=new Button(this);b.setText(label);b.setTextSize(12);b.setAllCaps(false);b.setMinWidth(0);b.setOnClickListener(click);return b;}
 private Button idleButton(String label,View.OnClickListener click){Button b=button(label,click);idleOnly.add(b);return b;}
 private LinearLayout row(View... views){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);for(View v:views)r.addView(v,new LinearLayout.LayoutParams(0,-2,1));return r;}
 private void options(){
  LinearLayout options=new LinearLayout(this);options.setOrientation(LinearLayout.VERTICAL);options.setPadding(dp(14),dp(8),dp(14),dp(8));
  Map<ApiProvider.Capability,CheckBox> pending=new EnumMap<>(ApiProvider.Capability.class);
  for(ApiProvider.Capability cap:new ApiProvider.Capability[]{ApiProvider.Capability.WEB_SEARCH,ApiProvider.Capability.URL_CONTEXT,ApiProvider.Capability.X_SEARCH,ApiProvider.Capability.CODE,ApiProvider.Capability.IMAGE_GENERATION}){
   if(!provider.capabilities().contains(cap))continue;
   CheckBox c=new CheckBox(this);c.setText(label(cap));c.setChecked(preferences.getBoolean("tool."+cap.name(),false));options.addView(c);pending.put(cap,c);
  }
  options.addView(text("Tool operations may add provider charges.",12));
  options.addView(text("Maximum output tokens",14));
  EditText limit=edit(preferences.getString("limit","2048"),"2048");
  limit.setSingleLine(true);limit.setInputType(InputType.TYPE_CLASS_NUMBER);options.addView(limit);
  options.addView(button("Remove attached files",v->{attachments.clear();refreshAttachments();}));
  options.addView(button("Export current chat",v->exportHistory()));
  options.addView(button("Read aloud (device)",v->localSpeech()));
  new AlertDialog.Builder(this).setTitle("API chat options").setView(options).setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,w)->{
   int n=parseLimit(limit.getText().toString());SharedPreferences.Editor e=preferences.edit().putString("limit",String.valueOf(n));
   for(Map.Entry<ApiProvider.Capability,CheckBox> entry:pending.entrySet()) e.putBoolean("tool."+entry.getKey().name(),entry.getValue().isChecked());
   e.apply();refreshToolStatus();
  }).show();
 }
 private static String label(ApiProvider.Capability c){
  switch(c){
   case WEB_SEARCH:return "Web search and citations";
   case URL_CONTEXT:return "Read supplied web links";
   case X_SEARCH:return "Search X posts";
   case CODE:return "Run code on provider";
   case IMAGE_GENERATION:return "Generate images";
   default:return c.name();
  }
 }
 private int parseLimit(String input){try{return Math.max(64,Math.min(16000,Integer.parseInt(input)));}catch(Exception e){return 2048;}}
 private EnumSet<ApiProvider.Capability> enabled(){
  EnumSet<ApiProvider.Capability> caps=EnumSet.noneOf(ApiProvider.Capability.class);
  for(ApiProvider.Capability c:provider.capabilities())if(preferences.getBoolean("tool."+c.name(),false))caps.add(c);
  return caps;
 }
 private void refreshToolStatus(){
  EnumSet<ApiProvider.Capability> caps=enabled();StringBuilder value=new StringBuilder("Enabled: ");
  for(ApiProvider.Capability c:caps){if(value.length()>9)value.append(", ");value.append(label(c));}
  status.setText(caps.isEmpty()?"No optional tools enabled.":value.toString());
 }
 private void editKey(){
  EditText input=edit("","Paste your API key");input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setSingleLine(true);
  input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  LinearLayout frame=new LinearLayout(this);frame.setOrientation(LinearLayout.VERTICAL);frame.setPadding(dp(12),dp(4),dp(12),dp(4));
  frame.addView(text(keys.read()==null?"No key saved.":"A key is saved. Enter a new key to replace it.",14));frame.addView(input);
  frame.addView(button("Get provider API key",v->openHttps(provider.keyHelpUrl())));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(provider.label()+" API key").setView(frame)
   .setNegativeButton("Cancel",null).setNeutralButton("Forget key",(d,w)->new AlertDialog.Builder(this).setTitle("Forget saved key?").setMessage("Your local chat will be kept.").setNegativeButton("Cancel",null).setPositiveButton("Forget",(a,b)->{if(keys.write(null))status.setText("Saved key removed.");else status.setText("Could not remove key.");}).show())
   .setPositiveButton("Save",null).create();
  dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String key=input.getText().toString().trim();
   if(key.isEmpty()||key.length()>4096||key.indexOf('\r')>=0||key.indexOf('\n')>=0){input.setError("Enter a valid API key");return;}
   if(keys.write(key)){input.setText("");dialog.dismiss();status.setText("Encrypted API key saved.");}else input.setError("Could not encrypt key");
  }));dialog.show();
 }
 private String requireKey(){
  if(!accepted)return null;
  String key=keys.read();if(key==null||key.isEmpty()){editKey();return null;}return key;
 }
 private void loadModels(){
  String key=requireKey();if(key==null)return;
  start("Loading available models…",(transport)->{
   List<String> names=provider.models(transport,key);
   ui(()->{
    if(names.isEmpty()){status.setText("No chat models listed. Enter the exact model ID.");return;}
    String[] list=names.toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Available model IDs")
     .setItems(list,(d,i)->{model.setText(list[i]);preferences.edit().putString("model",list[i]).apply();}).setNegativeButton("Cancel",null).show();
    status.setText("Model availability varies by tool and account.");
   });
  });
 }
 private void pick(int request,String mime){
  if(busy||!accepted)return;
  try{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(intent,request);}
  catch(ActivityNotFoundException e){status.setText("No file picker available.");}
 }
 private ApiProvider.Attachment readAttachment(Uri uri,int cap)throws Exception{
  String name="attachment",mime=getContentResolver().getType(uri);
  try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
   if(c!=null&&c.moveToFirst()){if(!c.isNull(0))name=c.getString(0);if(!c.isNull(1)&&c.getLong(1)>cap)throw new IOException("Selected file exceeds local size limit.");}
  }
  name=name.replaceAll("[\\\\/\r\n\u0000-\u001F]","_");if(name.length()>240)name=name.substring(0,240);
  if(mime==null||!mime.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+"))mime="application/octet-stream";
  byte[] bytes;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Cannot read file");bytes=ApiHttp.readBounded(in,cap);}
  return new ApiProvider.Attachment(name,mime,bytes);
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==SAVE_ARTIFACT){
   byte[] bytes=saveBytes;saveBytes=null;
   if(result==RESULT_OK&&data!=null&&data.getData()!=null&&bytes!=null){
    Uri uri=data.getData();worker.execute(()->{try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){if(out==null)throw new IOException();out.write(bytes);ui(()->status.setText("File saved."));}catch(Exception e){ui(()->status.setText("Could not save file."));}});
   }return;
  }
  if(result!=RESULT_OK||data==null||data.getData()==null||busy||!alive)return;
  Uri uri=data.getData();
  if(request==PICK_ATTACHMENT){
   int used=0;for(ApiProvider.Attachment a:attachments)used+=a.bytes.length;
   final int remaining=ATTACHMENT_CAP-used;
   if(remaining<=0||attachments.size()>=4){status.setText("Maximum four attachments or 8 MiB total.");return;}
   setBusy(true,"Reading selected file…");
   worker.execute(()->{try{ApiProvider.Attachment attachment=readAttachment(uri,remaining);ui(()->{attachments.add(attachment);refreshAttachments();status.setText("File ready. It is not uploaded until you send.");});}catch(Exception e){ui(()->status.setText("Cannot read file or it exceeds the 8 MiB limit."));}finally{ui(()->setBusy(false,null));}});
  }else if(request==PICK_AUDIO){
   new AlertDialog.Builder(this).setTitle("Transcribe audio?").setMessage("The selected recording will be sent to "+provider.label()+". API transcription charges may apply.").setNegativeButton("Cancel",null).setPositiveButton("Transcribe",(d,w)->{
    String key=requireKey();if(key==null)return;
    start("Transcribing audio…",transport->{
     ApiProvider.Attachment file=readAttachment(uri,AUDIO_CAP);
     String value=provider.transcribe(transport,key,file);
     ui(()->{composer.append(value);status.setText("Transcript inserted. Review before sending.");});
    });
   }).show();
  }
 }
 private void refreshAttachments(){
  if(attachments.isEmpty()){attachmentLabel.setText("No files attached");return;}
  StringJoiner names=new StringJoiner(", ");for(ApiProvider.Attachment a:attachments)names.add(a.filename);
  attachmentLabel.setText("Attached: "+names+" (current message only)");
 }
 private interface Job{void run(ApiHttp transport)throws Exception;}
 private void start(String message,Job job){
  if(!alive||busy)return;
  final ApiHttp transport=new ApiHttp(provider.allowedHosts());http=transport;setBusy(true,message);
  worker.execute(()->{try{job.run(transport);}catch(Exception e){ui(()->status.setText(safeError(e)));}finally{ui(()->{if(http==transport)http=null;setBusy(false,null);});}});
 }
 private String safeError(Exception e){
  if(e instanceof IOException){String msg=e.getMessage();if(msg!=null&&(msg.startsWith("Provider HTTP ")||msg.startsWith("OpenAI ")||msg.startsWith("Claude ")||msg.startsWith("This file type needs Claude Code enabled")||msg.startsWith("Use no more than eight Claude attachments")||msg.startsWith("Enter a message or select a file")||msg.startsWith("Request cancelled")||msg.startsWith("Response or file exceeds size limit")||msg.startsWith("Selected file exceeds")))return msg;}
  return "API request stopped or failed. Check connection, model, API key and balance.";
 }
 private void setBusy(boolean value,String message){
  busy=value;for(View v:idleOnly)v.setEnabled(!value);stop.setEnabled(value&&http!=null);composer.setEnabled(!value);
  if(message!=null)status.setText(message);
 }
 private void ui(Runnable update){runOnUiThread(()->{if(alive)update.run();});}
 private void cancel(){ApiHttp transport=http;if(transport!=null){transport.cancel();status.setText("Stopping…");stop.setEnabled(false);}}
 private void leave(){if(!busy){finish();return;}new AlertDialog.Builder(this).setTitle("Stop API request and return to web?").setNegativeButton("Stay",null).setPositiveButton("Return",(d,w)->{cancel();finish();}).show();}
 @Override public void onBackPressed(){leave();}
 private TextView bubble(String who,String message){
  transcript.addView(text(who,12));TextView body=text(message,16);body.setTextIsSelectable(true);body.setBackgroundColor("You".equals(who)?0xfff0f0f0:Color.WHITE);transcript.addView(body);scrollBottom();return body;
 }
 private void scrollBottom(){conversation.post(()->conversation.fullScroll(View.FOCUS_DOWN));}
 private void send(){
  if(busy||!accepted)return;
  String prompt=composer.getText().toString().trim(), selected=model.getText().toString().trim();
  if(prompt.isEmpty()){composer.setError("Enter a message");return;}
  if(prompt.length()>MAX_MESSAGE_CHARS){composer.setError("Message exceeds local size limit");return;}
  if(!selected.matches("[A-Za-z0-9_.:/-]{1,160}")){model.setError("Enter an exact model ID");return;}
  String key=requireKey();if(key==null)return;
  List<ApiProvider.Attachment> files=new ArrayList<>(attachments);
  List<ApiProvider.Message> messages=new ArrayList<>(history);
  messages.add(new ApiProvider.Message("user",prompt));
  int charCount=0;for(ApiProvider.Message m:messages)charCount+=m.text.length();
  if(charCount>MAX_HISTORY_CHARS){status.setText("Conversation exceeds local limit. Export it and start a new chat.");return;}
  preferences.edit().putString("model",selected).apply();
  final String safetyId=preferences.getString("safety",UUID.randomUUID().toString());preferences.edit().putString("safety",safetyId).apply();
  ApiProvider.Request request=new ApiProvider.Request(selected,messages,files,enabled(),safetyId,parseLimit(preferences.getString("limit","2048")));
  bubble("You",prompt+(files.isEmpty()?"":"\n[Files attached for this turn]"));
  TextView reply=bubble(provider.label(),"");composer.setText("");attachments.clear();refreshAttachments();
  start("Connecting to "+provider.label()+"…",transport->{
   StringBuilder result=new StringBuilder();boolean[] complete={false};Set<String> citations=new LinkedHashSet<>();
   try{provider.stream(transport,key,request,new ApiProvider.Listener(){
    public void text(String chunk){
     if(chunk.length()>MAX_MESSAGE_CHARS-result.length()){transport.cancel();return;}
     result.append(chunk);ui(()->{reply.append(chunk);});
    }
    public void status(String value){ui(()->status.setText(value));}
    public void citation(String title,String url){
     if(citations.add(url))ui(()->addCitation(title,url));
    }
    public void artifact(String filename,String mime,byte[] bytes){ui(()->showArtifact(filename,mime,bytes));}
    public void completed(){complete[0]=true;}
   });
    if(transport.isCancelled())throw new IOException("Request cancelled");
    if(!complete[0])throw new IOException("Provider stream interrupted");
    String finalReply=result.toString();
    if(finalReply.trim().isEmpty())finalReply="[Output contained only generated media or files]";
    final String savedReply=finalReply;
    ui(()->{
     if(reply.getText().length()==0)reply.setText(savedReply);
     if(provider.retainReply(request)){history.add(new ApiProvider.Message("user",prompt));history.add(new ApiProvider.Message("assistant",savedReply));persistHistory();}
     status.setText(provider.retainReply(request)?"Complete.":"Complete. This provider response is not saved or replayed.");scrollBottom();
    });
   }catch(Exception e){ui(()->{reply.append("\n[Incomplete response — excluded from saved conversation]");composer.setText(prompt);attachments.addAll(files);refreshAttachments();});throw e;}
  });
 }
 private void addCitation(String title,String raw){
  if(!safeHttps(raw))return;
  TextView source=text("Source: "+title+"\n"+raw,13);source.setTextColor(0xff0645ad);source.setTextIsSelectable(true);
  transcript.addView(source);transcript.addView(button("Open source",v->openHttps(raw)));
 }
 static boolean safeHttps(String raw){try{java.net.URI u=new java.net.URI(raw);return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null;}catch(Exception e){return false;}}
 private void openHttps(String raw){
  if(!safeHttps(raw))return;
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(raw)).addCategory(Intent.CATEGORY_BROWSABLE));}catch(ActivityNotFoundException e){status.setText("No browser available.");}
 }
 private void showArtifact(String file,String mime,byte[] bytes){
  if(bytes==null||bytes.length==0||bytes.length>MAX_ARTIFACT_BYTES-artifactBytes){status.setText("Generated file exceeds available local preview memory.");return;}
  artifactBytes+=bytes.length;liveArtifacts.add(bytes);
  String baseName=file==null?"output.dat":file.replaceAll("[^a-zA-Z0-9_. -]","_");
  final String cleanFile=baseName.substring(0,Math.min(120,baseName.length()));
  final String cleanMime=mime!=null&&mime.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+")?mime:"application/octet-stream";
  if(cleanMime.matches("image/(png|jpeg|webp|gif)")){
   BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
   if(bounds.outWidth>0&&bounds.outHeight>0){BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=1;
    while(bounds.outWidth/opts.inSampleSize>1200||bounds.outHeight/opts.inSampleSize>1200)opts.inSampleSize*=2;
    Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(bitmap!=null){ImageView view=new ImageView(this);view.setAdjustViewBounds(true);view.setImageBitmap(bitmap);transcript.addView(view,new LinearLayout.LayoutParams(-1,-2));}}
  }
  transcript.addView(button("Save "+cleanFile,v->save(cleanFile,cleanMime,bytes)));
 }
 private void save(String filename,String mime,byte[] bytes){
  if(saveBytes!=null)return;
  saveBytes=bytes;
  String safe=filename.replaceAll("[^a-zA-Z0-9_. -]","_");if(safe.isEmpty())safe="output.dat";
  try{Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,safe);startActivityForResult(intent,SAVE_ARTIFACT);}
  catch(Exception e){saveBytes=null;status.setText("No file saver available.");}
 }
 private void newChat(){
  new AlertDialog.Builder(this).setTitle("Start a new API chat?").setMessage("The current local chat and unsaved outputs will be cleared. Use Options → Export current chat to keep a copy.")
   .setNegativeButton("Cancel",null).setPositiveButton("New chat",(d,w)->{history.clear();attachments.clear();transcript.removeAllViews();artifactBytes=0;liveArtifacts.clear();persistHistory();refreshAttachments();status.setText("New chat.");}).show();
 }
 private File historyFile(){return new File(getFilesDir(),"pww_api_history_"+provider.id()+".json");}
 private void loadHistory(){
  File file=historyFile();if(!file.exists())return;
  try(InputStream in=new FileInputStream(file)){
   JSONArray list=new JSONArray(new String(ApiHttp.readBounded(in,2*1024*1024),StandardCharsets.UTF_8));
   for(int i=0;i<list.length();i++){JSONObject o=list.getJSONObject(i);ApiProvider.Message item=new ApiProvider.Message(o.getString("role"),o.getString("text"));history.add(item);bubble("user".equals(item.role)?"You":provider.label(),item.text);}
  }catch(Exception e){status.setText("Saved chat could not be read.");}
 }
 private void persistHistory(){
  try{
   JSONArray list=new JSONArray();for(ApiProvider.Message m:history)list.put(new JSONObject().put("role",m.role).put("text",m.text));
   android.util.AtomicFile file=new android.util.AtomicFile(historyFile());FileOutputStream out=file.startWrite();
   try{out.write(list.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}
  }catch(Exception e){status.setText("Could not save local history.");}
 }
 private void exportHistory(){
  StringBuilder data=new StringBuilder();for(ApiProvider.Message m:history)data.append(m.role).append(":\n").append(m.text).append("\n\n");
  save(provider.id()+"-chat.txt","text/plain",data.toString().getBytes(StandardCharsets.UTF_8));
 }
 private String latestReply(){for(int i=history.size()-1;i>=0;i--)if("assistant".equals(history.get(i).role))return history.get(i).text;return "";}
 private void localSpeech(){
  String reply=latestReply();if(reply.isEmpty()){status.setText("No completed response to read aloud.");return;}
  if(tts!=null&&ttsReady){speakLocal(reply);return;}
  if(tts==null)tts=new TextToSpeech(this,result->ui(()->{
   if(result!=TextToSpeech.SUCCESS){status.setText("Device speech engine unavailable.");return;}ttsReady=true;speakLocal(reply);
  }));
 }
 private void speakLocal(String text){
  if(tts==null)return;
  android.speech.tts.Voice voice=tts.getVoice();
  if(voice==null||voice.isNetworkConnectionRequired()){
   voice=null;Set<android.speech.tts.Voice> available=tts.getVoices();if(available!=null)for(android.speech.tts.Voice v:available)if(!v.isNetworkConnectionRequired()&&v.getLocale().getLanguage().equals(Locale.getDefault().getLanguage())){voice=v;break;}
   if(voice==null){status.setText("No installed offline device voice.");return;}tts.setVoice(voice);
  }
  int max=TextToSpeech.getMaxSpeechInputLength();tts.stop();int i=0;
  while(i<text.length()){int end=Math.min(i+max,text.length());if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;tts.speak(text.substring(i,end),i==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,null,"pww-"+i);i=end;}
  status.setText("Reading with offline device voice.");
 }
 private void cloudSpeech(){
  // Adapter-provided speech is explicitly requested, independently billed and saved rather than autoplayed.
  String reply=latestReply();if(reply.isEmpty()){status.setText("No completed response.");return;}
  String key=requireKey();if(key==null)return;
  new AlertDialog.Builder(this).setTitle("Generate AI narration?").setMessage("Sends this response to "+provider.label()+" for AI-generated speech. Additional charges may apply.").setNegativeButton("Cancel",null).setPositiveButton("Generate",(d,w)->start("Generating AI speech…",transport->{
   byte[] audio=provider.speak(transport,key,reply);
   ui(()->{showArtifact(provider.id()+"-narration"+provider.speechExtension(),provider.speechMime(),audio);status.setText("AI-generated narration ready to save.");});
  })).show();
 }
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);if(composer!=null)state.putString("draft",composer.getText().toString());}
 @Override protected void onDestroy(){alive=false;if(http!=null)http.cancel();worker.shutdownNow();if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}
}
