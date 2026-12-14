#!/usr/bin/env python3
"""Real UI acceptance runner. Requires Playwright Chromium and Pillow.
Never attaches to an existing user browser/profile. Does not seed data via database APIs.
The owner references contain illustrative values; raw visual diffs are diagnostic only."""
import argparse, json, re, hashlib
from pathlib import Path
from PIL import Image, ImageChops, ImageStat
from playwright.sync_api import sync_playwright, expect
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
REF = ROOT / "design-references/personal/approved"
TABS = [("الرئيسية","P01-Home.webp","آخر الحركات"),("الديون","P02-Debts.webp","قائمة ديوني"),("الميزانية","P03-Budget.webp","تفاصيل الميزانية"),("حسابي","P04-Account.webp","النسخ الاحتياطي والاستعادة")]
WIDTHS = (320,360,375,390,412,430,768,1024,1440)
MENU = ["البيانات الشخصية","المحافظ والحسابات","الأهداف والادخار","التقارير المالية","النسخ الاحتياطي والاستعادة","الإشعارات","الإعدادات","المساعدة والدعم","حول أويو"]
HASHES = ["5f554f4812e43a408a9c10c9e140410134e3b1c53ffcea14321597ec2beac35a","51d9b6ee997cfaf550ef9391be1b9cd76311d1e56d618c28e87cb522b3d60ad3","507db12dcc1b60aa2002c50da78a42cf2a443ebafbe83b8d7e5bdfc94a558d0b","3feb5af958c2b4b2bcdeef6ee15b144dfeb962c157f013e5bc6d37b8fce5214c"]

def visible(page, label):
    # Accessibility-backed text; strict failure if the expected element isn't exposed.
    node=page.get_by_text(label,exact=True).first
    expect(node).to_be_visible(timeout=12000)
    return node

def click(page, label, role=None):
    node=page.get_by_role(role,name=label,exact=True).first if role else page.get_by_text(label,exact=True).first
    expect(node).to_be_visible(timeout=12000)
    node.click()

def tab(page,i):
    click(page,TABS[i][0],"tab")
    visible(page,TABS[i][2])

def field(page,label,value):
    node=page.get_by_role("textbox",name=label,exact=True)
    if node.count()!=1:
        node=page.get_by_label(label,exact=True)
    expect(node).to_have_count(1)
    node.fill(value)

def open_personal(page,url):
    response=page.goto(url,wait_until="domcontentloaded",timeout=60000)
    if response is None or not response.ok: raise RuntimeError("App navigation failed")
    if not page.evaluate("!!document.createElement('canvas').getContext('webgl2')"):
        raise RuntimeError("WebGL2 unavailable; cannot test Compose app")
    page.keyboard.press("Tab") # Enable accessibility tree on Compose web if needed.
    click(page,"حساب شخصي وعائلي")
    visible(page,"آخر الحركات")

