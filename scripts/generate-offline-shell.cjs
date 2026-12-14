// Package one exact Compose distribution into a content-addressed static release.
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const [rootArg, sha, template] = process.argv.slice(2);
if (!rootArg || !/^[a-f0-9]{40}$/.test(sha || '') || !template) throw Error('Invalid build arguments');
const root = path.resolve(rootArg);
const hash = bytes => crypto.createHash('sha256').update(bytes).digest('hex');
function walk(dir) {
  return fs.readdirSync(dir,{withFileTypes:true}).flatMap(entry => {
    const full=path.join(dir,entry.name);
    return entry.isDirectory()?walk(full):entry.isFile()?[full]:[];
  });
}
const rel = file => path.relative(root,file).split(path.sep).join('/');
const excluded = new Set(['index.html','sw.js','_headers','version.txt','release.json']);
const files=walk(root).map(rel).filter(n=>!excluded.has(n)&&!n.startsWith('release/')&&!n.endsWith('.map')).sort();
const original=fs.readFileSync(path.join(root,'index.html'),'utf8');
if (original.includes('name="oyo-build"') || fs.existsSync(path.join(root,'release'))) throw Error('Use a fresh Gradle distribution, not a previously packaged output');
if (!files.includes('webApp.js') || !files.includes('styles.css') || !files.some(n=>n.endsWith('.wasm'))) throw Error('Incomplete Compose distribution');
const list=files.map(name=>({name,hash:hash(fs.readFileSync(path.join(root,name)))}));
const release=hash(JSON.stringify(list)).slice(0,32);
const prefix='/release/'+release+'/';
const items=list.map(({name,hash})=>({url:prefix+name.split('/').map(encodeURIComponent).join('/'),hash}));
const assetDir=path.join(root,'release',release);
for(const name of files){const to=path.join(assetDir,name);fs.mkdirSync(path.dirname(to),{recursive:true});fs.renameSync(path.join(root,name),to);}
let index=original.replace(/<head\s*>/i,`<head>\n    <base href="${prefix}">\n    <meta name="oyo-build" content="${sha}">`);
if(index===original)throw Error('Missing HTML head');
fs.writeFileSync(path.join(root,'index.html'),index);
fs.writeFileSync(path.join(root,'version.txt'),sha+'\n');
fs.writeFileSync(path.join(root,'release.json'),JSON.stringify({commit:sha,release,assets:items}));
fs.writeFileSync(path.join(root,'sw.js'),`const BUILD_COMMIT=${JSON.stringify(sha)};\nconst RELEASE=${JSON.stringify(release)};\nconst PRECACHE=${JSON.stringify(items)};\n`+fs.readFileSync(template,'utf8'));
// No wildcard Cache-Control on the whole site: Cloudflare joins overlapping values.
fs.writeFileSync(path.join(root,'_headers'),`/*\n  X-Content-Type-Options: nosniff\n  X-Robots-Tag: noindex, nofollow\n/release/*\n  Cache-Control: public, max-age=31536000, immutable\n/\n  Cache-Control: no-cache\n/index.html\n  Cache-Control: no-cache\n/sw.js\n  Cache-Control: no-cache\n/version.txt\n  Cache-Control: no-store\n/release.json\n  Cache-Control: no-store\n/favicon.ico\n  Cache-Control: public, max-age=86400\n`);
if(files.includes('favicon.ico'))fs.copyFileSync(path.join(assetDir,'favicon.ico'),path.join(root,'favicon.ico'));
console.log('OYO static release',release,items.length,'assets');
