'use client';
import {sameWinningPayload} from './domain';
import type {SupabaseClient} from '@supabase/supabase-js';
export type Meta={ownerUserId:string;createdAtMs:number;clientUpdatedAtMs:number;serverUpdatedAtMs?:number|null;deletedAtMs?:number|null;version:number};
export type Entity={id:string;kind:string;sync:Meta;title?:string;subjectId?:string|null;bookId?:string|null;parentTopicId?:string|null;status?:string;isArchived?:boolean;weeklyGoalMinutes?:number;dailyGoalMinutes?:number;colorHex?:number;sortOrder?:number;author?:string|null;totalPages?:number;currentPage?:number;totalChapters?:number;completedChapters?:number;isCompleted?:boolean;notes?:string|null;dueAtWallMs?:number|null;reminderAtWallMs?:number|null;recurrenceRule?:string;completedAtWallMs?:number|null;priority?:number;actualFocusSec?:number;actualBreakSec?:number;effectiveDayDate?:string;topicId?:string|null;profileId?:string;focusRating?:number|null;reflectionNote?:string|null;customName?:string|null;workMinutes?:number;shortBreakMinutes?:number;longBreakMinutes?:number;cyclesBeforeLongBreak?:number;defaultMode?:string};
const kinds={learning_subjects:'learning_subject',learning_books:'learning_book',learning_topics:'learning_topic',planner_tasks:'planner_task'} as const;
export type Table=keyof typeof kinds;
type Mutation={mutationId:string;entityTable:Table;entityId:string;opType:'UPSERT';baseVersion:number;clientUpdatedAtMs:number;payload:Entity;conflict?:true};
const prefix=(owner:string)=>'pekmen.pending.v1.'+owner+'.';
function legacyPending(owner:string):Mutation[]{
 const out:Mutation[]=[];
 for(let i=0;i<localStorage.length;i++){const k=localStorage.key(i);if(k?.startsWith(prefix(owner))){const m=JSON.parse(localStorage.getItem(k)??'null') as Mutation;if(!m||m.payload?.sync?.ownerUserId!==owner||m.entityId!==m.payload.id||k!==prefix(owner)+m.entityId||kinds[m.entityTable]!==m.payload.kind)throw Error('Invalid queue');out.push(m);}}
 return out;
}
async function queueTransaction<T>(mode:IDBTransactionMode,action:(store:IDBObjectStore,done:(value:T)=>void)=>void):Promise<T> {
 const db = await new Promise<IDBDatabase>((resolve,reject)=>{
  const open=indexedDB.open('pekmen-outbox',1);
  open.onupgradeneeded=()=>{
   const store=open.result.createObjectStore('mutations',{keyPath:['payload.sync.ownerUserId','entityId']});
   store.createIndex('owner','payload.sync.ownerUserId');
  };
  open.onsuccess=()=>resolve(open.result);
  open.onerror=()=>reject(open.error);
 });
 try {
  return await new Promise<T>((resolve,reject)=>{
   let result:T;
   const tx=db.transaction('mutations',mode);
   tx.oncomplete=()=>resolve(result);
   tx.onabort=()=>reject(tx.error??Error('Queue transaction aborted'));
   action(tx.objectStore('mutations'),value=>{result=value;});
  });
 } finally {db.close();}
}

async function migrateQueue(owner:string) {
 for(const m of legacyPending(owner)){
  const imported=await queueTransaction<boolean>('readwrite',(store,done)=>{
   const read=store.get([owner,m.entityId]);
   read.onsuccess=()=>{
    if(!read.result)store.add(m);
    done(!read.result||read.result.mutationId===m.mutationId);
   };
  });
  if(!imported)throw Error('Concurrent legacy queue entry');
  const key=prefix(owner)+m.entityId;
  if(JSON.parse(localStorage.getItem(key)??'null')?.mutationId===m.mutationId)localStorage.removeItem(key);
 }
}

export async function pending(owner:string):Promise<Mutation[]> {
 await migrateQueue(owner);
 return queueTransaction('readonly',(store,done)=>{
  const request=store.index('owner').getAll(owner);
  request.onsuccess=()=>done(request.result);
 });
}
function changed(){
 window.dispatchEvent(new Event('pekmen-queue'));
 try{localStorage.setItem('pekmen.queue.updated',crypto.randomUUID());}catch{}
}

export async function enqueue(owner:string,table:Table,fields:Partial<Entity>,existing?:Entity){
 await migrateQueue(owner);
 if(existing&&existing.sync.ownerUserId!==owner)throw Error('Invalid owner');
 const id=existing?.id??crypto.randomUUID(),now=Date.now();
 const payload={...existing,...fields,id,kind:kinds[table],sync:{ownerUserId:owner,createdAtMs:existing?.sync.createdAtMs??now,clientUpdatedAtMs:now,serverUpdatedAtMs:existing?.sync.serverUpdatedAtMs??null,deletedAtMs:null,version:existing?.sync.version??1}};
 const m:Mutation={mutationId:crypto.randomUUID(),entityTable:table,entityId:id,opType:'UPSERT',baseVersion:existing?.sync.version??0,clientUpdatedAtMs:now,payload};
 await queueTransaction<void>('readwrite',store=>{store.add(m);});
 changed();return m;
}
export async function send(client:SupabaseClient,owner:string,m:Mutation):Promise<'saved'|'conflict'>{
 if(m.conflict)return 'conflict';
 const {data:identity,error:identityError}=await client.auth.getUser();
 if(identityError||identity.user?.id!==owner||m.payload.sync.ownerUserId!==owner)throw Error('Account changed');
 const {data,error}=await client.rpc('pekmen_sync_push_v1',{request:{mutations:[m]}});const a=data?.results?.[0];
 if(error||a?.accepted!==true||a.mutationId!==m.mutationId||a.entityId!==m.entityId||a.entityTable!==m.entityTable)throw Error('Unconfirmed write');
 const w=a.winningPayload as Entity|null|undefined;
 if(w&&(w.id!==m.entityId||w.sync?.ownerUserId!==owner))throw Error('Invalid acknowledgement');
 const conflict=!!w&&(w.sync.deletedAtMs!=null||!sameWinningPayload(w as unknown as Record<string,unknown>,m.payload as unknown as Record<string,unknown>));
 await queueTransaction<void>('readwrite',store=>{
  const key=[owner,m.entityId];
  const read=store.get(key);
  read.onsuccess=()=>{
   if(read.result?.mutationId!==m.mutationId)return;
   if(conflict)store.put({...read.result,conflict:true});else store.delete(key);
  };
 });
 changed();return conflict?'conflict':'saved';
}
export async function discardConflict(owner:string,m:Mutation){
 if(m.payload.sync.ownerUserId!==owner||!m.conflict)throw Error('Invalid conflict');
 await queueTransaction<void>('readwrite',store=>{
  const key=[owner,m.entityId],request=store.get(key);
  request.onsuccess=()=>{
   if(request.result?.mutationId!==m.mutationId||!request.result.conflict){store.transaction.abort();return;}
   store.delete(key);
  };
 });
 changed();
}
export async function saveEntity(client:SupabaseClient,owner:string,table:Table,fields:Partial<Entity>,existing?:Entity){
 const m=await enqueue(owner,table,fields,existing);
 try{return await send(client,owner,m);}catch{return 'queued' as const;}
}
