// Test-only SMS substitute. No provider call leaves the emulator.
import {Miniflare} from 'miniflare'
import {buildSync} from 'esbuild'
export async function createFixture(codes){
  const build=buildSync({entryPoints:['connect/worker.mjs'],write:false,bundle:true,format:'esm',
    platform:'neutral',external:['node:*','cloudflare:*']})
  return new Miniflare({workers:[{
    name:'oyo',modules:true,script:build.outputFiles[0].text,
    compatibilityDate:'2025-10-01',compatibilityFlags:['nodejs_compat'],
    durableObjects:{LEDGER:{className:'OyoLedger',useSQLite:true}},
    bindings:{OYO_SMS_URL:'https://mock.invalid/send',OYO_SMS_TOKEN:'test'},
    outboundService:async req=>{
      if(req.url!=='https://mock.invalid/send'||req.headers.get('Authorization')!=='Bearer test')return new Response(null,{status:403})
      const {phone,code}=await req.json()
      codes.set(phone,code)
      return new Response('ok')
    }
  }]})
}
