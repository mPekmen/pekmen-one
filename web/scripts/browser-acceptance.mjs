import assert from 'node:assert/strict';
import {createServer} from 'node:http';
import {readFile,mkdir} from 'node:fs/promises';
import {resolve,extname,sep} from 'node:path';
import {chromium} from 'playwright';

const root=resolve('out');
const policy=(await readFile(resolve(root,'_headers'),'utf8')).match(/\n\/\n  Content-Security-Policy: ([^\n]+)/)[1];
const types={'.js':'application/javascript','.css':'text/css','.html':'text/html','.png':'image/png','.webmanifest':'application/manifest+json','.woff2':'font/woff2'};
const server=createServer(async(req,res)=>{
 const pathname=new URL(req.url,'http://localhost').pathname;
 const file=resolve(root,'.'+(pathname==='/'?'/index.html':pathname));
 if(!file.startsWith(root+sep)){res.writeHead(403).end();return;}
 try{
  const contents=await readFile(file);
  res.setHeader('Content-Type',types[extname(file)]??'application/octet-stream');
  if(pathname==='/')res.setHeader('Content-Security-Policy',policy);
  res.end(contents);
 }catch{res.writeHead(404).end();}
});
await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
const origin='http://127.0.0.1:'+server.address().port;
let browser;
try {
 browser=await chromium.launch({executablePath:process.env.PEKMEN_CHROME_PATH});
 const ctx=await browser.newContext();
 const owner='10000000-0000-4000-8000-000000000001';
 const user={id:owner,aud:'authenticated',role:'authenticated',email:'synthetic@example.test',app_metadata:{},user_metadata:{},created_at:new Date().toISOString()};
 const exp=Math.floor(Date.now()/1000)+3600;
 const b64=value=>Buffer.from(JSON.stringify(value)).toString('base64url');
 const token=b64({alg:'HS256',typ:'JWT'})+'.'+b64({sub:owner,role:'authenticated',exp})+'.fixture';
 const session={access_token:token,refresh_token:'fixture-refresh',token_type:'bearer',expires_in:3600,expires_at:exp,user};
 const otherOwner='20000000-0000-4000-8000-000000000002';
 const otherUser={...user,id:otherOwner,email:'beta@example.test'};
 const otherToken=b64({alg:'HS256',typ:'JWT'})+'.'+b64({sub:otherOwner,role:'authenticated',exp})+'.fixture';
 const topic='40000000-0000-4000-8000-000000000004';
 let recovery={owner_user_id:owner,revision:2,display_name:'Synthetic Alpha',username:'fixture_alpha',daily_goal_minutes:30,weekly_goal_minutes:150,preferred_profile_id:'01900000-0000-7000-8000-000000000001',purpose:'Study',categories:['STUDY'],focus_preferences:{theme:'SYSTEM',rolloverHour:4,skillTopicIds:[topic],skillTargets:{[topic]:[15,60,3]}}};
 let unavailable=false;
 const pushed=[];
 await ctx.route('**/*',async route=>{
  const url=new URL(route.request().url());
  if(url.origin===origin)return route.continue();
  if(unavailable||url.origin!=='https://fixture.supabase.co')return route.abort();
  let data;
  const beta=route.request().headers().authorization==='Bearer '+otherToken;
  if(url.pathname==='/auth/v1/token')data=route.request().postDataJSON().email===otherUser.email ?
    {...session,access_token:otherToken,user:otherUser}:session;
  else if(url.pathname==='/auth/v1/logout')data={};
  else if(url.pathname==='/auth/v1/user')data=beta?otherUser:user;
  else if(url.pathname.endsWith('/pekmen_sync_capabilities_v1'))data={protocolVersion:1,recoveryWriteVersion:2,preferencesVersion:2,skillTargetsVersion:1};
  else if(url.pathname.endsWith('/pekmen_account_recovery'))data=beta?{...recovery,owner_user_id:otherOwner,display_name:'Synthetic Beta',username:'fixture_beta',focus_preferences:{theme:'SYSTEM'}}:recovery;
  else if(url.pathname.endsWith('/pekmen_write_account_recovery_v2')){
   const {payload,expected_revision}=route.request().postDataJSON();
   assert.equal(expected_revision,recovery.revision);
   recovery={...recovery,...payload,revision:recovery.revision+1};data=[recovery];
  }else if(url.pathname.endsWith('/pekmen_sync_push_v1')){
   const [m]=route.request().postDataJSON().request.mutations;
   pushed.push(m.mutationId);
   data={results:[{mutationId:m.mutationId,entityTable:m.entityTable,entityId:m.entityId,
     accepted:true,resolvedVersion:2,serverUpdatedAtMs:2,winningPayload:{...m.payload,title:'Server winner'}}]};
  }else if(url.pathname.endsWith('/pekmen_sync_pull_v1')){
   const table=route.request().postDataJSON().request.entityTable;
   const focus={id:'60000000-0000-4000-8000-000000000006',kind:'focus_session',topicId:topic,
    effectiveDayDate:'2026-11-20',actualFocusSec:900,actualBreakSec:60,status:'COMPLETED',sync:{ownerUserId:owner,version:1}};
   data={records:!beta && table==='focus_sessions'?[{entityId:focus.id,payload:focus}]:!beta && table==='learning_topics'?[{entityId:topic,payload:{id:topic,title:'Synthetic topic',kind:'learning_topic',sync:{ownerUserId:owner,version:1}}}]:[],hasMore:false};
  }else return route.abort();
  return route.fulfill({json:data});
 });
 const page=await ctx.newPage();
 page.setDefaultTimeout(10000);
 await page.goto(origin);
 await page.getByLabel('E-posta',{exact:true}).fill(user.email);
 await page.getByLabel('Şifre',{exact:true}).fill('fixture-only-password');
 await page.getByRole('button',{name:'Giriş yap',exact:true}).click();
 const settings=page.getByRole('button',{name:'Ayarlar',exact:true}).first();
 await settings.click();
 const daily=page.getByRole('group',{name:'Synthetic topic'}).getByLabel('Günlük hedef (dk)');
 assert.equal(await daily.inputValue(),'15');
 const theme=page.getByRole('combobox',{name:'Tema'});
 await theme.focus();await page.keyboard.press('Enter');await page.keyboard.press('Escape');
 assert.equal(await theme.evaluate(el=>document.activeElement===el),true);
 await page.getByText('Güne özel hedefler',{exact:true}).click();
 await page.getByLabel('Pazartesi (dk)',{exact:true}).fill('0');
 await daily.fill('25');
 await page.getByRole('button',{name:'Ayarları kaydet'}).click();
 await page.waitForFunction(()=>document.body.innerText.includes('Ayarlar kaydedildi.'));
 assert.deepEqual(recovery.focus_preferences.skillTargets[topic],[25,60,3]);
 assert.equal(recovery.focus_preferences.weekdayGoals['1'],0);
 await mkdir('test-results',{recursive:true});
 for(const width of [390,768,1440,1920]){
  await page.emulateMedia({colorScheme:width===768||width===1920?'light':'dark'});
  await page.setViewportSize({width,height:900});
  const overflow=await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth ?
    [...document.querySelectorAll('main *')].filter(el=>el.getBoundingClientRect().right>innerWidth+1)
      .slice(0,12).map(el=>[el.tagName,el.className,Math.round(el.getBoundingClientRect().right)]) : []);
  assert.deepEqual(overflow,[],'overflow at '+width+': '+JSON.stringify(overflow));
  await page.screenshot({path:'test-results/settings-'+width+'.png'});
 }
 await page.getByRole('button',{name:'İstatistikler',exact:true}).first().click();
 await page.getByRole('button',{name:'Özel aralık',exact:true}).click();
 await page.getByLabel('Başlangıç',{exact:true}).fill('2026-11-20');
 await page.getByLabel('Bitiş',{exact:true}).fill('2026-11-20');
 const downloadPromise=page.waitForEvent('download');
 await page.getByRole('button',{name:'Günlük toplamları CSV indir'}).click();
 const download=await downloadPromise;
 assert.equal((await readFile(await download.path(),'utf8')).split('\r\n')[1],'2026-11-20,900,60,1');
 await page.evaluate(()=>navigator.serviceWorker.ready);
 await page.reload();
 await settings.waitFor();
 await page.waitForFunction(()=>Boolean(navigator.serviceWorker.controller));
 unavailable=true;
 await ctx.setOffline(true);
 await page.reload({waitUntil:'domcontentloaded'});
 await settings.click();
 assert.equal(await daily.inputValue(),'25');
 await page.getByText('Çevrimdışısın. Son eşitlenen kayıtlar gösteriliyor.').waitFor();
 const mutationId='50000000-0000-4000-8000-000000000005';
 await page.evaluate(({owner,otherOwner,mutationId})=>{
  for(const [id,name] of [[owner,'Queued A'],[otherOwner,'Private B']]){
   const entityId=crypto.randomUUID();
   localStorage.setItem('pekmen.pending.v1.'+id+'.'+entityId,JSON.stringify({
    mutationId,entityTable:'learning_topics',entityId,baseVersion:1,opType:'UPSERT',clientUpdatedAtMs:2,
    payload:{id:entityId,title:name,kind:'learning_topic',sync:{ownerUserId:id,version:1,createdAtMs:1,clientUpdatedAtMs:2}}
   }));
  }
 },{owner,otherOwner,mutationId});
 await page.reload();
 await settings.click();
 await page.getByText('Queued A',{exact:true}).waitFor();
 assert.equal(await page.getByText('Private B',{exact:true}).count(),0);
 assert.equal(await page.evaluate(owner=>Object.keys(localStorage).some(k=>k.startsWith('pekmen.pending.v1.'+owner+'.')),owner),false);
 unavailable=false;await ctx.setOffline(false);
 await page.getByText('· Çakışma').waitFor();
 assert.ok(pushed.length && pushed.every(id=>id===mutationId));
 await page.reload();await settings.click();
 await page.getByText('· Çakışma').waitFor();
 assert.equal(await page.evaluate(owner=>Object.keys(localStorage).some(k=>k.startsWith('pekmen.pending.v1.'+owner+'.')),otherOwner),true);
 page.once('dialog',dialog=>dialog.accept());
 await page.getByRole('button',{name:'Çıkış yap',exact:true}).click();
 await page.getByLabel('E-posta',{exact:true}).fill(otherUser.email);
 await page.getByLabel('Şifre',{exact:true}).fill('fixture-only-password');
 await page.getByRole('button',{name:'Giriş yap',exact:true}).click();await settings.click();
 await page.getByText('Private B',{exact:true}).waitFor();
 assert.equal(await page.getByText('Queued A',{exact:false}).count(),0);
 assert.equal(await page.getByRole('group',{name:'Synthetic topic'}).count(),0);
 console.log('PASS: same-browser A to B account switch, login, skill targets, keyboard focus return, four widths, offline reload, owner-isolated legacy outbox, retry and durable conflict');
} finally {
 if(browser)await browser.close();
 await new Promise(resolve=>server.close(resolve));
}
