'use client';
import {OneSelect} from './one-select';
import {useEffect,useMemo,useState} from 'react';
import type {SupabaseClient} from '@supabase/supabase-js';
import {BookOpen,BookMarked,Check,CalendarDays,ChevronLeft,ChevronRight,Plus,CloudUpload,Settings2,Archive,Target,BarChart3} from 'lucide-react';
import {motion,useReducedMotion} from 'motion/react';
import {pending,send,saveEntity,discardConflict,type Entity,type Table} from './sync';
import type {Recovery} from './setup';
type Common={client:SupabaseClient;owner:string;onSaved:()=>void};
const day=(d:Date)=>[d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-');
const mins=(n:number)=>n<60?n+' dk':Math.floor(n/60)+' sa'+(n%60?' '+n%60+' dk':'');
const format=(s:number)=>mins(Math.floor(s/60));
const text=(v:FormDataEntryValue|null)=>String(v??'').trim();
const integer=(v:FormDataEntryValue|null)=>Number(v??0);
const statusLabels:Record<string,string>={TODO:'Bekliyor',IN_PROGRESS:'Devam ediyor',MASTERED:'Tamamlandı',OPEN:'Açık',COMPLETED:'Tamamlandı',CANCELLED:'İptal'};
function Feedback({message}:{message:string}){return message?<p role="status" className="auth-notice">{message}</p>:null;}
function useSave({client,owner,onSaved}:Common){
 const [busy,setBusy]=useState(false),[message,setMessage]=useState('');
 const save=async(table:Table,fields:Partial<Entity>,existing?:Entity)=>{
  if(busy)return false;setBusy(true);setMessage('');
  try{const result=await saveEntity(client,owner,table,fields,existing);setMessage(result==='saved'?'Buluta kaydedildi.':result==='queued'?'İşlem yerelde bekliyor. Senkronizasyon bölümünden tekrar gönder.':'Başka cihazdaki sürüm korundu. Yerel değişiklik ayarlardaki senkronizasyon bölümünde saklanıyor.');onSaved();return result!=='conflict';}
  catch{setMessage('İşlem oluşturulamadı. Bekleyen kayıtları ve tarayıcı depolamasını kontrol et.');return false;}finally{setBusy(false);}
 };
 return {busy,message,save};
}
export function QueuePanel({client,owner,onSaved}:Common){
 const [items,setItems]=useState<Awaited<ReturnType<typeof pending>>>([]),[error,setError]=useState(''),[busy,setBusy]=useState(false);
 useEffect(()=>{let active=true;const refresh=async()=>{try{const rows=await pending(owner);if(active)setItems(rows);}catch{if(active)setError('Yerel işlem kuyruğu okunamadı.');}};void refresh();window.addEventListener('pekmen-queue',refresh);window.addEventListener('storage',refresh);return()=>{active=false;window.removeEventListener('pekmen-queue',refresh);window.removeEventListener('storage',refresh);};},[owner]);
 return <div className="section queue-panel"><div className="section-title"><h2><CloudUpload size={18}/> Senkronizasyon</h2><span className="muted">{items.length} bekleyen işlem</span></div>{items.length>0&&<><p className="muted">Bağlantı geldiğinde işlemleri tekrar gönderebilirsin. Aynı işlem kimliği korunur.</p>{items.map(m=><div className="subject-row" key={m.mutationId}><strong>{m.payload.title??'Kayıt'} {m.conflict&&<small className="muted"> · Çakışma</small>}</strong>{m.conflict?<><button className="focus-secondary" onClick={()=>{try{const blob=new Blob([JSON.stringify(m.payload,null,2)],{type:"application/json"});const url=URL.createObjectURL(blob);const link=document.createElement("a");link.href=url;link.download="pekmen-conflict.json";link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);}catch{setError("Yerel değişiklik dışa aktarılamadı.");}}}>Dışa aktar</button><button className="focus-secondary" disabled={busy} onClick={async()=>{if(!window.confirm("Yerel değişiklik silinsin ve sunucudaki kayıt korunsun mu?"))return;try{await discardConflict(owner,m);setError("Yerel çakışma kapatıldı.");}catch{setError("Çakışma kapatılamadı.");}}}>Yerel değişikliği sil</button></>:<button className="focus-secondary" disabled={busy} onClick={async()=>{setBusy(true);setError('');try{const result=await send(client,owner,m);setError(result==='conflict'?'Sunucudaki sürüm korundu.':'İşlem doğrulandı.');onSaved();}catch{setError('Sunucu onayı alınamadı. İşlem korunuyor.');}finally{setBusy(false);}}}>Tekrar gönder</button>}</div>)}</>}{error&&<Feedback message={error}/>}</div>;
}
export function Learning({subjects,books,topics,...common}:{subjects:Entity[];books:Entity[];topics:Entity[]}&Common){
 const [selected,setSelected]=useState(''),[tab,setTab]=useState<'books'|'topics'>('books'),[form,setForm]=useState<'subject'|'book'|'topic'|null>(null),[editing,setEditing]=useState<Entity|null>(null),[archived,setArchived]=useState(false);
 const {busy,message,save}=useSave(common);
 const active=subjects.filter(s=>!!s.isArchived===archived),subject=active.find(s=>s.id===selected)??active[0],sb=books.filter(b=>b.subjectId===subject?.id),st=topics.filter(t=>t.subjectId===subject?.id);
 const start=(f:typeof form,e:Entity|null=null)=>{setEditing(e);setForm(f);};
 return <div className="module-layout"><aside className="section module-side"><div className="section-title"><h2>Dersler</h2><button className="icon-button" aria-label="Yeni ders" onClick={()=>start('subject')}><Plus size={19}/></button></div><button className="auth-link" onClick={()=>{setArchived(v=>!v);setSelected('');}}>{archived?'Aktif dersler':'Arşivi göster'}</button><div className="module-list">{active.map(s=><button key={s.id} className={'module-item '+(subject?.id===s.id?'selected':'')} onClick={()=>{setSelected(s.id);setForm(null);}}><BookOpen size={18}/><span>{s.title}</span></button>)}</div></aside><div className="module-content"><Feedback message={message}/>{form&&<section className="section"><h2>{editing?'Kaydı düzenle':form==='subject'?'Yeni ders':form==='book'?'Yeni kitap':'Yeni konu'}</h2><form key={form+editing?.id} className="form-stack module-form" onSubmit={async e=>{e.preventDefault();const f=new FormData(e.currentTarget);const title=text(f.get('title'));if(!title)return;let ok=false;
 if(form==='subject')ok=await save('learning_subjects',{title,colorHex:editing?.colorHex??0xFF9683F5,weeklyGoalMinutes:integer(f.get('weekly')),dailyGoalMinutes:integer(f.get('daily')),sortOrder:editing?.sortOrder??subjects.length,isArchived:editing?.isArchived??false},editing??undefined);
 else if(subject&&form==='book'){const total=integer(f.get('total')),current=integer(f.get('current'));if(current>total){window.alert('Okunan sayfa toplam sayfayı aşamaz.');return;}ok=await save('learning_books',{title,subjectId:subject.id,author:text(f.get('author'))||null,totalPages:total,currentPage:current,totalChapters:editing?.totalChapters??0,completedChapters:editing?.completedChapters??0,isCompleted:total>0&&current===total},editing??undefined);}
 else if(subject&&form==='topic')ok=await save('learning_topics',{title,subjectId:subject.id,bookId:text(f.get('parent'))?null:text(f.get('book'))||null,parentTopicId:editing?.parentTopicId??(text(f.get('parent'))||null),status:text(f.get('status')),sortOrder:editing?.sortOrder??st.length},editing??undefined);
 if(ok)setForm(null);
 }}><label>Başlık<input name="title" required maxLength={80} defaultValue={editing?.title}/></label>{form==='subject'?<div className="setup-goals"><label>Günlük hedef (dk)<input name="daily" type="number" min={0} max={1440} required defaultValue={editing?.dailyGoalMinutes??0}/></label><label>Haftalık hedef (dk)<input name="weekly" type="number" min={0} max={10080} required defaultValue={editing?.weeklyGoalMinutes??0}/></label></div>:form==='book'?<><label>Yazar<input name="author" maxLength={120} defaultValue={editing?.author??''}/></label><div className="setup-goals"><label>Toplam sayfa<input name="total" type="number" min={0} max={100000} required defaultValue={editing?.totalPages??0}/></label><label>Okunan sayfa<input name="current" type="number" min={0} max={100000} required defaultValue={editing?.currentPage??0}/></label></div></>:<><label>Kitap<OneSelect label="Kitap" name="book" defaultValue={editing?.bookId??''} disabled={!!editing}><option value="">Bağımsız konu</option>{sb.map(b=><option key={b.id} value={b.id}>{b.title}</option>)}</OneSelect>{editing&&<input type="hidden" name="book" value={editing.bookId??''}/>}</label>{!editing&&<label>Üst konu<OneSelect label="Üst konu" name="parent"><option value="">Ana konu</option>{st.filter(t=>!t.bookId&&!t.parentTopicId).map(t=><option key={t.id} value={t.id}>{t.title}</option>)}</OneSelect></label>}<label>Durum<OneSelect label="Durum" name="status" defaultValue={editing?.status??'TODO'}>{['TODO','IN_PROGRESS','MASTERED'].map(s=><option key={s} value={s}>{statusLabels[s]}</option>)}</OneSelect></label></>}<div className="setup-options"><button className="primary" disabled={busy}>Kaydet</button><button type="button" className="focus-secondary" onClick={()=>setForm(null)}>Vazgeç</button></div></form></section>}
 {subject&&<><section className="section module-hero"><div><span className="eyebrow">ÖĞRENME ALANI</span><h2>{subject.title}</h2><p className="muted">{mins(subject.weeklyGoalMinutes??0)} / hafta · {sb.length} kitap · {st.length} konu</p></div><div className="setup-options"><button className="focus-secondary" onClick={()=>start('subject',subject)}>Düzenle</button><button className="focus-secondary" disabled={busy} onClick={()=>void save('learning_subjects',{isArchived:!subject.isArchived},subject)}><Archive size={15}/> {archived?'Geri yükle':'Arşivle'}</button></div></section><div className="module-tabs"><button className={tab==='books'?'selected':''} onClick={()=>setTab('books')}>Kitaplar</button><button className={tab==='topics'?'selected':''} onClick={()=>setTab('topics')}>Konular</button></div><section className="section"><div className="section-title"><h2>{tab==='books'?'Kitap ilerlemesi':'Konu takibi'}</h2>{!archived&&<button className="primary compact" onClick={()=>start(tab==='books'?'book':'topic')}><Plus size={16}/> Ekle</button>}</div>{tab==='books'?(sb.length?sb.map(b=><div className="detail-row" key={b.id}><BookMarked size={20}/><div><strong>{b.title}</strong><p className="muted">{b.author||'Kitap'} · {b.currentPage??0} / {b.totalPages??0} sayfa</p><div className="progress"><div style={{width:(b.totalPages?Math.min(100,(b.currentPage??0)/b.totalPages*100):0)+'%'}}/></div></div><button className="focus-secondary" onClick={()=>start('book',b)}>Düzenle</button></div>):<p className="empty muted">Henüz kitap yok.</p>):(st.length?st.map(t=><div className="detail-row" key={t.id}><Target size={19}/><div><strong>{t.title}</strong><p className="muted">{t.parentTopicId?'Alt konu · ':''}{statusLabels[t.status??'TODO']}</p></div><button className="focus-secondary" onClick={()=>start('topic',t)}>Düzenle</button></div>):<p className="empty muted">Henüz konu yok.</p>)}</section></>}
 {!subject&&!form&&<section className="section empty muted">Başlamak için bir ders oluştur.</section>}</div></div>;
}
export function Planner({tasks,subjects,...common}:{tasks:Entity[];subjects:Entity[]}&Common){
 const [date,setDate]=useState(()=>day(new Date())),[view,setView]=useState<'day'|'week'|'month'|'agenda'>('week'),[editing,setEditing]=useState<Entity|null>(null),[open,setOpen]=useState(false);
 const {busy,message,save}=useSave(common);
 const anchor=new Date(date+'T12:00:00'),start=new Date(anchor);if(view==='week')start.setDate(start.getDate()-(start.getDay()+6)%7);if(view==='month')start.setDate(1);
 const count=view==='week'?7:view==='month'?new Date(anchor.getFullYear(),anchor.getMonth()+1,0).getDate():1;
 const days=Array.from({length:count},(_,i)=>{const d=new Date(start);d.setDate(start.getDate()+i);return d;});
 const shown=tasks.filter(t=>view==='agenda'||(t.dueAtWallMs!=null&&days.some(d=>day(d)===day(new Date(t.dueAtWallMs!))))).sort((a,b)=>(a.dueAtWallMs??Infinity)-(b.dueAtWallMs??Infinity));
 const move=(n:number)=>{const d=new Date(anchor);if(view==='month'){d.setDate(1);d.setMonth(d.getMonth()+n);}else d.setDate(d.getDate()+n*(view==='week'?7:1));setDate(day(d));};
 const localDateTime=(ms:number)=>{const d=new Date(ms);return day(d)+'T'+String(d.getHours()).padStart(2,'0')+':'+String(d.getMinutes()).padStart(2,'0');};
 return <div className="module-stack"><Feedback message={message}/><section className="section"><div className="section-title"><h2><CalendarDays size={19}/> Planlayıcı</h2><button className="primary compact" onClick={()=>{setEditing(null);setOpen(true);}}><Plus size={16}/> Yeni görev</button></div><div className="planner-toolbar"><div className="setup-options"><button className="icon-button" aria-label="Önceki dönem" onClick={()=>move(-1)}><ChevronLeft size={18}/></button><strong>{anchor.toLocaleDateString('tr-TR',{month:'long',year:'numeric'})}</strong><button className="icon-button" aria-label="Sonraki dönem" onClick={()=>move(1)}><ChevronRight size={18}/></button><button className="auth-link" onClick={()=>setDate(day(new Date()))}>Bugün</button></div><div className="module-tabs">{(['day','week','month','agenda'] as const).map(v=><button key={v} className={v===view?'selected':''} onClick={()=>setView(v)}>{{day:'Gün',week:'Hafta',month:'Ay',agenda:'Ajanda'}[v]}</button>)}</div></div>{view!=='agenda'&&<div className={'calendar-grid '+(view==='day'?'single':'')}>{view==='month'&&Array.from({length:(start.getDay()+6)%7},(_,i)=><div key={'empty'+i}/>)}{days.map(d=>{const k=day(d),items=tasks.filter(t=>t.dueAtWallMs!=null&&day(new Date(t.dueAtWallMs))===k);return <button className={'calendar-cell '+(k===day(new Date())?'today':'')} key={k} onClick={()=>{setDate(k);setView('day');}}><small>{d.toLocaleDateString('tr-TR',{weekday:'short'})}</small><strong>{d.getDate()}</strong>{items.slice(0,3).map(t=><span key={t.id}>{t.title}</span>)}{items.length>3&&<small>+{items.length-3} görev</small>}</button>;})}</div>}</section>
 {open&&<section className="section"><h2>{editing?'Görevi düzenle':'Yeni görev'}</h2><form className="form-stack module-form" key={editing?.id??'new'} onSubmit={async e=>{e.preventDefault();const f=new FormData(e.currentTarget),title=text(f.get('title')),due=text(f.get('due')),dueMs=due?new Date(due).getTime():null;if(!title||(dueMs!==null&&!Number.isFinite(dueMs)))return;const ok=await save('planner_tasks',{title,notes:text(f.get('notes'))||null,subjectId:text(f.get('subject'))||null,dueAtWallMs:dueMs,reminderAtWallMs:editing?.reminderAtWallMs??null,recurrenceRule:editing?.recurrenceRule??'NONE',status:editing?.status??'OPEN',completedAtWallMs:editing?.completedAtWallMs??null,priority:integer(f.get('priority'))},editing??undefined);if(ok)setOpen(false);}}><label>Görev<input name="title" required maxLength={120} defaultValue={editing?.title}/></label><label>Not<textarea name="notes" maxLength={1000} defaultValue={editing?.notes??''}/></label><label>Son tarih<input name="due" type="datetime-local" defaultValue={editing?.dueAtWallMs?localDateTime(editing.dueAtWallMs):editing?'':date+'T09:00'}/></label><label>Ders<OneSelect label="Ders" name="subject" defaultValue={editing?.subjectId??''}><option value="">Bağlantı yok</option>{subjects.filter(s=>!s.isArchived||s.id===editing?.subjectId).map(s=><option key={s.id} value={s.id}>{s.title}</option>)}</OneSelect></label><label>Öncelik<OneSelect label="Öncelik" name="priority" defaultValue={editing?.priority??1}><option value={0}>Düşük</option><option value={1}>Normal</option><option value={2}>Yüksek</option></OneSelect></label><div className="setup-options"><button className="primary" disabled={busy}>Kaydet</button><button type="button" className="focus-secondary" onClick={()=>setOpen(false)}>Vazgeç</button></div></form></section>}
 <section className="section"><h2>Görevler · {shown.length}</h2>{shown.length?shown.map(t=><div className="detail-row" key={t.id}><button className={'task-check '+(t.status==='COMPLETED'?'done':'')} aria-label={t.status==='COMPLETED'?'Yeniden aç':'Tamamla'} disabled={busy||t.status==='CANCELLED'||(t.recurrenceRule??'NONE')!=='NONE'} onClick={()=>void save('planner_tasks',{status:t.status==='COMPLETED'?'OPEN':'COMPLETED',completedAtWallMs:t.status==='COMPLETED'?null:Date.now()},t)}>{t.status==='COMPLETED'&&<Check size={16}/>}</button><div><strong>{t.title}</strong><p className="muted">{t.dueAtWallMs?new Date(t.dueAtWallMs).toLocaleString('tr-TR'):'Tarih yok'} · {statusLabels[t.status??'OPEN']} {(t.recurrenceRule??'NONE')!=='NONE'?' · Tekrarlanan görev (Android yönetimi)':''}</p></div><button className="focus-secondary" onClick={()=>{setEditing(t);setOpen(true);}}>Düzenle</button></div>):<p className="empty muted">Bu görünümde görev yok.</p>}</section></div>;
}
export function Insights({sessions,subjects,topics,tasks,recovery}:{sessions:Entity[];subjects:Entity[];topics:Entity[];tasks:Entity[];recovery:Recovery}){
 const [period,setPeriod]=useState(7);
 const [customStart,setCustomStart]=useState(''),[customEnd,setCustomEnd]=useState('');
 const today=new Date();if(today.getHours()<(recovery.focus_preferences?.rolloverHour??4))today.setDate(today.getDate()-1);const from=new Date(today);from.setDate(from.getDate()-period+1);
 const first=period===0?customStart:day(from),last=period===0?customEnd:day(today);
 const validRange=Boolean(first&&last&&first<=last);
 const rows=sessions.filter(s=>validRange&&s.effectiveDayDate&&s.effectiveDayDate>=first&&s.effectiveDayDate<=last),total=rows.reduce((a,s)=>a+(s.actualFocusSec??0),0),breaks=rows.reduce((a,s)=>a+(s.actualBreakSec??0),0),completed=rows.filter(s=>s.status==='COMPLETED');
 const skillIds=recovery.focus_preferences?.skillTopicIds??[];
 const distribution=(list:Entity[],field:'subjectId'|'topicId')=>{
  const totals=new Map<string,number>();
  for(const row of rows){const id=row[field];if(id)totals.set(id,(totals.get(id)??0)+(row.actualFocusSec??0));}
  return list.map(e=>({id:e.id,title:e.title,seconds:totals.get(e.id)??0})).sort((a,b)=>b.seconds-a.seconds);
 };
 function exportDailyTotals(){
  const totals=new Map<string,{focus:number;rest:number;count:number}>();
  for(const row of rows){
   const key=row.effectiveDayDate;
   if(!key||!/^\d{4}-\d{2}-\d{2}$/.test(key))continue;
   const entry=totals.get(key)??{focus:0,rest:0,count:0};
   entry.focus+=row.actualFocusSec??0;entry.rest+=row.actualBreakSec??0;entry.count++;
   totals.set(key,entry);
  }
  const lines=['date,focus_seconds,break_seconds,sessions',...[...totals].sort(([a],[b])=>a.localeCompare(b))
   .map(([date,entry])=>[date,entry.focus,entry.rest,entry.count].join(','))];
  const url=URL.createObjectURL(new Blob([lines.join('\r\n')],{type:'text/csv;charset=utf-8'}));
  const link=document.createElement('a');link.href=url;link.download='pekmen-analytics-'+first+'-'+last+'.csv';
  link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
 }
 return <div className="module-stack"><div className="module-tabs">{[1,7,30,90,0].map(n=><button key={n} className={period===n?'selected':''} aria-pressed={period===n} onClick={()=>{if(n===0&&!customStart){setCustomStart(day(from));setCustomEnd(day(today));}setPeriod(n);}}>{n===0?'Özel aralık':n+' gün'}</button>)}</div>
 {period===0&&<div className="setup-goals"><label>Başlangıç<input type="date" value={customStart} max={customEnd} onChange={e=>setCustomStart(e.target.value)}/></label><label>Bitiş<input type="date" value={customEnd} min={customStart} onChange={e=>setCustomEnd(e.target.value)}/></label>{!validRange&&<p role="alert">Geçerli bir tarih aralığı seç.</p>}</div>}
 <button className="focus-secondary" disabled={!rows.length} onClick={exportDailyTotals}>Günlük toplamları CSV indir</button><div className="metrics">{[['Net odak',format(total)],['Mola',format(breaks)],['Tamamlanan',completed.length]].map(([label,value])=><div key={label}><span className="metric-label">{label}</span><div className="metric">{value}</div></div>)}</div><section className="section"><h2><BarChart3 size={18}/> Ders dağılımı</h2>{distribution(subjects,'subjectId').map(r=><div className="analysis-row" key={r.id}><span>{r.title}</span><strong>{format(r.seconds)}</strong><div className="progress"><div style={{width:(total?r.seconds/total*100:0)+'%'}}/></div></div>)}{!total&&<p className="empty muted">Seçilen dönemde odak kaydı yok.</p>}</section><section className="section"><h2>Beceri dağılımı</h2>{distribution(topics.filter(t=>skillIds.includes(t.id)),'topicId').map(r=><div className="analysis-row" key={r.id}><span>{r.title}</span><strong>{format(r.seconds)}</strong><div className="progress"><div style={{width:(total?r.seconds/total*100:0)+'%'}}/></div></div>)}{!skillIds.length&&<p className="empty muted">Henüz takip edilen beceri yok.</p>}</section><section className="section"><h2>Oturum özeti</h2><p className="muted">Ortalama net odak: {rows.length?format(total/rows.length):'—'} · {rows.filter(s=>s.status==='ABANDONED').length} yarıda bırakılan oturum</p></section></div>;
}
function SkillTargetFields({topic,prefs}:{topic:Entity;prefs:Recovery['focus_preferences']}) {
 const [tracked,setTracked]=useState(prefs?.skillTopicIds?.includes(topic.id)??false);
 return <fieldset className="skill-target-fields"><legend>{topic.title}</legend>
   <label><input type="checkbox" name="skills" value={topic.id} checked={tracked}
     onChange={event=>setTracked(event.target.checked)}/>Takip et</label>
   {['Günlük hedef (dk)','Haftalık hedef (dk)','Öz değerlendirme (1–5)'].map((label,index)=>
    <label key={label}>{label}<input type="number" min="1" max={[1440,10080,5][index]} disabled={!tracked}
      name={'target-'+index+'-'+topic.id} defaultValue={prefs?.skillTargets?.[topic.id]?.[index]??''}/></label>)}
 </fieldset>;
}
const weekdays=["Pazartesi","Salı","Çarşamba","Perşembe","Cuma","Cumartesi","Pazar"];
function readWeekdayGoals(form:FormData) {
 const goals:Record<string,number>={};
 weekdays.forEach((_,i)=>{
  const day=String(i+1),raw=form.get('weekday-'+day);
  if(raw===null||raw==='')return;
  const minutes=Number(raw);
  if(!Number.isInteger(minutes)||minutes<0||minutes>1440)throw Error('Invalid weekday goal');
  goals[day]=minutes;
 });
 return goals;
}
export function AccountSettings({recovery,topics,email,...common}:{recovery:Recovery;topics:Entity[];email:string}&Common){
 const [message,setMessage]=useState(''),[busy,setBusy]=useState(false);
 const prefs=recovery.focus_preferences;
 function readSkillPreferences(form:FormData) {
   const visible = new Set(topics.map(topic => topic.id));
   const skillTopicIds = [...new Set([
     ...form.getAll('skills').map(String),
     ...(prefs?.skillTopicIds ?? []).filter(id => !visible.has(id))
   ])];
   const skillTargets: NonNullable<NonNullable<Recovery['focus_preferences']>['skillTargets']> = {};
   for (const id of skillTopicIds) {
     if (!visible.has(id)) {
       if (prefs?.skillTargets?.[id]) skillTargets[id] = prefs.skillTargets[id];
       continue;
     }
     const values = [1440,10080,5].map((limit,index) => {
       const raw = form.get('target-' + index + '-' + id);
       if (raw === '' || raw === null) return null;
       const value = Number(raw);
       if (!Number.isInteger(value) || value < 1 || value > limit) throw Error('Invalid skill target');
       return value;
     });
     if (values.some(value => value !== null)) skillTargets[id] = [values[0],values[1],values[2]];
   }
   return prefs?.skillTargets || Object.keys(skillTargets).length ? {skillTopicIds,skillTargets} : {skillTopicIds};
 }
 return <div className="module-stack settings-workspace"><section className="section settings-card"><div className="section-title"><div><h2><Settings2 size={18}/> Hesap ve tercihler</h2><p className="muted settings-email">{email}</p></div></div><form className="form-stack module-form settings-form" key={recovery.revision} onSubmit={async e=>{e.preventDefault();if(busy)return;setBusy(true);setMessage('');const f=new FormData(e.currentTarget),d=integer(f.get('daily')),w=integer(f.get('weekly')),username=text(f.get('username')).toLowerCase();try{if(!text(f.get('name'))||!text(f.get('purpose'))||! /^[a-z0-9_]{3,24}$/.test(username)||d<1||w<d||w>10080||d>1440)throw Error('Invalid');const {data:identity,error:identityError}=await common.client.auth.getUser();if(identityError||identity.user?.id!==common.owner)throw Error('Account changed');const {data,error}=await common.client.rpc('pekmen_write_account_recovery_v2',{expected_revision:recovery.revision,payload:{display_name:text(f.get('name')),username,purpose:text(f.get('purpose')),categories:recovery.categories,daily_goal_minutes:d,weekly_goal_minutes:w,preferred_profile_id:recovery.preferred_profile_id,first_lesson_id:recovery.first_lesson_id??null,focus_preferences:{theme:text(f.get('theme')),rolloverHour:integer(f.get('rollover')),autoStartBreaks:prefs?.autoStartBreaks??false,autoStartNextFocus:prefs?.autoStartNextFocus??false,customMinutes:prefs?.customMinutes??45,customBreakEnabled:prefs?.customBreakEnabled??false,weekdayGoals:readWeekdayGoals(f),...readSkillPreferences(f)}}});if(error||!Array.isArray(data)||data.length>1||(data.length===1&&data[0].owner_user_id!==common.owner))throw Error('Invalid');setMessage(data.length?'Ayarlar kaydedildi.':'Başka cihazda ayarlar değişmiş. Güncel sürüm yeniden yükleniyor.');common.onSaved();}catch{setMessage('Ayarlar kaydedilemedi. Değerleri ve bağlantını kontrol et.');}finally{setBusy(false);}}}><fieldset className="settings-group"><legend>Profil</legend><p className="muted">Hesap kimliğin Android ve web üzerinde ortaktır.</p><div className="setup-goals"><label>Ad<input name="name" required maxLength={80} defaultValue={recovery.display_name}/></label><label>Kullanıcı adı<input name="username" required pattern="[a-zA-Z0-9_]{3,24}" defaultValue={recovery.username}/></label></div><label>Amaç<input name="purpose" required maxLength={200} defaultValue={recovery.purpose}/></label></fieldset><fieldset className="settings-group"><legend>Çalışma hedefleri</legend><p className="muted">Günlük ve haftalık net odak hedeflerin.</p><div className="setup-goals"><label>Günlük hedef (dk)<input name="daily" type="number" min={1} max={1440} required defaultValue={recovery.daily_goal_minutes}/></label><label>Haftalık hedef (dk)<input name="weekly" type="number" min={1} max={10080} required defaultValue={recovery.weekly_goal_minutes}/></label></div><details><summary>Güne özel hedefler</summary><p className="muted">Boş bıraktığın günlerde günlük hedef geçerlidir. Dinlenme günü için 0 gir.</p><div className="setup-goals">{weekdays.map((name,i)=><label key={name}>{name} (dk)<input type="number" min="0" max="1440" name={"weekday-"+(i+1)} defaultValue={prefs?.weekdayGoals?.[i+1]??""}/></label>)}</div></details></fieldset><fieldset className="settings-group"><legend>Görünüm ve zaman</legend><div className="setup-goals"><label>Tema<OneSelect label="Tema" name="theme" defaultValue={prefs?.theme??'SYSTEM'}><option value="SYSTEM">Sistem</option><option value="DARK">Koyu</option><option value="LIGHT">Açık</option></OneSelect></label><label>Gün başlangıcı (saat)<input name="rollover" type="number" min={0} max={12} required defaultValue={prefs?.rolloverHour??4}/></label></div><p className="muted">Bu saatten önce başlayan oturumlar önceki güne yazılır.</p></fieldset><fieldset className="settings-group"><legend>Takip edilen beceriler</legend>{!topics.length&&<p className="muted">Öğrenme ekranında konu oluşturduğunda burada görünecek.</p>}<div className="setup-options">{topics.map(t=><SkillTargetFields key={t.id} topic={t} prefs={prefs}/>)}</div></fieldset><div className="settings-save"><p className="muted">Değişiklikler ortak hesabına kaydedilir.</p><button className="primary" disabled={busy}>{busy?"Kaydediliyor…":"Ayarları kaydet"}</button></div></form><Feedback message={message}/></section><QueuePanel {...common}/></div>;
}
