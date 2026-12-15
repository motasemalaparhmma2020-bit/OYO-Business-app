// Isolated loopback fixture for browser tests. No access to the real DB or SMS service.
import {service} from './server.mjs'
import {writeFileSync} from 'node:fs'
const port=18789
service({path:':memory:',origin:'http://127.0.0.1:'+port,
  deliver:async(n,c)=>writeFileSync(process.env.OYO_TEST_CODE,c,{mode:0o600})
}).listen(port,'127.0.0.1')
