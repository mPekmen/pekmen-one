'use client';
import {OneSelect} from './one-select';
import {useState,useEffect} from 'react';
import type {SupabaseClient} from '@supabase/supabase-js';
export const STUDY='01900000-0000-7000-8000-000000000001';
const profiles=[{id:STUDY,label:'Çalışma'},{id:'01900000-0000-7000-8000-000000000002',label:'İş'},{id:'01900000-0000-7000-8000-000000000003',label:'Uyku'},{id:'01900000-0000-7000-8000-000000000004',label:'Kişisel'}];
export type Recovery={owner_user_id:string;revision:number;display_name:string;username:string;daily_goal_minutes:number;weekly_goal_minutes:number;preferred_profile_id:string;purpose:string;categories:string[];first_lesson_id?:string|null;focus_preferences?:{rolloverHour?:number;theme?:string;autoStartBreaks?:boolean;autoStartNextFocus?:boolean;customMinutes?:number;customBreakEnabled?:boolean;weekdayGoals?:Record<string,number>;skillTopicIds?:string[];skillTargets?:Record<string,[number|null,number|null,number|null]>}|null};
export async function readRecovery(client:SupabaseClient,owner:string,signal:AbortSignal):Promise<Recovery|null>{
 const {data,error}=await client.from('pekmen_account_recovery').select('owner_user_id,revision,display_name,username,daily_goal_minutes,weekly_goal_minutes,preferred_profile_id,purpose,categories,first_lesson_id,focus_preferences').eq('owner_user_id',owner).abortSignal(signal).maybeSingle();
 if(error)throw error;
 if(data&&(data.owner_user_id!==owner||!Number.isSafeInteger(data.revision)||data.revision<1))throw Error('Invalid recovery');
 return data as Recovery|null;
}
export async function checkContract(client:SupabaseClient,signal:AbortSignal){
 const {data,error}=await client.rpc('pekmen_sync_capabilities_v1').abortSignal(signal);
 if(error||data?.protocolVersion!==1||data?.recoveryWriteVersion!==2||data?.preferencesVersion!==2)throw Error('Unsupported sync protocol');
}
export function Setup({client,owner,onDone}:{client:SupabaseClient;owner:string;onDone:()=>void}){
 const [name,setName]=useState(''),[username,setUsername]=useState(''),[purpose,setPurpose]=useState('');
 const [daily,setDaily]=useState('30'),[weekly,setWeekly]=useState('150'),[profile,setProfile]=useState(STUDY),[categories,setCategories]=useState<string[]>([STUDY]);
 const [busy,setBusy]=useState(false),[error,setError]=useState('');
 return <main className="setup-page"><div className="wordmark"><span className="mark">P</span>pekmen<span className="accent">/</span>one</div><h1>Çalışma alanını hazırla.</h1><p className="muted">Telefon gerekmiyor. Hesabın ve hedeflerin aynı bulutta saklanır.</p><form className="form-stack" onSubmit={async e=>{
 e.preventDefault();if(busy)return;setError('');const d=Number(daily),w=Number(weekly),u=username.trim().toLowerCase();
 if(!name.trim()||name.trim().length>80||! /^[a-z0-9_]{3,24}$/.test(u)||!purpose.trim()||!categories.length||!Number.isInteger(d)||!Number.isInteger(w)||d<1||d>1440||w<d||w>10080){setError('Bilgilerini ve hedeflerini kontrol et.');return;}
 setBusy(true);
 try{const {data:identity,error:identityError}=await client.auth.getUser();if(identityError||identity.user?.id!==owner)throw Error('Account changed');const {data,error}=await client.rpc('pekmen_write_account_recovery_v2',{expected_revision:0,payload:{display_name:name.trim(),username:u,purpose:purpose.trim(),categories,daily_goal_minutes:d,weekly_goal_minutes:w,preferred_profile_id:profile,first_lesson_id:null,focus_preferences:{theme:'SYSTEM',rolloverHour:4,autoStartBreaks:false,autoStartNextFocus:false,customMinutes:45,customBreakEnabled:false,weekdayGoals:{},skillTopicIds:[]}}});
 if(error)throw error;
 if(!Array.isArray(data)||data.length>1)throw Error('Invalid response');
 if(data.length===1&&data[0].owner_user_id!==owner)throw Error('Invalid owner');
 // Empty result is a concurrent setup; reread rather than overwriting.
 onDone();
 }catch{setError('Kurulum kaydedilemedi. Bağlantını kontrol edip tekrar dene.');}finally{setBusy(false);}
 }}><label>Ad<input required maxLength={80} value={name} onChange={e=>setName(e.target.value)}/></label><label>Kullanıcı adı<input required minLength={3} maxLength={24} pattern="[a-zA-Z0-9_]+" value={username} onChange={e=>setUsername(e.target.value)}/></label><label>Amaç<input required maxLength={120} value={purpose} onChange={e=>setPurpose(e.target.value)}/></label><fieldset><legend>Kategoriler</legend><div className="setup-options">{profiles.map(p=><label key={p.id}><input type="checkbox" checked={categories.includes(p.id)} onChange={e=>setCategories(prev=>e.target.checked?[...prev,p.id]:prev.filter(x=>x!==p.id))}/>{p.label}</label>)}</div></fieldset><div className="setup-goals"><label>Günlük hedef (dk)<input type="number" min={1} max={1440} required value={daily} onChange={e=>setDaily(e.target.value)}/></label><label>Haftalık hedef (dk)<input type="number" min={1} max={10080} required value={weekly} onChange={e=>setWeekly(e.target.value)}/></label></div><label>Varsayılan profil<OneSelect label="Varsayılan profil" value={profile} onChange={e=>setProfile(e.target.value)}>{profiles.map(p=><option key={p.id} value={p.id}>{p.label}</option>)}</OneSelect></label><button className="primary" disabled={busy}>{busy?'Kaydediliyor…':'Kurulumu tamamla'}</button></form>{error&&<p role="alert" className="error">{error}</p>}<button className="auth-link" disabled={busy} onClick={()=>void client.auth.signOut({scope:'local'})}>Çıkış yap</button></main>;
}
