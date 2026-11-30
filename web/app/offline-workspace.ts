import type {Recovery} from './setup';
import type {Entity} from './sync';

export type WorkspaceSnapshot = {
  owner:string;
  sessions:Entity[];
  subjects:Entity[];
  books:Entity[];
  topics:Entity[];
  tasks:Entity[];
  profiles:Entity[];
};

type CachedWorkspace = {owner:string; recovery:Recovery; snapshot:WorkspaceSnapshot};
const tables = ['sessions','subjects','books','topics','tasks','profiles'] as const;

function belongsTo(row:CachedWorkspace,owner:string) {
  return row.owner === owner && row.recovery?.owner_user_id === owner && row.snapshot?.owner === owner &&
    tables.every(table => Array.isArray(row.snapshot[table]) &&
      row.snapshot[table].every(entity => entity.sync?.ownerUserId === owner));
}

async function database():Promise<IDBDatabase> {
  return new Promise((resolve,reject) => {
    const request = indexedDB.open('pekmen-workspace',1);
    request.onupgradeneeded = () => request.result.createObjectStore('snapshots',{keyPath:'owner'});
    request.onerror = () => reject(request.error);
    request.onsuccess = () => resolve(request.result);
  });
}

export async function cacheWorkspace(row:CachedWorkspace) {
  if (!belongsTo(row,row.owner)) throw Error('Invalid account snapshot');
  const db = await database();
  try {
    await new Promise<void>((resolve,reject) => {
      const tx = db.transaction('snapshots','readwrite');
      tx.oncomplete = () => resolve();
      tx.onabort = () => reject(tx.error);
      tx.objectStore('snapshots').put(row);
    });
  } finally { db.close(); }
}

export async function offlineWorkspace(owner:string):Promise<CachedWorkspace|null> {
  const db = await database();
  try {
    return await new Promise((resolve,reject) => {
      const request = db.transaction('snapshots').objectStore('snapshots').get(owner);
      request.onerror = () => reject(request.error);
      request.onsuccess = () => resolve(request.result && belongsTo(request.result,owner) ? request.result : null);
    });
  } finally { db.close(); }
}
