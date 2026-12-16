globalThis.oyoOpenConnect = async () => {
  // Keep the in-memory ledger keys in the app when opening the account center.
  let other
  try {
    other = window.open('about:blank','_blank')
    if (other) other.opener = null
  } catch {}
  try {
    const response = await fetch('/connect/ready', {cache:'no-store',signal:AbortSignal.timeout(8000)})
    if (response.ok && response.headers.get('X-Oyo-Connect') === '1') {
      if (other && !other.closed) other.location.replace('/connect/')
      else location.assign('/connect/')
      return
    }
  } catch {}
  if(other && !other.closed) other.close()
  alert('خدمة OYO Connect غير متاحة على هذا الموقع حاليًا. تحقق من ربط الخادم والاتصال بالإنترنت.')
}

globalThis.oyoRedeem = async (code,done) => {
  let value = ''
  try {
    const result = await fetch(code.includes('|') ? '/connect/sync' : '/connect/redeem', {
      method:'POST', credentials:'same-origin', cache:'no-store', redirect:'error',
      headers:{'Content-Type':'text/plain'}, body:code, signal:AbortSignal.timeout(12000)
    })
    if (result.status === 401) value='expired'
    if (result.ok && result.headers.get('Content-Type')?.startsWith('text/plain')) value = await result.text()
  } catch {}
  done(value)
}
