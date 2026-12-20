/* OYO Personal only. No business data, no network, no optimistic commit. */
(() => {
  "use strict";
  const DB = "oyo-personal-v2";
  const TABLE = "snapshots";
  const KEY = "personal";
  const LEGACY = "oyo.personal.v1";
  function once(callback) {
    let done = false;
    return value => { if (!done) { done = true; callback(value); } };
  }
  function connect(ok, fail) {
    let request, done = false;
    function failOpen() { if (done) return; done = true; clearTimeout(timer); fail(); }
    const timer = setTimeout(failOpen, 10000);
    try { request = indexedDB.open(DB, 1); } catch (_) { failOpen(); return; }
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains(TABLE)) request.result.createObjectStore(TABLE);
    };
    request.onerror = failOpen;
    request.onblocked = failOpen;
    request.onsuccess = () => {
      const db = request.result;
      if (done) { db.close(); return; }
      done = true; clearTimeout(timer);
      db.onversionchange = () => db.close();
      ok(db);
    };
  }
  function transact(work, callback, failure) {
    const finish = once(callback);
    connect(db => {
      let tx;
      let result = failure;
      try {
        tx = db.transaction(TABLE, "readwrite", {durability: "strict"});
      } catch (_) {
        try { tx = db.transaction(TABLE, "readwrite"); }
        catch (_) { db.close(); finish(failure); return; }
      }
      tx.oncomplete = () => { db.close(); finish(result); };
      tx.onabort = () => { db.close(); finish(failure); };
      tx.onerror = () => {};
      try {
        work(tx.objectStore(TABLE), value => { result = value; }, () => tx.abort());
      } catch (_) { tx.abort(); }
    }, () => finish(failure));
  }
  function valid(value) {
    return value && (value.payload === null || typeof value.payload === "string") &&
      (value.legacy === null || typeof value.legacy === "string");
  }
  globalThis.oyoPersonalStorage = Object.freeze({
    open(callback) {
      const finish = once(callback);
      const timer = setTimeout(() => finish("E"), 15000);
      transact((store, done, abort) => {
        const get = store.get(KEY);
        get.onsuccess = () => {
          try {
            let record = get.result;
            if (record === undefined) {
              // One-time migration; retain legacy bytes as a recovery source.
              const legacy = localStorage.getItem(LEGACY);
              record = {payload: legacy, legacy};
              store.put(record, KEY);
            }
            if (!valid(record) || localStorage.getItem(LEGACY) !== record.legacy) { abort(); return; }
            done(record.payload === null ? "N" : "V" + record.payload);
          } catch (_) { abort(); }
        };
      }, value => { clearTimeout(timer); finish(value); }, "E");
    },
    cas(expected, next, callback) {
      if ((expected !== null && typeof expected !== "string") || typeof next !== "string") {
        callback(false); return;
      }
      transact((store, done, abort) => {
        const get = store.get(KEY);
        get.onsuccess = () => {
          try {
            const record = get.result;
            if (!valid(record) || localStorage.getItem(LEGACY) !== record.legacy) { abort(); return; }
            if (record.payload !== expected) { done(false); return; }
            store.put({payload: next, legacy: record.legacy}, KEY);
            done(true);
          } catch (_) { abort(); }
        };
      }, callback, false);
    }
  });
})();
