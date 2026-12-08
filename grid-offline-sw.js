const CACHE='grid-offline-20261208-v4';
const ROOT=new URL('./',self.location.href);
const SDK=['firebase-app.js','firebase-auth.js','firebase-firestore.js'].map(x=>'https://www.gstatic.com/firebasejs/13.4.0/'+x);
const SHELL=['index.html','grid_background.jpg','icon-192.png','icon-512.png','manifest.json'].map(x=>new URL(x,ROOT).href);
self.addEventListener('install',e=>e.waitUntil((async()=>{const c=await caches.open(CACHE);await c.addAll([...SHELL,...SDK].map(url=>new Request(url,{cache:"reload"})));await self.skipWaiting()})()));
self.addEventListener('activate',e=>e.waitUntil((async()=>{for(const k of await caches.keys())if(k.startsWith('grid-offline-')&&k!==CACHE)await caches.delete(k);await self.clients.claim()})()));
self.addEventListener('fetch',e=>{const r=e.request,u=new URL(r.url);if(r.method!=='GET')return;const nav=r.mode==='navigate'&&u.origin===ROOT.origin&&u.pathname.startsWith(ROOT.pathname);const sdk=u.origin==='https://www.gstatic.com'&&u.pathname.startsWith('/firebasejs/13.4.0/');const shell=SHELL.includes(u.href);if(!nav&&!sdk&&!shell)return;e.respondWith((async()=>{const c=await caches.open(CACHE);const key=nav?SHELL[0]:r;const cached=await c.match(key);if(cached){if(nav)e.waitUntil(fetch(key,{cache:'no-cache'}).then(v=>{if(v.ok)return c.put(key,v)}).catch(()=>{}));return cached}const v=await fetch(key);if(v.ok)await c.put(key,v.clone());return v})())});
