globalThis.oyoOpenConnect = async () => {
  try {
    const response = await fetch('/connect/ready', {cache:'no-store',signal:AbortSignal.timeout(8000)})
    if (response.ok && response.headers.get('X-Oyo-Connect') === '1') {
      location.assign('/connect/')
      return
    }
  } catch {}
  alert('خدمة OYO Connect غير متاحة على هذا الموقع حاليًا. تحقق من ربط الخادم والاتصال بالإنترنت.')
}
