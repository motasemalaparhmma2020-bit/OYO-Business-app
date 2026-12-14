"""Run in a browser-enabled environment with Python Playwright installed.
Synthetic data only. Uses a temporary origin, browser profile and directory."""
from pathlib import Path
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
from functools import partial
from tempfile import TemporaryDirectory
import os
import shutil
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
with TemporaryDirectory() as fixture, TemporaryDirectory() as profile, sync_playwright() as p:
    directory=Path(fixture)
    shutil.copyfile(root/"webApp/src/webMain/resources/personal-storage.js", directory/"personal-storage.js")
    (directory/"index.html").write_text('<!doctype html><script src="personal-storage.js"></script>',encoding="utf-8")
    server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=fixture))
    Thread(target=server.serve_forever,daemon=True).start()
    url=f"http://127.0.0.1:{server.server_port}/"
    def start():
        executable=os.environ.get("CHROMIUM_EXECUTABLE")
        return p.chromium.launch_persistent_context(profile,headless=True,**({"executable_path":executable} if executable else {}))
    op="() => new Promise(r=>oyoPersonalStorage.open(r))"
    cas="([e,n])=>new Promise(r=>oyoPersonalStorage.cas(e,n,r))"
    ctx=start()
    try:
        a=ctx.pages[0];a.goto(url)
        a.evaluate("localStorage.setItem('oyo.personal.v1','قديم');localStorage.setItem('oyo.business.v1','تجاري')")
        assert a.evaluate(op)=="Vقديم"
        b=ctx.new_page();b.goto(url);assert b.evaluate(op)=="Vقديم"
        assert a.evaluate(cas,["قديم","جديد"])
        assert not b.evaluate(cas,["قديم","متعارض"])
        assert b.evaluate(op)=="Vجديد"
        assert b.evaluate("localStorage.getItem('oyo.personal.v1')")=="قديم"
        assert b.evaluate("localStorage.getItem('oyo.business.v1')")=="تجاري"
        a.evaluate("window.result=null;oyoPersonalStorage.cas('جديد','A',v=>window.result=v)")
        b.evaluate("window.result=null;oyoPersonalStorage.cas('جديد','B',v=>window.result=v)")
        a.wait_for_function("window.result !== null");b.wait_for_function("window.result !== null")
        outcomes=[a.evaluate("window.result"),b.evaluate("window.result")]
        assert sum(outcomes)==1
        winner="A" if outcomes[0] else "B"
        ctx.close();ctx=start();a=ctx.pages[0];a.goto(url)
        assert a.evaluate(op)=="V"+winner
        ctx.set_offline(True)
        assert a.evaluate(cas,[winner,"offline"]);assert a.evaluate(op)=="Voffline"
        # A pre-migration tab writing the old key must not silently lose its changes.
        a.evaluate("localStorage.setItem('oyo.personal.v1','old-tab-write')")
        assert a.evaluate(op)=="E";assert not a.evaluate(cas,["offline","overwrite"])
        print("PASS: migration, isolation, concurrent CAS, restart, offline writes and legacy conflict rejection")
    finally:
        ctx.close();server.shutdown()
