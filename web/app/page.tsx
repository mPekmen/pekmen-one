'use client';
import {useEffect,useState,useRef} from 'react';
import {createClient,type Session,type SupabaseClient} from '@supabase/supabase-js';

type RecordRow={entityId:string;payload:{id:string;title?:string;actualFocusSec?:number;status?:string;effectiveDayDate?:string;weeklyGoalMinutes?:number;isArchived?:boolean;sync?:{deletedAtMs?:number|null}}};
type PullPage={records:RecordRow[];nextServerUpdatedAtMs:number;nextEntityId:string;hasMore:boolean};
async function pull(client:SupabaseClient,entityTable:string,signal:AbortSignal){
 let time=0,id='';const rows:RecordRow[]=[];
 for(let page=0;page<1000;page++){
  const {data,error}=await client.rpc('pekmen_sync_pull_v1',{request:{entityTable,afterServerUpdatedAtMs:time,afterEntityId:id,limit:100}}).abortSignal(signal);
  if(error)throw error;
  const result=data as PullPage;
  if(!result||!Array.isArray(result.records))throw new Error('Uyumsuz sunucu yanıtı');
  rows.push(...result.records);
  if(!result.hasMore)return rows.filter(r=>r.payload.sync?.deletedAtMs==null).map(r=>r.payload);
  if(result.nextServerUpdatedAtMs<time||(result.nextServerUpdatedAtMs===time&&result.nextEntityId<=id))throw new Error('Geçersiz senkronizasyon imleci');
  time=result.nextServerUpdatedAtMs;id=result.nextEntityId;
 }
 throw new Error('Kayıt sınırı aşıldı');
}
const duration=(seconds:number)=>Math.floor(seconds/3600)+' sa '+Math.floor(seconds%3600/60)+' dk';
export default function Home(){
 const [client,setClient]=useState<SupabaseClient|null>(null);
 const [ready,setReady]=useState(false);
 const [session,setSession]=useState<Session|null>(null);
 const [email,setEmail]=useState(''),[password,setPassword]=useState('');
 const [error,setError]=useState(''),[busy,setBusy]=useState(false),[loading,setLoading]=useState(false);
 const [snapshot,setSnapshot]=useState<{owner:string;sessions:RecordRow['payload'][];subjects:RecordRow['payload'][]}|null>(null);
 const [revision,setRevision]=useState(0);
 const owner=useRef<string|null>(null);
 useEffect(()=>{
  const url=process.env.NEXT_PUBLIC_SUPABASE_URL,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
  if(!url||!key){setError('Supabase bağlantısı yapılandırılmadı.');setReady(true);return;}
  let c:SupabaseClient;
  try{c=createClient(url,key,{auth:{persistSession:true,autoRefreshToken:true,detectSessionInUrl:false}});}catch{setError('Supabase yapılandırması geçersiz.');setReady(true);return;}
  setClient(c);
  const {data:{subscription}}=c.auth.onAuthStateChange((_event,s)=>{
   const next=s?.user.id??null;
   if(owner.current!==next){owner.current=next;setSnapshot(null);setError('');}
   setSession(s);setReady(true);
  });
  return()=>subscription.unsubscribe();
 },[]);
 const userId=session?.user.id;
 useEffect(()=>{
  if(!client||!userId)return;
  const controller=new AbortController();setLoading(true);setError('');
  Promise.all([pull(client,'focus_sessions',controller.signal),pull(client,'learning_subjects',controller.signal)])
   .then(([sessions,subjects])=>{if(!controller.signal.aborted&&owner.current===userId)setSnapshot({owner:userId,sessions,subjects});})
   .catch(()=>{if(!controller.signal.aborted)setError('Bulut kayıtları okunamadı. Bağlantıyı kontrol edip tekrar deneyin.');})
   .finally(()=>{if(!controller.signal.aborted)setLoading(false);});
  return()=>controller.abort();
 },[client,userId,revision]);
 if(!ready)return <main className="shell">Yükleniyor…</main>;
 if(!session)return <main className="login panel stack"><div className="brand">PEKMEN ONE</div><h1>Çalışma alanına giriş</h1><p className="muted">Android hesabınla devam et.</p><form className="stack" onSubmit={async e=>{e.preventDefault();if(!client||busy)return;setBusy(true);setError('');try{const {error}=await client.auth.signInWithPassword({email,password});if(error)setError('Giriş başarısız. Bilgilerini ve bağlantını kontrol et.');else setPassword('');}catch{setError('Bağlantı kurulamadı.');}finally{setBusy(false);}}}><label>E-posta<input type="email" autoComplete="email" required value={email} onChange={e=>setEmail(e.target.value)}/></label><label>Şifre<input type="password" autoComplete="current-password" required value={password} onChange={e=>setPassword(e.target.value)}/></label><button disabled={!client||busy}>{busy?'Giriş yapılıyor…':'Giriş yap'}</button></form>{error&&<p role="alert" className="error">{error}</p>}</main>;
 const data=snapshot?.owner===userId?snapshot:null;
 const sessions=data?.sessions??[],subjects=data?.subjects.filter(s=>!s.isArchived)??[];
 const today=new Intl.DateTimeFormat('sv-SE',{year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());
 const todays=sessions.filter(s=>s.effectiveDayDate===today);
 return <main className="shell stack"><header className="header"><div><div className="brand">PEKMEN ONE</div><h1>Çalışma alanı</h1><p className="muted">{session.user.email}</p></div><button className="secondary" onClick={async()=>{if(!client)return;const {error}=await client.auth.signOut({scope:'local'});if(error)setError('Çıkış yapılamadı.');}}>Çıkış yap</button></header><section className="panel stack"><div className="header" style={{marginBottom:0}}><div><h2>Bulut kayıtları</h2><p className="muted">Salt okunur önizleme · Android verilerin değiştirilmez.</p></div><button disabled={loading} onClick={()=>setRevision(v=>v+1)}>{loading?'Okunuyor…':'Yenile'}</button></div>{error&&<p role="alert" className="error">{error}</p>}{!data&&<p className="muted">{loading?'Kayıtlar getiriliyor…':'Henüz veri alınamadı.'}</p>}</section>{data&&<><section className="metrics"><div className="panel"><p className="muted">Bugünkü kayıtlı odak</p><div className="metric">{duration(todays.reduce((a,s)=>a+(s.actualFocusSec??0),0))}</div></div><div className="panel"><p className="muted">Bugünkü oturumlar</p><div className="metric">{todays.length}</div></div><div className="panel"><p className="muted">Aktif dersler</p><div className="metric">{subjects.length}</div></div></section><section className="panel stack"><h2>Dersler</h2>{subjects.length===0?<p className="muted">Henüz eşitlenmiş ders yok.</p>:subjects.map(s=><div key={s.id} className="flex justify-between gap-4 border-b border-white/10 pb-3"><span>{s.title}</span><span className="muted">{duration((s.weeklyGoalMinutes??0)*60)} / hafta</span></div>)}</section></>}</main>;
}
