'use client';
import {sameWinningPayload} from './domain';
import type {SupabaseClient} from '@supabase/supabase-js';
export type Meta={ownerUserId:string;createdAtMs:number;clientUpdatedAtMs:number;serverUpdatedAtMs?:number|null;deletedAtMs?:number|null;version:number};
export type Entity={id:string;kind:string;sync:Meta;title?:string;subjectId?:string|null;bookId?:string|null;parentTopicId?:string|null;status?:string;isArchived?:boolean;weeklyGoalMinutes?:number;dailyGoalMinutes?:number;colorHex?:number;sortOrder?:number;author?:string|null;totalPages?:number;currentPage?:number;totalChapters?:number;completedChapters?:number;isCompleted?:boolean;notes?:string|null;dueAtWallMs?:number|null;reminderAtWallMs?:number|null;recurrenceRule?:string;completedAtWallMs?:number|null;priority?:number;actualFocusSec?:number;actualBreakSec?:number;effectiveDayDate?:string;topicId?:string|null;profileId?:string;focusRating?:number|null;reflectionNote?:string|null;customName?:string|null;workMinutes?:number;shortBreakMinutes?:number;longBreakMinutes?:number;cyclesBeforeLongBreak?:number;defaultMode?:string};
const kinds={learning_subjects:'learning_subject',learning_books:'learning_book',learning_topics:'learning_topic',planner_tasks:'planner_task'} as const;
export type Table=keyof typeof kinds;
type Mutation={mutationId:string;entityTable:Table;entityId:string;opType:'UPSERT';baseVersion:number;clientUpdatedAtMs:number;payload:Entity;conflict?:true};
const prefix=(owner:string)=>'pekmen.pending.v1.'+owner+'.';
export function pending(owner:string):Mutation[]{
 const out:Mutation[]=[];
 for(let i=0;i<localStorage.length;i++){const k=localStorage.key(i);if(k?.startsWith(prefix(owner))){const m=JSON.parse(localStorage.getItem(k)??'null') as Mutation;if(!m||m.payload?.sync?.ownerUserId!==owner||m.entityId!==m.payload.id||k!==prefix(owner)+m.entityId||kinds[m.entityTable]!==m.payload.kind)throw Error('Invalid queue');out.push(m);}}
 return out;
}
function changed(){window.dispatchEvent(new Event('pekmen-queue'));}
export function enqueue(owner:string,table:Table,fields:Partial<Entity>,existing?:Entity){
 if(existing&&existing.sync.ownerUserId!==owner)throw Error('Invalid owner');
 const id=existing?.id??crypto.randomUUID(),key=prefix(owner)+id,now=Date.now();
 if(localStorage.getItem(key))throw Error('Bu kayıt için bekleyen işlem var.');
 const payload={...existing,...fields,id,kind:kinds[table],sync:{ownerUserId:owner,createdAtMs:existing?.sync.createdAtMs??now,clientUpdatedAtMs:now,serverUpdatedAtMs:existing?.sync.serverUpdatedAtMs??null,deletedAtMs:null,version:existing?.sync.version??1}};
 const m:Mutation={mutationId:crypto.randomUUID(),entityTable:table,entityId:id,opType:'UPSERT',baseVersion:existing?.sync.version??0,clientUpdatedAtMs:now,payload};
 localStorage.setItem(key,JSON.stringify(m));changed();return m;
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
 const key=prefix(owner)+m.entityId;
 const current=JSON.parse(localStorage.getItem(key)??'null') as Mutation|null;
 if(current?.mutationId===m.mutationId){if(conflict)localStorage.setItem(key,JSON.stringify({...current,conflict:true}));else localStorage.removeItem(key);}
 changed();return conflict?'conflict':'saved';
}
export function discardConflict(owner:string,m:Mutation){
 if(m.payload.sync.ownerUserId!==owner||!m.conflict)throw Error('Invalid conflict');
 const key=prefix(owner)+m.entityId;
 const current=JSON.parse(localStorage.getItem(key)??'null') as Mutation|null;
 if(current?.mutationId!==m.mutationId||!current.conflict)throw Error('Conflict changed');
 localStorage.removeItem(key);changed();
}
export async function saveEntity(client:SupabaseClient,owner:string,table:Table,fields:Partial<Entity>,existing?:Entity){
 const m=enqueue(owner,table,fields,existing);
 try{return await send(client,owner,m);}catch{return 'queued' as const;}
}
