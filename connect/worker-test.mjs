// Isolated Cloudflare Worker fixture.
import {Miniflare} from 'miniflare'
import {buildSync} from 'esbuild'
export async function createFixture(){
  const build=buildSync({entryPoints:['connect/worker.mjs'],write:false,bundle:true,format:'esm',
    platform:'neutral',external:['node:*','cloudflare:*']})
  return new Miniflare({workers:[{
    name:'oyo',modules:true,script:build.outputFiles[0].text,
    compatibilityDate:'2025-10-01',compatibilityFlags:['nodejs_compat'],
    durableObjects:{LEDGER:{className:'OyoLedger',useSQLite:true}}
  }]})
}
