const CACHE='grid-offline-20261211-v43-network-first';
const ROOT=new URL('./',self.location.href);
const SDK=['firebase-app.js','firebase-auth.js','firebase-firestore.js'].map(x=>'https://www.gstatic.com/firebasejs/13.4.0/'+x);
const SHELL=['index.html','grid_background.jpg','icon-192.png','icon-512.png','manifest.json'].map(x=>new URL(x,ROOT).href);
self.addEventListener('install',e=>e.waitUntil((async()=>{const c=await caches.open(CACHE);await c.addAll([...SHELL,...SDK].map(url=>new Request(url,{cache:"reload"})));await self.skipWaiting()})()));
self.addEventListener('activate',e=>e.waitUntil((async()=>{for(const k of await caches.keys())if(k.startsWith('grid-offline-')&&k!==CACHE)await caches.delete(k);await self.clients.claim()})()));
// Navigation: prefer the current published HTML; keep offline cache as fallback.
self.addEventListener('fetch',e=>{
 const r=e.request,u=new URL(r.url);if(r.method!=='GET')return;
 const nav=r.mode==='navigate'&&u.origin===ROOT.origin&&u.pathname.startsWith(ROOT.pathname);
 const sdk=u.origin==='https://www.gstatic.com'&&u.pathname.startsWith('/firebasejs/13.4.0/');
 const shell=SHELL.includes(u.href);if(!nav&&!sdk&&!shell)return;
 e.respondWith((async()=>{
  const c=await caches.open(CACHE);const key=nav?SHELL[0]:r;
  if(nav){
   const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),3500);
   try{const fresh=await fetch(key,{cache:'no-store',signal:controller.signal});
    if(fresh.ok){try{await c.put(key,fresh.clone())}catch(_){}return fresh}
    const cached=await c.match(key);return cached||fresh;
   }catch(err){const cached=await c.match(key);if(cached)return cached;throw err}
   finally{clearTimeout(timer)}
  }
  const cached=await c.match(key);if(cached)return cached;
  const v=await fetch(key);if(v.ok)try{await c.put(key,v.clone())}catch(_){}return v;
 })());
});
