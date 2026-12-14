(() => {
  const status=()=>document.getElementById('oyo-boot-status');
  function message(text){const target=status();if(target)target.textContent=text;}
  window.addEventListener('error',event=>{
    const detail=String(event.message||'');
    if(/WebGL|WebAssembly|wasm/i.test(detail))message('تعذر تشغيل محرك العرض. تحقق من دعم المتصفح لـ WebGL2 وWebAssembly ثم أعد المحاولة.');
    else if(event.target?.tagName==='SCRIPT'||event.error)message('تعذر تحميل بعض ملفات أويو. تحقق من الاتصال ثم أعد المحاولة. لم تُحذف بياناتك.');
  },true);
  window.addEventListener('unhandledrejection',()=>message('تعذر إكمال تشغيل أويو. تحقق من الاتصال ثم أعد المحاولة.'));
  setTimeout(()=>message('ما زال أويو يحمّل محرك العرض. عند ضعف الشبكة قد يستغرق التحميل الأول وقتاً أطول.'),15000);
  if(!('serviceWorker' in navigator)||!window.isSecureContext)return;
  let registration,approved=false,checking=false,banner;
  const build=document.querySelector('meta[name="oyo-build"]')?.content;
  function offer(){
    if(!registration?.waiting||!navigator.serviceWorker.controller||banner?.isConnected)return;
    banner=document.createElement('div');banner.setAttribute('role','status');banner.dir='rtl';
    banner.style.cssText='position:fixed;z-index:2147483647;bottom:76px;left:12px;right:12px;max-width:460px;margin:auto;padding:12px;border-radius:12px;background:#fff;border:1px solid #1677ff;color:#1f2937;box-shadow:0 3px 12px #0002;font:14px system-ui;text-align:center';
    const text=document.createElement('div');text.textContent='تحديث جاهز. احفظ أي عملية مفتوحة قبل التحديث.';banner.append(text);
    const button=document.createElement('button');button.textContent='تحديث الآن';button.style.cssText='background:#1677ff;color:white;border:0;border-radius:8px;padding:9px 16px;margin:8px';
    button.onclick=()=>{if(!registration.waiting)return;approved=true;button.disabled=true;registration.waiting.postMessage({type:'SKIP_WAITING'});};banner.append(button);
    const later=document.createElement('button');later.textContent='لاحقاً';later.onclick=()=>banner.remove();banner.append(later);document.body.append(banner);
  }
  navigator.serviceWorker.addEventListener('controllerchange',()=>{if(approved)location.reload();});
  async function check(){
    if(!registration||checking||!navigator.onLine)return;checking=true;
    try{const response=await fetch('/version.txt',{cache:'no-store'});const version=(await response.text()).trim();if(response.ok&&/^[a-f0-9]{40}$/.test(version)&&version!==build)await registration.update();offer();}catch(_){}finally{checking=false;}
  }
  async function start(){
    try{
      registration=await navigator.serviceWorker.register('/sw.js',{scope:'/',updateViaCache:'none'});
      function watch(worker){if(worker)worker.addEventListener('statechange',()=>{if(worker.state==='installed')offer();});}
      watch(registration.installing);registration.addEventListener('updatefound',()=>watch(registration.installing));
      offer();check();setInterval(check,30000);window.addEventListener('online',check);document.addEventListener('visibilitychange',()=>{if(!document.hidden)check();});
    }catch(_){/* App remains usable online; no data is cleared. */}
  }
  if(document.readyState==='complete')start();else window.addEventListener('load',start,{once:true});
})();
