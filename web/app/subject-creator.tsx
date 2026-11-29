'use client';
import {useRef,useState} from 'react';
import type {SupabaseClient} from '@supabase/supabase-js';
import {Plus} from 'lucide-react';
type Mutation={mutationId:string;entityTable:'learning_subjects';entityId:string;opType:'UPSERT';baseVersion:number;clientUpdatedAtMs:number;payload:Record<string,unknown>};
export function SubjectCreator({client,owner,onSaved}:{client:SupabaseClient;owner:string;onSaved:()=>void}){
 const [open,setOpen]=useState(false),[title,setTitle]=useState(''),[daily,setDaily]=useState('0'),[weekly,setWeekly]=useState('0'),[busy,setBusy]=useState(false),[error,setError]=useState('');
 const pending=useRef<Mutation|null>(null);
 const [retry,setRetry]=useState(false);
 return <div className="subject-create">{!open?<button className="primary" onClick={()=>setOpen(true)}><Plus size={17}/> Yeni ders</button>:<form className="form-stack" onSubmit={async e=>{
 e.preventDefault();if(busy)return;setError('');const d=Number(daily),w=Number(weekly);
 if(!title.trim()||title.trim().length>80||!Number.isInteger(d)||!Number.isInteger(w)||d<0||d>1440||w<0||w>10080){setError('Ders adı ve hedefleri kontrol et.');return;}
 setBusy(true);
 try{
 const {data:identity,error:identityError}=await client.auth.getUser();
 if(identityError||identity.user?.id!==owner)throw Error('Account changed');
 const now=Date.now(),id=crypto.randomUUID();
 const mutation=pending.current??{mutationId:crypto.randomUUID(),entityTable:'learning_subjects',entityId:id,opType:'UPSERT',baseVersion:0,clientUpdatedAtMs:now,payload:{kind:'learning_subject',id,title:title.trim(),colorHex:0xFF9683F5,weeklyGoalMinutes:w,dailyGoalMinutes:d,sortOrder:0,isArchived:false,sync:{ownerUserId:owner,createdAtMs:now,clientUpdatedAtMs:now,serverUpdatedAtMs:null,deletedAtMs:null,version:1}}};
 pending.current=mutation;setRetry(true);
 const {data,error}=await client.rpc('pekmen_sync_push_v1',{request:{mutations:[mutation]}});
 const ack=data?.results?.[0];
 if(error||ack?.accepted!==true||ack.mutationId!==mutation.mutationId||ack.entityId!==mutation.entityId||ack.entityTable!=='learning_subjects')throw Error('Unconfirmed write');
 if(ack.winningPayload&&(ack.winningPayload.id!==mutation.entityId||ack.winningPayload.sync?.ownerUserId!==owner||ack.winningPayload.sync?.deletedAtMs!=null||ack.winningPayload.title!==mutation.payload.title||ack.winningPayload.dailyGoalMinutes!==mutation.payload.dailyGoalMinutes||ack.winningPayload.weeklyGoalMinutes!==mutation.payload.weeklyGoalMinutes)){pending.current=null;setRetry(false);onSaved();setError('Sunucudaki kayıt farklı. Liste yenilendi; tekrar kontrol et.');return;}
 pending.current=null;setRetry(false);setOpen(false);setTitle('');setDaily('0');setWeekly('0');onSaved();
 }catch{setError('Kayıt onayı alınamadı. Aynı isteği tekrar deneyebilirsin. Sayfayı kapatmadan önce işlemi doğrula.');}finally{setBusy(false);}
 }}><label>Ders adı<input required maxLength={80} disabled={busy||retry} value={title} onChange={e=>setTitle(e.target.value)}/></label><div className="setup-goals"><label>Günlük hedef (dk)<input type="number" min={0} max={1440} required disabled={busy||retry} value={daily} onChange={e=>setDaily(e.target.value)}/></label><label>Haftalık hedef (dk)<input type="number" min={0} max={10080} required disabled={busy||retry} value={weekly} onChange={e=>setWeekly(e.target.value)}/></label></div><div className="setup-options"><button className="primary" disabled={busy}>{busy?'Kaydediliyor…':retry?'Aynı isteği tekrar dene':'Dersi kaydet'}</button><button type="button" className="auth-link" disabled={busy||retry} onClick={()=>setOpen(false)}>Vazgeç</button></div>{error&&<p role="alert" className="error">{error}</p>}</form>}</div>;
}
