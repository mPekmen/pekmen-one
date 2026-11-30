import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';

test('shell worker leaves callbacks, authenticated requests and API traffic to the network',async()=>{
  const listeners = {};
  const source = readFileSync(new URL('../scripts/shell-worker.js',import.meta.url),'utf8');
  const origin = 'https://example.test';
  vm.runInNewContext(source,{paths:['/','/_next/static/a.js'],cacheName:'fixture',URL,
    self:{location:{origin},addEventListener:(name,callback)=>listeners[name]=callback},
    caches:{open:async()=>({match:async()=>new Response('fixture')})}});
  for (const [url,options,handled] of [
    ['/',{},true],['/_next/static/a.js',{},true],['/?code=fixture',{},false],['/auth/pekmen-one',{},false],
    ['/.well-known/assetlinks.json',{},false],['/rest/v1/data',{},false],
    ['https://remote.test/',{},false],['/',{method:'POST'},false],['/',{headers:{authorization:'fixture'}},false],
  ]) {
    let result;
    listeners.fetch({request:new Request(new URL(url,origin),options),respondWith:promise=>{result=promise}});
    assert.equal(Boolean(result),handled,url);
    if(result)assert.equal(await (await result).text(),'fixture');
  }
});
