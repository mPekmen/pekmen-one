'use client';
import {CalendarDays,Settings2,BarChart3,PanelLeftClose,PanelLeftOpen,Search,X,LayoutDashboard, BookOpen, History, RefreshCw, LogOut, ArrowUpRight, Timer, Layers, GraduationCap, Target, ChartNoAxesColumn, ChevronRight, Eye, EyeOff} from 'lucide-react';
import {isPublicSupabaseKey} from './public-config';
import {WEB_VERSION} from './version';
import {motion,useReducedMotion} from 'motion/react';
import {WeeklyChart} from './weekly-chart';
import {Setup,readRecovery,checkContract,type Recovery} from './setup';
import {Learning,Planner,Insights,AccountSettings} from './modules';
import {cacheWorkspace,offlineWorkspace,type WorkspaceSnapshot} from './offline-workspace';
import {pending,send,type Entity} from './sync';
import {Focus} from './focus';
import {useEffect,useState,useRef} from 'react';
import {createClient,type Session,type SupabaseClient} from '@supabase/supabase-js';

type RecordRow={entityId:string;payload:Entity};
type PullPage={records:RecordRow[];nextServerUpdatedAtMs:number;nextEntityId:string;hasMore:boolean};
async function pull(client:SupabaseClient,entityTable:string,signal:AbortSignal,owner:string){
 let time=0,id='';const rows:RecordRow[]=[];
 for(let page=0;page<1000;page++){
  const {data,error}=await client.rpc('pekmen_sync_pull_v1',{request:{entityTable,afterServerUpdatedAtMs:time,afterEntityId:id,limit:100}}).abortSignal(signal);
  if(error)throw error;
  const result=data as PullPage;
  if(!result||!Array.isArray(result.records))throw new Error('Uyumsuz sunucu yanıtı');
  if(result.records.some(r=>r.payload?.sync?.ownerUserId!==owner||r.entityId!==r.payload.id))throw Error('Invalid owner');
  rows.push(...result.records);
  if(!result.hasMore)return [...new Map(rows.map(r=>[r.entityId,r.payload])).values()].filter(r=>r.sync.deletedAtMs==null);
  if(result.nextServerUpdatedAtMs<time||(result.nextServerUpdatedAtMs===time&&result.nextEntityId<=id))throw new Error('Geçersiz senkronizasyon imleci');
  time=result.nextServerUpdatedAtMs;id=result.nextEntityId;
 }
 throw new Error('Kayıt sınırı aşıldı');
}
const duration=(seconds:number)=>{const h=Math.floor(seconds/3600),m=Math.floor(seconds%3600/60);return h?(h+' sa'+(m?' '+m+' dk':'')):m?m+' dk':seconds>0?seconds+' sn':'0 dk';};
export default function Home(){
 const [client,setClient]=useState<SupabaseClient|null>(null);
 const [ready,setReady]=useState(false);
 const [authMode,setAuthMode]=useState<'login'|'signup'|'forgot'|'reset'>('login');
 const [notice,setNotice]=useState('');
 const [confirmPassword,setConfirmPassword]=useState('');
 const [recoveryOwner,setRecoveryOwner]=useState<string|null>(null);
 const [callbackPending,setCallbackPending]=useState(false);
 const [session,setSession]=useState<Session|null>(null);
 const [email,setEmail]=useState(''),[password,setPassword]=useState('');
 const [error,setError]=useState(''),[busy,setBusy]=useState(false),[loading,setLoading]=useState(false);
 const [snapshot,setSnapshot]=useState<WorkspaceSnapshot|null>(null);
 const [revision,setRevision]=useState(0);
 const [accountSetup,setAccountSetup]=useState<{owner:string;value:Recovery|null}|null>(null);
 const [setupError,setSetupError]=useState(false);
 const owner=useRef<string|null>(null);
 const exchange=useRef<ReturnType<SupabaseClient['auth']['exchangeCodeForSession']>|null>(null);
 useEffect(()=>{
  const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
  if(!url||!key||!isPublicSupabaseKey(key)){setError('Supabase bağlantısı yapılandırılmadı.');setReady(true);return;}
  let c:SupabaseClient;
  try{c=createClient(url,key,{auth:{persistSession:true,autoRefreshToken:true,detectSessionInUrl:false,flowType:'pkce'}});}catch{setError('Supabase yapılandırması geçersiz.');setReady(true);return;}
  setClient(c);
  const callback=new URL(window.location.href);
  const purpose=callback.searchParams.get('auth');
  const code=callback.searchParams.get('code');
  const isCallback=purpose==='recovery'||purpose==='confirm';
  if(isCallback){setCallbackPending(true);setAuthMode(purpose==='recovery'?'reset':'login');}
  const {data:{subscription}}=c.auth.onAuthStateChange((_event,s)=>{
   const next=s?.user.id??null;
   if(owner.current!==next){owner.current=next;setSnapshot(null);setAccountSetup(null);setSetupError(false);setError('');setNotice('');setRecoveryOwner(null);setPassword('');setConfirmPassword('');}
   setSession(s);setReady(true);
  });
  let active=true;
  if(isCallback){
   // The link must contain a valid PKCE code, not merely a recovery query flag.
   const finish=async()=>{
    try{
     if(!code)throw new Error('Missing authorization code');
     const {data,error}=await (exchange.current??=c.auth.exchangeCodeForSession(code));
     if(error||!data.session)throw new Error('Invalid authorization code');
     if(!active)return;
     if(purpose==='recovery'){setRecoveryOwner(data.session.user.id);setAuthMode('reset');}
     else setNotice('E-posta doğrulandı.');
    }catch{
     if(active){setRecoveryOwner(null);setError('Bağlantı geçersiz veya süresi dolmuş. İsteği bağlantıyı açtığın tarayıcıdan yeniden gönder.');}
    }finally{
     if(active){window.history.replaceState({},'',window.location.pathname);setCallbackPending(false);}
    }
   };
   void finish();
  }
  return()=>{active=false;subscription.unsubscribe();};
 },[]);
 useEffect(()=>{
  if (process.env.NODE_ENV === 'production' && 'serviceWorker' in navigator) {
   navigator.serviceWorker.register('/sw.js').catch(()=>setNotice('Çevrimdışı açılış etkinleştirilemedi.'));
  }
  const reconnect=()=>setRevision(v=>v+1);
  window.addEventListener('online',reconnect);
  return()=>window.removeEventListener('online',reconnect);
 },[]);
 const userId=session?.user.id;
 useEffect(()=>{
  if(!client || !userId || callbackPending || authMode==='reset')return;
  let stopped=false,running=false,timer:ReturnType<typeof setTimeout>|undefined,delay=2000;
  const retry=async()=>{
   if(stopped || running || !navigator.onLine)return;
   running=true;
   clearTimeout(timer);
   try{
    const drain=async()=>{
     const entries=await pending(userId);
     let sent=false;
     for(const item of entries){
      if(stopped || owner.current!==userId)break;
      if(!item.conflict){await send(client,userId,item);sent=true;}
     }
     if(sent && !stopped)setRevision(v=>v+1);
    };
    if(navigator.locks)await navigator.locks.request('pekmen-outbox-'+userId,{ifAvailable:true},
      lock=>lock ? drain() : undefined);
    else await drain();
    delay=2000;
   }catch{
    if(!stopped){timer=setTimeout(retry,delay);delay=Math.min(delay*2,60000);}
   }finally{running=false;}
  };
  const schedule=()=>{if(!running){clearTimeout(timer);timer=setTimeout(retry,1000);}};
  schedule();window.addEventListener('online',schedule);window.addEventListener('focus',schedule);
  window.addEventListener('pekmen-queue',schedule);
  return()=>{stopped=true;clearTimeout(timer);window.removeEventListener('online',schedule);
   window.removeEventListener('focus',schedule);window.removeEventListener('pekmen-queue',schedule);};
 },[client,userId,callbackPending,authMode]);
 useEffect(()=>{
  if(!client||!userId||authMode==='reset'||callbackPending)return;
  const controller=new AbortController();
  const current=()=>!controller.signal.aborted && owner.current===userId;
  async function refresh() {
   if(!client || !userId)return;
   setSetupError(false);setLoading(true);setError('');
   try {
    await checkContract(client,controller.signal);
    const value=await readRecovery(client,userId,controller.signal);
    if(!current())return;
    setAccountSetup({owner:userId,value});
    if(!value)return;
    const [sessions,subjects,books,topics,tasks,profiles]=await Promise.all(
      ['focus_sessions','learning_subjects','learning_books','learning_topics','planner_tasks','focus_profiles']
        .map(table=>pull(client,table,controller.signal,userId))
    );
    if(!current())return;
    const snapshot={owner:userId,sessions,subjects,books,topics,tasks,profiles};
    setSnapshot(snapshot);
    try { await cacheWorkspace({owner:userId,recovery:value,snapshot}); }
    catch { if(current())setError('Çevrimdışı kopya bu tarayıcıda saklanamadı.'); }
   } catch {
    if(!current())return;
    if(!navigator.onLine) {
     const cached=await offlineWorkspace(userId).catch(()=>null);
     if(!current())return;
     if(cached){
      setAccountSetup({owner:userId,value:cached.recovery});setSnapshot(cached.snapshot);
      setError('Çevrimdışısın. Son eşitlenen kayıtlar gösteriliyor.');return;
     }
    }
    setSetupError(true);setError('Bulut kayıtları okunamadı. Bağlantıyı kontrol edip tekrar deneyin.');
   } finally { if(current())setLoading(false); }
  }
  void refresh();
  return()=>controller.abort();
 },[client,userId,revision,authMode,callbackPending]);
 useEffect(()=>{
  const theme=accountSetup?.value?.focus_preferences?.theme??'DARK';
  const mq=window.matchMedia('(prefers-color-scheme: light)');
  const apply=()=>{document.documentElement.dataset.theme=theme==='LIGHT'||(theme==='SYSTEM'&&mq.matches)?'light':'dark';};
  apply();mq.addEventListener('change',apply);return()=>mq.removeEventListener('change',apply);
 },[accountSetup]);
 const [showPassword,setShowPassword]=useState(false);
 const [view,setView]=useState<'overview'|'focus'|'subjects'|'planner'|'insights'|'history'|'settings'>('overview');
 const [collapsed,setCollapsed]=useState(false);
 useEffect(()=>{try{setCollapsed(localStorage.getItem('pekmen.sidebar.collapsed')==='true');}catch{}},[]);
 function toggleSidebar(){
  const next=!collapsed;setCollapsed(next);
  try{localStorage.setItem('pekmen.sidebar.collapsed',String(next));}catch{}
 }
 useEffect(()=>{window.scrollTo({top:0,behavior:'instant'});},[view]);
 const [query,setQuery]=useState('');
 const palette=useRef<HTMLDialogElement>(null);
 const reduce=useReducedMotion();
 useEffect(()=>{
  if(!session||authMode==='reset'||callbackPending)return;
  const handler=(e:KeyboardEvent)=>{
   if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='k'){e.preventDefault();if(palette.current?.open)palette.current.close();else{setQuery('');palette.current?.showModal();}}
  };
  window.addEventListener('keydown',handler);
  return()=>window.removeEventListener('keydown',handler);
 },[session,authMode,callbackPending]);
 if(!ready||callbackPending)return <main className="boot"><span className="mark">P</span><p>Çalışma alanı hazırlanıyor.</p></main>;
 if(!session||authMode==='reset'){
  const changeMode=(mode:'login'|'signup'|'forgot')=>{setAuthMode(mode);setError('');setNotice('');setPassword('');setConfirmPassword('');setShowPassword(false);};
  const titles={login:'Tekrar hoş geldin.',signup:'Hesabını oluştur.',forgot:'Şifreni sıfırla.',reset:'Yeni şifreni belirle.'};
  const subtitles={login:'Mevcut hesabınla çalışma alanına giriş yap.',signup:'Android ve web için tek bir hesap oluştur.',forgot:'E-posta adresine bir sıfırlama bağlantısı gönderelim.',reset:'Hesabın için yeni ve güçlü bir şifre seç.'};
  const actions={login:'Giriş yap',signup:'Hesap oluştur',forgot:'Sıfırlama bağlantısı gönder',reset:'Şifreyi güncelle'};
  return <main className="auth">
  <section className="auth-intro"><div className="wordmark"><span className="mark"><svg width="23" height="23" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M5 19V5h8a4 4 0 0 1 0 8H9M15 19h4" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"/></svg></span> pekmen<span className="accent">/</span>one</div><div className="intro-copy"><span className="eyebrow">PERSONAL WORKSPACE — 01</span><h1>Odağın.<br/>Zamanın.<br/><span className="accent">Senin alanın.</span></h1><p>Öğrenme ve çalışma düzenin, tek bir yerde.</p></div><footer>PEKMEN ONE <span>ANDROID / WEB</span></footer></section>
  <section className="auth-main"><div className="auth-form"><span className="eyebrow">01 / HESAP</span><h2>{titles[authMode]}</h2><p className="muted">{subtitles[authMode]}</p>
  {authMode==='reset'&&!(recoveryOwner&&recoveryOwner===session?.user.id)?<div className="form-stack"><p className="error" role="alert">{error||'Geçerli bir şifre sıfırlama bağlantısı gerekli.'}</p><button className="primary" onClick={()=>{changeMode('login');}}>Girişe dön</button></div>:<form className="form-stack" onSubmit={async e=>{
   e.preventDefault();if(!client||busy)return;setError('');setNotice('');
   if((authMode==='signup'||authMode==='reset')&&(password.length<12||password!==confirmPassword)){setError('Şifre en az 12 karakter olmalı ve iki giriş eşleşmeli.');return;}
   setBusy(true);
   try{
    const redirect=(purpose:string)=>window.location.origin+window.location.pathname+'?auth='+purpose;
    if(authMode==='login'){
     const {error}=await client.auth.signInWithPassword({email:email.trim(),password});
     if(error)setError('Giriş başarısız. Bilgilerini ve bağlantını kontrol et.');else setPassword('');
    }else if(authMode==='signup'){
     const {data,error}=await client.auth.signUp({email:email.trim(),password,options:{emailRedirectTo:redirect('confirm')}});
     if(error)setError('Hesap oluşturulamadı. Bilgilerini kontrol et veya daha sonra tekrar dene.');
     else{setPassword('');setConfirmPassword('');if(!data.session)setNotice('E-posta adresin için doğrulama gerekiyorsa gelen kutunu kontrol et. Bağlantıyı bu tarayıcıda aç.');}
    }else if(authMode==='forgot'){
     const {error}=await client.auth.resetPasswordForEmail(email.trim(),{redirectTo:redirect('recovery')});
     if(error)setError('İstek gönderilemedi. Daha sonra tekrar dene.');
     else setNotice('Bu e-posta için bir hesap varsa sıfırlama bağlantısı gönderildi. Bağlantıyı aynı tarayıcıda aç.');
    }else if(recoveryOwner&&session?.user.id===recoveryOwner){
     const {data:identity,error:identityError}=await client.auth.getUser();if(identityError||identity.user?.id!==recoveryOwner)throw Error('Account changed');const {error}=await client.auth.updateUser({password});
     if(error)setError('Şifre güncellenemedi. Farklı bir şifre dene veya yeni bağlantı iste.');
     else{setPassword('');setConfirmPassword('');setRecoveryOwner(null);setAuthMode('login');setNotice('Şifren güncellendi.');}
    }
   }catch{setError('Bağlantı kurulamadı.');}finally{setBusy(false);}
  }}>
  {authMode!=='reset'&&<label>E-posta<input type="email" autoComplete="email" required value={email} onChange={e=>setEmail(e.target.value)} placeholder="E-posta adresin"/></label>}
  {authMode!=='forgot'&&<><div className="auth-field"><div className="auth-field-head"><label htmlFor="auth-password">Şifre</label>{authMode==='login'&&<button type="button" className="auth-link" disabled={busy} onClick={()=>changeMode('forgot')}>Şifremi unuttum</button>}</div><div className="password-label"><input id="auth-password" type={showPassword?'text':'password'} autoComplete={authMode==='login'?'current-password':'new-password'} minLength={authMode==='login'?undefined:12} required value={password} onChange={e=>setPassword(e.target.value)} placeholder={authMode==='login'?'Şifren':'En az 12 karakter'}/><button type="button" className="password-toggle" aria-label={showPassword?'Şifreyi gizle':'Şifreyi göster'} onClick={()=>setShowPassword(v=>!v)}>{showPassword?<EyeOff size={17}/>:<Eye size={17}/>}</button></div></div>{(authMode==='signup'||authMode==='reset')&&<label>Şifreyi doğrula<input type={showPassword?'text':'password'} autoComplete="new-password" minLength={12} required value={confirmPassword} onChange={e=>setConfirmPassword(e.target.value)} placeholder="Şifreyi tekrar gir"/></label>}</>}
  <button className="primary" disabled={!client||busy}>{busy?'İşleniyor…':actions[authMode]}<ArrowUpRight size={18} aria-hidden="true"/></button>
  </form>}
  {error&&!(authMode==='reset'&&!(recoveryOwner&&recoveryOwner===session?.user.id))&&<p role="alert" className="error">{error}</p>}{notice&&<p role="status" className="auth-notice">{notice}</p>}
  <div className="auth-note auth-switch">{authMode==='login'?<><span>Henüz hesabın yok mu?</span><button className="auth-link" disabled={busy} onClick={()=>changeMode('signup')}>Hesap oluştur</button></>:authMode!=='reset'?<button className="auth-link" disabled={busy} onClick={()=>changeMode('login')}>Giriş ekranına dön</button>:null}</div></div></section></main>;
 }

 if(!client||!accountSetup||accountSetup.owner!==userId)return <main className="boot"><span className="mark">P</span><p>{setupError?'Hesap kurulumu doğrulanamadı.':'Hesap bilgileri kontrol ediliyor…'}</p>{setupError&&<button className="primary" onClick={()=>setRevision(v=>v+1)}>Tekrar dene</button>}<button className="auth-link" onClick={()=>void client?.auth.signOut({scope:'local'})}>Çıkış yap</button></main>;
 if(!accountSetup.value)return <Setup key={userId} client={client} owner={session.user.id} onDone={()=>setRevision(v=>v+1)}/>;
 const data=snapshot?.owner===userId?snapshot:null;
 const sessions=data?.sessions??[],subjects=data?.subjects.filter(s=>!s.isArchived)??[];const books=data?.books??[],topics=data?.topics??[],tasks=data?.tasks??[],profiles=data?.profiles??[];const common={client,owner:session.user.id,onSaved:()=>setRevision(v=>v+1)};
 const dateKey=(d:Date)=>new Intl.DateTimeFormat('sv-SE',{year:'numeric',month:'2-digit',day:'2-digit'}).format(d);
 const now=new Date(),logicalNow=new Date(now);if(now.getHours()<(accountSetup.value.focus_preferences?.rolloverHour??4))logicalNow.setDate(now.getDate()-1);const today=dateKey(logicalNow);
 const monday=new Date(logicalNow);monday.setDate(logicalNow.getDate()-((logicalNow.getDay()+6)%7));
 const week=Array.from({length:7},(_,i)=>{const d=new Date(monday);d.setDate(monday.getDate()+i);const key=dateKey(d);return {key,label:new Intl.DateTimeFormat('tr-TR',{weekday:'short'}).format(d),seconds:sessions.filter(s=>s.effectiveDayDate===key).reduce((a,s)=>a+(s.actualFocusSec??0),0)};});
 const todays=sessions.filter(s=>s.effectiveDayDate===today),weekly=week.reduce((a,d)=>a+d.seconds,0),goal=accountSetup.value.weekly_goal_minutes*60;
 const dailyGoal=accountSetup.value.focus_preferences?.weekdayGoals?.[logicalNow.getDay()||7]??accountSetup.value.daily_goal_minutes;
 const percent=goal?Math.round(weekly/goal*100):0;
 const subtitles={overview:'Çalışma kayıtların ve öğrenme hedeflerin.',focus:'Zamanını yönet, dikkatini koru.',subjects:'Derslerini, kaynaklarını ve ilerlemeni yönet.',planner:'Gününü düzenle ve görevlerini takip et.',insights:'Gerçek çalışma verilerinle ilerlemeni incele.',history:'Tamamlanan ve yarıda bırakılan oturumlar.',settings:'Hesabını ve çalışma alanını kişiselleştir.'};
 const nav=[{id:'overview',label:'Genel bakış',Icon:LayoutDashboard},{id:'focus',label:'Odak',Icon:Timer},{id:'subjects',label:'Öğrenme',Icon:BookOpen},{id:'planner',label:'Planlayıcı',Icon:CalendarDays},{id:'insights',label:'İstatistikler',Icon:BarChart3},{id:'history',label:'Geçmiş',Icon:History},{id:'settings',label:'Ayarlar',Icon:Settings2}] as const;
 const subjectList=<div className="subject-list">{subjects.length===0?<p className="muted empty">Henüz eşitlenmiş ders yok.</p>:subjects.map(s=><div key={s.id} className="subject-row"><span className="subject-icon"><BookOpen size={17}/></span><strong>{s.title}</strong><span className="muted">{duration((s.weeklyGoalMinutes??0)*60)} / hafta</span></div>)}</div>;
 return <main className={'workspace '+(collapsed?'collapsed':'')}><aside className="sidebar"><div className="sidebar-brand"><div className="wordmark"><span className="mark"><svg width="23" height="23" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M5 19V5h8a4 4 0 0 1 0 8H9M15 19h4" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"/></svg></span><span className="brand-name">pekmen<span className="accent">/</span>one</span></div><button className="icon-button collapse-toggle" aria-label={collapsed?'Menüyü genişlet':'Menüyü daralt'} aria-expanded={!collapsed} onClick={toggleSidebar}>{collapsed?<PanelLeftOpen size={17}/>:<PanelLeftClose size={17}/>}</button></div><button className="command-trigger" onClick={()=>{setQuery("");palette.current?.showModal();}} aria-label="Komut paletini aç"><Search size={16}/><span>Hızlı erişim</span><kbd>Ctrl K</kbd></button><div className="nav-label">ÇALIŞMA ALANI</div><nav aria-label="Ana menü">{nav.map(n=><button key={n.id} aria-current={view===n.id?'page':undefined} title={n.label} aria-label={n.label} className={'nav-item '+(view===n.id?'active':'')} onClick={()=>setView(n.id)}><n.Icon size={18} strokeWidth={1.7} aria-hidden="true"/><span className="nav-text">{n.label}</span></button>)}</nav><div className="sidebar-bottom"><div className="account"><span className="avatar">{(session.user.email??'P')[0].toUpperCase()}</span><div><strong>Hesabım</strong><small>{session.user.email}</small></div></div><button className="signout" onClick={async()=>{if(!client)return;try{if(((await pending(session.user.id)).length||localStorage.getItem('pekmen.focus.v1.'+session.user.id))&&!window.confirm('Bu tarayıcıda bekleyen kayıt veya oturum var. Çıkış yaparsan veriler burada kalır; yeniden aynı hesapla giriş yapmalısın. Devam edilsin mi?'))return;}catch{setError('Yerel kayıt durumu doğrulanamadı.');return;}const {error}=await client.auth.signOut({scope:'local'});if(error)setError('Çıkış yapılamadı.');}} aria-label="Çıkış yap"><span>Çıkış yap</span> <LogOut size={16} aria-hidden="true"/></button></div></aside>
 <div className="main-area"><header className="topbar"><span>Çalışma alanı <span className="muted">/</span> {nav.find(n=>n.id===view)?.label}</span><button className="refresh" disabled={loading} onClick={()=>setRevision(v=>v+1)}><span className={'status-dot '+(error?'failed':'')}/>{loading?'Okunuyor…':error?'Tekrar dene':'Yenile'} <RefreshCw size={15} className={loading?"spin":""} aria-hidden="true"/></button></header><div className="content"><motion.div className="view-content" key={view} initial={reduce?false:{opacity:0,y:5}} animate={{opacity:1,y:0}} transition={{duration:reduce?0:.2}}><span className="eyebrow">{new Intl.DateTimeFormat('tr-TR',{dateStyle:'full'}).format(now)}</span><h1>{nav.find(n=>n.id===view)?.label}</h1><p className="muted subtitle">{subtitles[view]}</p>{notice&&<p role="status" className="auth-notice">{notice}</p>}{error&&<p role="alert" className="error">{error}</p>}{view==='focus'?<Focus key={session.user.id} client={client} owner={session.user.id} subjects={subjects} books={books} topics={topics} tasks={tasks} profiles={profiles} profile={accountSetup.value.preferred_profile_id} rollover={accountSetup.value.focus_preferences?.rolloverHour??4} onSaved={()=>setRevision(v=>v+1)}/>:!data?(loading?<div className="skeleton-grid" role="status" aria-label="Kayıtlar yükleniyor"><div/><div/><div/><div/><div/></div>:<p className="empty muted">Henüz veri alınamadı.</p>):view==='overview'?<><section className="metrics"><div><span className="metric-label"><Timer size={17}/> Bugünkü odak</span><div className="metric">{duration(todays.reduce((a,s)=>a+(s.actualFocusSec??0),0))}</div><small>{dailyGoal ? "Günlük hedef: "+duration(dailyGoal*60) : "Dinlenme günü"}</small></div><div><span className="metric-label"><Layers size={17}/> Oturumlar</span><div className="metric">{todays.length}</div></div><div><span className="metric-label"><GraduationCap size={17}/> Aktif dersler</span><div className="metric">{subjects.length}</div></div></section><section className="overview-grid"><div className="section"><div className="section-title"><h2><ChartNoAxesColumn size={18}/> Bu hafta</h2><span className="muted">{duration(weekly)}</span></div><WeeklyChart days={week} today={today} duration={duration}/></div><div className="section"><div className="section-title"><h2><Target size={18}/> Haftalık hedef</h2><span className="eyebrow">TOPLAM</span></div><div className="goal-layout"><div className="goal-ring" role="img" aria-label={'Hedef ilerlemesi yüzde '+percent}><svg viewBox="0 0 120 120" aria-hidden="true"><circle cx="60" cy="60" r="51" fill="none" stroke="var(--line)" strokeWidth="8"/><motion.circle cx="60" cy="60" r="51" fill="none" stroke="var(--accent)" strokeWidth="8" strokeLinecap="round" transform="rotate(-90 60 60)" strokeDasharray={2*Math.PI*51} initial={false} animate={{strokeDashoffset:2*Math.PI*51*(1-Math.min(100,percent)/100)}} transition={{duration:reduce?0:.5}} opacity={percent>0?1:0}/></svg><div className="ring-label">{percent}<small>%</small></div></div><div><div className="goal-caption">Tamamlanan</div><strong className="goal-duration">{duration(weekly)}</strong><p className="muted">Hedef: {duration(goal)}</p></div></div><p className="muted goal-remaining">{goal>0?(weekly>=goal?"Haftalık hedef tamamlandı":duration(goal-weekly)+" kaldı"):"Haftalık hedef belirlenmedi"}</p></div></section><section className="section"><div className="section-title"><h2><BookOpen size={18}/> Derslerim</h2><button className="text-button" onClick={()=>setView('subjects')}>Tümünü gör <ArrowUpRight size={14} aria-hidden="true"/></button></div>{subjectList}</section></>:view==='subjects'?<Learning {...common} subjects={data.subjects} books={books} topics={topics}/>:view==='planner'?<Planner {...common} subjects={data.subjects} tasks={tasks}/>:view==='insights'?<Insights sessions={sessions} subjects={data.subjects} topics={topics} tasks={tasks} recovery={accountSetup.value}/>:view==='settings'?<AccountSettings {...common} recovery={accountSetup.value} topics={topics} email={session.user.email??''}/>:<section className="section"><h2>Bulut oturumları</h2>{sessions.length===0?<p className="empty muted">Henüz eşitlenmiş oturum yok.</p>:<div className="subject-list">{[...sessions].sort((a,b)=>(b.effectiveDayDate??'').localeCompare(a.effectiveDayDate??'')).map(s=><div className="subject-row" key={s.id}><strong>{s.effectiveDayDate??'Tarih yok'}</strong><span className="muted">{s.status==='COMPLETED'?'Tamamlandı':s.status==='ABANDONED'?'Terk edildi':'Oturum'}</span><span>{duration(s.actualFocusSec??0)}</span></div>)}</div>}</section>}</motion.div></div><footer className="workspace-footer">PEKMEN ONE <span>WEB / {WEB_VERSION}</span></footer></div><dialog aria-label="Hızlı erişim" className="palette" ref={palette} onClose={()=>setQuery("")}><div className="palette-input"><Search size={20}/><input autoFocus value={query} onChange={e=>setQuery(e.target.value)} placeholder="Bir ekran veya işlem ara…" aria-label="Komut ara"/><button className="icon-button" aria-label="Kapat" onClick={()=>palette.current?.close()}><X size={18}/></button></div><div className="palette-results">{nav.filter(n=>n.label.toLocaleLowerCase("tr").includes(query.toLocaleLowerCase("tr"))).map(n=><button key={n.id} onClick={()=>{setView(n.id);palette.current?.close();}}><n.Icon size={18}/>{n.label}<ArrowUpRight size={15}/></button>)}{("Bulut kayıtlarını yenile".toLocaleLowerCase("tr").includes(query.toLocaleLowerCase("tr")))&&<button disabled={loading} onClick={()=>{setRevision(v=>v+1);palette.current?.close();}}><RefreshCw size={18}/>Bulut kayıtlarını yenile<ArrowUpRight size={15}/></button>}</div><div className="palette-footer">Hızlı erişim <kbd>Esc</kbd></div></dialog></main>;
}
