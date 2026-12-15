/* Authenticated password-based personal backup. No data leaves this device. */
(() => {
  "use strict";
  const VERSION = "OYO-ENC-1";
  const LIMIT = 8 * 1024 * 1024;
  const encoder = new TextEncoder();
  const hex = bytes => Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2,"0")).join("");
  function unhex(value) {
    if (value.length % 2 || !/^[0-9a-f]*$/.test(value)) throw Error("Invalid backup");
    return Uint8Array.from(value.match(/../g) || [], byte => parseInt(byte,16));
  }
  async function key(password,salt) {
    const base = await crypto.subtle.importKey("raw",encoder.encode(password),"PBKDF2",false,["deriveKey"]);
    return crypto.subtle.deriveKey({name:"PBKDF2",hash:"SHA-256",salt,iterations:600000},base,
      {name:"AES-GCM",length:256},false,["encrypt","decrypt"]);
  }
  async function crypt(encrypt,payload,password) {
    if (password.length < 12 || password.length > 128) throw Error("Password length");
    const aad=encoder.encode(VERSION);
    if (encrypt) {
      const plain=encoder.encode(payload);
      if (plain.byteLength>LIMIT) throw Error("Backup too large");
      const salt=crypto.getRandomValues(new Uint8Array(16));
      const iv=crypto.getRandomValues(new Uint8Array(12));
      const cipher=await crypto.subtle.encrypt({name:"AES-GCM",iv,additionalData:aad,tagLength:128},await key(password,salt),plain);
      return [VERSION,hex(salt),hex(iv),hex(cipher)].join(":");
    }
    if(payload.length>2*LIMIT+128) throw Error("Backup too large");
    const parts=payload.split(":");
    if(parts.length!==4 || parts[0]!==VERSION || parts[1].length!==32 || parts[2].length!==24) throw Error("Backup format");
    const plain=await crypto.subtle.decrypt({name:"AES-GCM",iv:unhex(parts[2]),additionalData:aad,tagLength:128},
      await key(password,unhex(parts[1])),unhex(parts[3]));
    return new TextDecoder("utf-8",{fatal:true}).decode(plain);
  }
  globalThis.oyoPersonalBackup=Object.freeze({
    crypt(encrypt,payload,password,callback) {
      crypt(encrypt,payload,password).then(value=>callback("V"+value),()=>callback("E"));
    },
    save(payload,callback) {
      try {
        if(!payload.startsWith(VERSION+":")||payload.length>2*LIMIT+128) throw Error("Invalid encrypted backup");
        const url=URL.createObjectURL(new Blob([payload],{type:"application/octet-stream"}));
        const a=document.createElement("a");a.href=url;a.download="OYO-Encrypted.oyobak";
        document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),60000);
        callback(true); // Download requested, not proof of file persistence.
      } catch (_) { callback(false); }
    },
    pick(callback) {
      const input=document.createElement("input");input.type="file";input.accept=".oyobak,application/octet-stream,text/plain";
      input.style.display="none";document.body.append(input);let completed=false;
      function finish(value){if(completed)return;completed=true;input.remove();callback(value);}
      input.addEventListener("cancel",()=>finish("E"),{once:true});
      input.addEventListener("change",async()=>{
        try {
          const file=input.files[0];
          if(!file||file.size>2*LIMIT+128)throw Error("Backup size");
          finish("V"+await file.text());
        }catch(_){finish("E");}
      },{once:true});
      try { input.click(); } catch (_) { finish("E"); }
    }
  });
})();
