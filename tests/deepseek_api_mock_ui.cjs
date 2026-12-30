const { chromium }=require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const fs=require('fs'),path=require('path');
const root=path.resolve(process.argv[2] || 'app/build/generated/pwwDeepSeekAssets/deepseek-api');
const origin='https://pww-deepseek.invalid';
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROMIUM_EXECUTABLE || undefined,headless:true,args:['--no-sandbox']});
 const page=await browser.newPage({viewport:{width:400,height:850},locale:'en-US'});
 let requests=[], errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 await page.addInitScript(()=>{
  window.__nativeKey=null; window.__exportChunks=[];
  window.PwwNative={readApiKey:()=>window.__nativeKey,writeApiKey:key=>{window.__nativeKey=key;return true},beginExport:()=>{window.__exportChunks=[];return true},appendExport:chunk=>{window.__exportChunks.push(chunk);return true},finishExport:()=>{window.__exportFinished=true;return true},abortExport:()=>{}};
 });
 await page.route('**/*',async r=>{
   const u=new URL(r.request().url());
   if(u.origin===origin){
    const file=path.join(root,u.pathname==='/'?'index.html':u.pathname.slice(1));
    if(!fs.existsSync(file)) return r.fulfill({status:404,body:'missing'});
    const mime=file.endsWith('.js')?'application/javascript':file.endsWith('.css')?'text/css':file.endsWith('.woff2')?'font/woff2':'text/html';
    return r.fulfill({path:file,contentType:mime,headers:{'content-security-policy':"default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob: https://cdn.deepseek.com; font-src 'self' data:; connect-src https://api.deepseek.com; media-src 'self' blob: data:; worker-src 'self' blob:; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"}});
   }
   if(u.origin==='https://api.deepseek.com'){
    requests.push({method:r.request().method(),path:u.pathname,body:r.request().postData()});
    const headers={'access-control-allow-origin':origin,'access-control-allow-headers':'*','access-control-allow-methods':'GET,POST,DELETE,OPTIONS'};
    if(r.request().method()==='OPTIONS')return r.fulfill({status:204,headers});
    if(u.pathname==='/models')return r.fulfill({headers,contentType:'application/json',body:'{"data":[{"id":"deepseek-flash"}]}'});
    if(u.pathname==='/anthropic/v1/messages'){
     const frames=[
       ['message_start',{type:'message_start',message:{id:'mock',type:'message',role:'assistant',model:'deepseek-flash',content:[],stop_reason:null,stop_sequence:null,usage:{input_tokens:3,output_tokens:0}}}],
       ['content_block_start',{type:'content_block_start',index:0,content_block:{type:'text',text:''}}],
       ['content_block_delta',{type:'content_block_delta',index:0,delta:{type:'text_delta',text:'Mock DeepSeek response.'}}],
       ['content_block_stop',{type:'content_block_stop',index:0}],
       ['message_delta',{type:'message_delta',delta:{stop_reason:'end_turn',stop_sequence:null},usage:{output_tokens:5}}],
       ['message_stop',{type:'message_stop'}]
     ];
     return r.fulfill({headers,contentType:'text/event-stream',body:frames.map(([event,data])=>'event: '+event+'\ndata: '+JSON.stringify(data)+'\n\n').join('')});
    }
   }
   return r.abort();
 });
 await page.goto(origin+'/index.html');
 await page.waitForTimeout(1000);
 await page.getByPlaceholder('Enter API Key').fill('mock-key-never-sent');
 
 await page.getByRole('button',{name:'Confirm',exact:true}).click();
 await page.waitForTimeout(350);
 
 
 if(!requests.some(r=>r.method==='GET'&&r.path==='/models'))throw Error('Key validation missing');
 if(await page.getByRole('button',{name:'Close',exact:true}).count()) await page.getByRole('button',{name:'Close',exact:true}).click();
 else await page.keyboard.press('Escape');
 await page.waitForTimeout(150);
 await page.getByRole('button',{name:'DeepThink',exact:true}).click();
 await page.getByRole('button',{name:'Search',exact:true}).click();
 await page.getByPlaceholder('Enter a message').fill('Mock test: https://example.org/');
 await page.getByRole('button',{name:'Send',exact:true}).click();
 await page.getByText('Mock DeepSeek response.',{exact:true}).waitFor({timeout:10000});
 const post=requests.find(x=>x.path==='/anthropic/v1/messages'&&x.method==='POST');
 if(!post) throw Error('No chat POST');
 const body=JSON.parse(post.body);
 console.log('stream response rendered, model',body.model,'tools',JSON.stringify(body.tools),'thinking',JSON.stringify(body.thinking));
 if(body.model!=='deepseek-flash'||!body.tools.some(t=>t.type==='deepseek_web_search')||!body.tools.some(t=>t.type==='deepseek_read_url'))throw Error('Missing tools');
 if(await page.evaluate(()=>localStorage.getItem('chat-demo:api-key'))!==null)throw Error('key leaked into localStorage');
 if(errors.length)throw Error(errors.join(';'));
 console.log('PASS: mock key validation, streaming chat, DeepThink/search/URL tools, no plaintext localStorage key or page errors');
 await browser.close();
})().catch(e=>{console.error(e);process.exit(1)})
