import test from 'node:test';
import assert from 'node:assert/strict';
import {effectiveDay,boundedElapsed,sameWinningPayload} from '../app/domain.ts';
test('logical day rolls over at configured local hour',()=>{
 assert.equal(effectiveDay(new Date(2026,10,29,3,59).getTime(),4),'2026-11-28');
 assert.equal(effectiveDay(new Date(2026,10,29,4,0).getTime(),4),'2026-11-29');
 assert.equal(effectiveDay(new Date(2027,0,1,0,10).getTime(),4),'2026-12-31');
});
test('elapsed duration is capped by countdown and never negative',()=>{
 assert.equal(boundedElapsed(1500,1000,200),200);
 assert.equal(boundedElapsed(500,1000,200),0);
 assert.equal(boundedElapsed(1500,1000,null),500);
});
test('a conflicting server winner is distinguished from a replay',()=>{
 const request={id:'a',title:'New',sync:{version:1}};
 assert.equal(sameWinningPayload({id:'a',title:'New',sync:{version:2}},request),true);
 assert.equal(sameWinningPayload({id:'a',title:'Other'},request),false);
});

import {isPublicSupabaseKey,validatePublicSupabaseConfig} from '../app/public-config.ts';
test('public key guard rejects privileged and malformed credentials',()=>{
 const jwt=role=>'e30.'+Buffer.from(JSON.stringify({role})).toString('base64url')+'.signature';
 assert.equal(isPublicSupabaseKey('sb_publishable_example'),true);
 assert.equal(isPublicSupabaseKey('sb_secret_example'),false);
 assert.equal(isPublicSupabaseKey(jwt('anon')),true);
 assert.equal(isPublicSupabaseKey(jwt('service_role')),false);
 assert.equal(isPublicSupabaseKey('not-a-key'),false);
});

test('build configuration accepts public root origins and rejects unsafe or incomplete inputs',()=>{
 const key='sb_publishable_fixture';
 const root='https://fixture.supabase.co';
 assert.doesNotThrow(()=>validatePublicSupabaseConfig(root,key));
 assert.doesNotThrow(()=>validatePublicSupabaseConfig('http://127.0.0.1:54321',key));
 for(const url of [undefined,'','not-a-url','http://fixture.supabase.co',
   root+'/rest/v1',root+'?q=1',root+'#fragment','https://user:pass@fixture.supabase.co']){
   assert.throws(()=>validatePublicSupabaseConfig(url,key),/Supabase/);
 }
 const jwt='e30.'+Buffer.from(JSON.stringify({role:'service_role'})).toString('base64url')+'.signature';
 for(const bad of [undefined,'','sb_secret_example',jwt]){
   assert.throws(()=>validatePublicSupabaseConfig(root,bad),/public client key/);
 }
});
