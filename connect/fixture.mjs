// Isolated loopback fixture for browser tests. No access to the real database.
import {service} from './server.mjs'
const port=18789
service({path:':memory:',origin:'http://127.0.0.1:'+port}).listen(port,'127.0.0.1')