def diff(ref,screenshot,destination):
    # Compare equally scaled full frames, with no cropping or hidden masks.
    a=Image.open(ref).convert("RGB")
    b=Image.open(screenshot).convert("RGB").resize(a.size,Image.Resampling.LANCZOS)
    d=ImageChops.difference(a,b)
    d.save(destination)
    return round(sum(ImageStat.Stat(d).mean)/3/255*100,3)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--url",default="http://127.0.0.1:8080/")
    ap.add_argument("--expected-version",help="Required exact version for public URL")
    ap.add_argument("--output",default="build/oyo-personal-ui-acceptance")
    ap.add_argument("--headed",action="store_true")
    args=ap.parse_args()
    host=urlparse(args.url).hostname
    if host not in ("localhost","127.0.0.1","::1") and (host!="oyo-business-app.yemenpack.com" or not re.fullmatch(r"[0-9a-f]{40}",args.expected_version or "")):
        ap.error("Use a local build or exact approved production version")
    out=Path(args.output);out.mkdir(parents=True,exist_ok=True)
    report={"url":args.url,"version":None,"checks":[],"visual":[],"errors":[],"visual_approved":False}
    for (_,filename,_),digest in zip(TABS,HASHES):
        if hashlib.sha256((REF/filename).read_bytes()).hexdigest()!=digest: raise RuntimeError("Approved reference mismatch: "+filename)
    def step(name,fn):
        try: fn();report["checks"].append({"name":name,"status":"pass"})
        except Exception as e:
            report["checks"].append({"name":name,"status":"fail","error":str(e)[:1800]})
            raise
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=not args.headed)
        try:
            context=browser.new_context(viewport={"width":390,"height":844},device_scale_factor=1,accept_downloads=True)
            page=context.new_page()
            page.on("pageerror",lambda e:report["errors"].append(str(e)))
            if args.expected_version:
                response=context.request.get(args.url.rstrip("/")+"/version.txt")
                report["version"]=response.text().strip()
                if not response.ok or report["version"]!=args.expected_version: raise RuntimeError("Deployment version mismatch")
            step("open personal account",lambda:open_personal(page,args.url))
            # Capture actual empty-state screens across requested viewport widths.
            for width in WIDTHS:
                height=round(width*1672/941) if width<768 else 900
                page.set_viewport_size({"width":width,"height":height})
                for i,(_,filename,_) in enumerate(TABS):
                    step(f"tab {i} at {width}",lambda i=i:tab(page,i))
                    page.evaluate("document.fonts.ready")
                    page.wait_for_timeout(350)
                    capture=out/f"{width}-P0{i+1}.png"
                    page.screenshot(path=str(capture))
                    record={"width":width,"height":height,"file":capture.name,"reference":filename,"status":"captured_not_approved"}
                    if width<768:
                        d=out/f"{width}-P0{i+1}-diff.png"
                        record["mean_rgb_difference_percent"]=diff(REF/filename,capture,d)
                        record["diff"]=d.name
                    report["visual"].append(record)
            page.set_viewport_size({"width":390,"height":844})
            # Every operation below uses actual UI, not injected state.
            def income():
                tab(page,0);click(page,"إضافة دخل","button")
                field(page,"المبلغ بالريال اليمني","1000");field(page,"البيان","QA-income")
                click(page,"حفظ");visible(page,"QA-income")
            step("income 1000",income)
            def expense():
                tab(page,0);click(page,"إضافة مصروف","button")
                field(page,"المبلغ بالريال اليمني","200");field(page,"البيان","QA-expense")
                click(page,"حفظ");visible(page,"QA-expense")
            step("expense 200",expense)
            def debt():
                tab(page,1);click(page,"＋ إضافة دين")
                field(page,"الاسم","QA-debt");field(page,"رقم الهاتف","700000000")
                field(page,"المبلغ بالريال اليمني","100");click(page,"حفظ");visible(page,"QA-debt")
            step("named owed debt 100 without cash",debt)
            def settle():
                click(page,"سداد");field(page,"المبلغ بالريال اليمني","50");click(page,"حفظ")
                visible(page,"QA-debt");click(page,"تفاصيل");visible(page,"كشف الحساب")
            step("partial repayment 50 and debt details",settle)
            def budget():
                tab(page,2);click(page,"إضافة بند");field(page,"اسم البند / التصنيف","QA-budget")
                field(page,"المبلغ بالريال اليمني","300");click(page,"حفظ");visible(page,"QA-budget")
            step("budget 300",budget)
            for label in MENU:
                def menu(label=label):
                    tab(page,3);click(page,label,"button");visible(page,"رجوع");click(page,"رجوع");visible(page,"حسابي")
                step("account menu "+label,menu)
            def reopen():
                open_personal(page,args.url);visible(page,"QA-income");visible(page,"QA-expense")
                tab(page,1);visible(page,"QA-debt");tab(page,2);visible(page,"QA-budget")
            step("reload and restore visible records",reopen)
            # Raw reference values differ; no automated claim of pixel-perfect.
            context.close()
        except Exception as e:
            report["blocked_or_failed"]=str(e)[:1800]
            if "page" in locals():
                try: page.screenshot(path=str(out/"failure.png"))
                except Exception: pass
        finally:
            browser.close()
    report["status"]="partial_or_failed" if report.get("blocked_or_failed") or report["errors"] else "covered_checks_passed"
    report["not_covered"]=["all form variants and invalid operations","native Android UI","file chooser/export/import","actual offline cold start","pixel-perfect sign-off with matched fixtures"]
    (out/"results.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
    print(json.dumps({"status":report["status"],"checks":len(report["checks"]),"screenshots":len(report["visual"]),"report":str(out/"results.json")},ensure_ascii=False))
    return 1 if report["status"]=="partial_or_failed" else 0

if __name__=="__main__":
    raise SystemExit(main())
