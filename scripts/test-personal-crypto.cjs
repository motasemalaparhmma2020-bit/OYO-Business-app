// Node 22+: exercises the real Web Crypto implementation, not the file picker.
const assert = require("node:assert/strict");
require("../webApp/src/webMain/resources/personal-backup.js");
const crypt = (encrypt,payload,password) => new Promise(resolve => oyoPersonalBackup.crypt(encrypt,payload,password,resolve));
(async () => {
  const password = "كلمة مرور تجريبية طويلة123";
  const plain = "بيانات اختبار حساب أويو 123";
  const a = await crypt(true,plain,password);
  assert.ok(a.startsWith("VOYO-ENC-1:"));
  assert.equal(await crypt(false,a.slice(1),password),"V"+plain);
  assert.notEqual(a,await crypt(true,plain,password));
  assert.equal(await crypt(false,a.slice(1),"wrong password 1234"),"E");
  const changed = a.slice(1,-1)+(a.endsWith("0")?"1":"0");
  assert.equal(await crypt(false,changed,password),"E");
  assert.equal(await crypt(true,plain,"short"),"E");
  console.log("PASS: Arabic round-trip, randomized encryption, wrong password, tampering and short password rejection");
})().catch(error => { console.error(error); process.exitCode=1; });
