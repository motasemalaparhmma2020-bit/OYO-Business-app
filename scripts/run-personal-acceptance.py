#!/usr/bin/env python3
"""Local acceptance orchestration for the existing OYO main checkout.
No deployments, Git modifications, credential access, package installs or real customer data.
Requires existing JDK/Android SDK, Node, Playwright Chromium, Pillow and visual-QA npm dependencies.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread

ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / "webApp/build/dist/wasmJs/productionExecutable"

def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True).strip()

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--headed",action="store_true")
    args=parser.parse_args()
    if git("branch","--show-current") != "main" or git("status","--porcelain"):
        raise SystemExit("Use a clean main checkout; no changes were made.")
    origin=git("remote","get-url","origin").lower().removesuffix(".git").rstrip("/")
    allowed=("https://github.com/motasemalaparhmma2020-bit/oyo-business-app",
             "git@github.com:motasemalaparhmma2020-bit/oyo-business-app",
             "ssh://git@github.com/motasemalaparhmma2020-bit/oyo-business-app")
    if origin not in allowed:
        raise SystemExit("Unexpected origin; no changes were made.")
    head=git("rev-parse","HEAD")
    if head != git("rev-parse","origin/main"):
        raise SystemExit("Fetch origin/main and merge fast-forward before running.")
    out=ROOT/"build"/"personal-acceptance"/head
    out.mkdir(parents=True,exist_ok=True)
    report={"commit":head,"stages":[],"release_approved":False,
            "not_covered":["Android on-device UI and storage","all button variants","matched-data visual approval","live deployment"]}
    def run(name,cmd,timeout=1800):
        log=out/(name+".log")
        try:
            with log.open("w",encoding="utf-8") as f:
                result=subprocess.run(cmd,cwd=ROOT,stdout=f,stderr=subprocess.STDOUT,timeout=timeout,
                    shell=False)
            status="pass" if result.returncode==0 else "fail"
        except (OSError,subprocess.TimeoutExpired) as e:
            with log.open("a",encoding="utf-8") as f:f.write(str(e))
            status="blocked"
        report["stages"].append({"name":name,"status":status,"log":log.name})
        print(name,status,flush=True)
        return status=="pass"
    def blocked(name,reason):
        report["stages"].append({"name":name,"status":"blocked","reason":reason})
        print(name,"blocked:",reason,flush=True)
    wrapper=["cmd","/d","/c","gradlew.bat"] if os.name=="nt" else ["sh","gradlew"]
    gradle=wrapper+["--no-daemon","--console=plain","--no-configuration-cache"]
    server=None
    try:
        run("gradle-check",gradle+["check"])
        run("android-build",gradle+[":androidApp:assembleDebug"])
        web=run("wasm-build",gradle+[":webApp:wasmJsBrowserDistribution"])
        crypto=run("web-crypto",["node","scripts/test-personal-crypto.cjs"],120)
        pixel=run("pixelmatch",["npm.cmd" if os.name=="nt" else "npm","--prefix","tools/visual-qa","test"],120)
        run("indexeddb", [sys.executable,"scripts/test-personal-browser-storage.py"],180)
        if web:
            # Generate the same service worker as Cloudflare; no deployment.
            (DIST/"version.txt").write_text(head+"\n",encoding="ascii")
            generated=run("offline-shell",["node","scripts/generate-offline-shell.cjs",str(DIST),head,
                "scripts/offline-shell-template.js"],120)
            if generated:
                server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=str(DIST)))
                Thread(target=server.serve_forever,daemon=True).start()
                url=f"http://127.0.0.1:{server.server_port}/"
                cmd=[sys.executable,"scripts/test-personal-ui.py","--url",url,
                    "--expected-version",head,"--output",str(out/"ui")]
                if args.headed: cmd.append("--headed")
                if pixel: cmd.append("--pixelmatch")
                run("web-ui",cmd,900)
            else: blocked("web-ui","Offline shell generation failed")
        else: blocked("web-ui","Current Wasm build failed; old output was not tested")
        if not pixel: blocked("visual-diagnostics","Pixelmatch dependencies or tests unavailable")
    finally:
        if server: server.shutdown();server.server_close()
        report["status"]="covered_checks_passed" if report["stages"] and all(s["status"]=="pass" for s in report["stages"]) else "incomplete"
        (out/"summary.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
        print("Evidence:",out)
    return 0 if report["status"]=="covered_checks_passed" else 1

if __name__=="__main__":
    raise SystemExit(main())
