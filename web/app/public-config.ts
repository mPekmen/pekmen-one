// A public browser build must never be configured with a privileged key.
// This is a runtime guard, not a substitute for checking the build environment.
export function isPublicSupabaseKey(key:string){
 if(/^sb_publishable_[A-Za-z0-9_-]+$/.test(key))return true;
 if(!/^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(key))return false;
 try{const payload=JSON.parse(atob(key.split('.')[1].replace(/-/g,'+').replace(/_/g,'/')));return payload.role==='anon';}catch{return false;}
}

/** Validate before Next.js embeds NEXT_PUBLIC values. Errors never echo credentials. */
export function validatePublicSupabaseConfig(url:string|undefined,key:string|undefined){
 if(!url||!key||!isPublicSupabaseKey(key))throw Error('A Supabase URL and public client key are required.');
 let origin:URL;
 try{origin=new URL(url);}catch{throw Error('Invalid public Supabase origin.');}
 const local=['localhost','127.0.0.1','[::1]'].includes(origin.hostname);
 if((origin.protocol!=='https:'&&!(local&&origin.protocol==='http:'))||
    origin.username||origin.password||origin.pathname!=='/'||origin.search||origin.hash)
  throw Error('Invalid public Supabase origin.');
}
