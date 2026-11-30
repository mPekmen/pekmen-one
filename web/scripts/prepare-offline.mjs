import {readdir,readFile,writeFile,appendFile} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {join,relative,sep} from 'node:path';

const output = 'out';
async function list(dir) {
  const entries = await readdir(dir,{withFileTypes:true});
  const paths = await Promise.all(entries.map(entry => {
    const path = join(dir,entry.name);
    return entry.isDirectory() ? list(path) : [path];
  }));
  return paths.flat();
}
const assets = (await list(join(output,'_next','static'))).map(path => '/' + relative(output,path).split(sep).join('/'));
const paths = ['/','/manifest.webmanifest','/icon-192.png','/icon-512.png',...assets].sort();
const hash = createHash('sha256');
for(const path of paths) hash.update(await readFile(join(output,path==='/'?'index.html':path.slice(1))));
const name = 'pekmen-shell-' + hash.digest('hex').slice(0,20);
const source = await readFile(new URL('./shell-worker.js',import.meta.url),'utf8');
await writeFile(join(output,'sw.js'), 'const cacheName='+JSON.stringify(name)+';\nconst paths='+JSON.stringify(paths)+';\n'+source);
const html = await readFile(join(output,'index.html'),'utf8');
const hashes = [...html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/gi)]
  .filter(match => !/\bsrc=/i.test(match[1]) && match[2])
  .map(match => "'sha256-" + createHash('sha256').update(match[2]).digest('base64') + "'");
// Next loads the public deployment URL from the build environment or .env.local.
const {default:nextEnv}=await import('@next/env');
nextEnv.loadEnvConfig(process.cwd());
const backend=process.env.NEXT_PUBLIC_SUPABASE_URL ? new URL(process.env.NEXT_PUBLIC_SUPABASE_URL) : null;
if(backend && backend.protocol!=='https:' && !['localhost','127.0.0.1','[::1]'].includes(backend.hostname))
  throw Error('Invalid public backend origin');
const connections=backend ? [backend.origin,backend.origin.replace(/^http/,'ws')].join(' ') : '';
const policy = "default-src 'self'; script-src 'self' " + [...new Set(hashes)].join(' ') +
  "; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self' " + connections + "; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";
await appendFile(join(output,'_headers'), '\n/\n  Content-Security-Policy: '+policy+'\n/index.html\n  Content-Security-Policy: '+policy+'\n/sw.js\n  Cache-Control: no-cache\n');
