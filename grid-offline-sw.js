const CACHE='grid-offline-20261211-v45-network-first';
const ROOT=new URL('./',self.location.href);
const SDK=['firebase-app.js','firebase-auth.js','firebase-firestore.js'].map(x=>'https://www.gstatic.com/firebasejs/13.4.0/'+x);
const SHELL=['index.html','grid_background.jpg','icon-192.png','icon-512.png','manifest.json'].map(x=>new URL(x,ROOT).href);
// Reuse installed v45 pages. Optional assets cannot block activation.
self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));

const INDEX=SHELL[0];
async function load(c,key,queue){
 const response=await fetch(key,{cache:'no-cache'});
 if(response.status===200 && !response.redirected &&
   (key!==INDEX || response.headers.get('content-type')?.includes('text/html'))){
   const write=c.put(key,response.clone()).catch(err=>console.warn('GRID cache',err));
   if(queue)queue.push(write);else await write;
 }
 return response;
}
async function warm(c,key){
 if(!await c.match(key))await load(c,key);
}
self.addEventListener('fetch',e=>{
 const r=e.request;
 if(r.method!=='GET'||r.headers.has('range'))return;
 const url=new URL(r.url);
 const page=url.origin===ROOT.origin &&
  (url.pathname===ROOT.pathname||url.pathname===new URL(INDEX).pathname)
  && (r.mode==='navigate'||url.href===INDEX);
 if(!page&&!SHELL.includes(url.href)&&!SDK.includes(url.href))return;
 const key=page?INDEX:url.href;
 const work=(async()=>{
   let c,hit;
   try{c=await caches.open(CACHE);hit=await c.match(key)}
   catch{return {response:fetch(r)}}
   const background=[];
   if(page){
     if(hit)background.push(load(c,INDEX));
     else background.push(...SDK.map(k=>warm(c,k)));
   }
   const response=hit||load(c,key,background);
   return {response,done:Promise.resolve(response).then(()=>Promise.allSettled(background))};
 })();
 e.respondWith(work.then(x=>x.response));
 e.waitUntil(work.then(x=>x.done));
});
// A first visit is already in progress when the worker takes control.
self.addEventListener('activate',e=>{
 e.waitUntil(self.clients.claim());
 // Best effort only: never hold activation open for a slow network.
 void (async()=>{
 try{
  const c=await caches.open(CACHE);
  await Promise.allSettled([INDEX,...SDK].map(k=>warm(c,k)));
  await Promise.allSettled(SHELL.slice(1).map(k=>warm(c,k)));
 }catch{}
})();});
