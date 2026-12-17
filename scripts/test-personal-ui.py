#!/usr/bin/env python3
"""Real UI acceptance runner. Requires Playwright Chromium and Pillow.
Never attaches to an existing user browser/profile. Does not seed data via database APIs.
The owner references contain illustrative values; raw visual diffs are diagnostic only."""
import argparse, json, re, hashlib, subprocess, os
from pathlib import Path
from PIL import Image, ImageChops, ImageStat
from playwright.sync_api import sync_playwright, expect
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
REF = ROOT / "design-references/personal/approved"
TABS = [("الرئيسية","P01-Home.webp","ملخصي المالي"),("الديون","P02-Debts.webp","قائمة ديوني"),("الميزانية","P03-Budget.webp","تفاصيل الميزانية"),("حسابي","P04-Account.webp","النسخ الاحتياطي والاستعادة")]
WIDTHS = (320,360,375,390,412,430,768,1024,1440)
MENU = ["البيانات الشخصية","المحافظ والحسابات","الأهداف والادخار","التقارير المالية","النسخ الاحتياطي والاستعادة","الإشعارات","الإعدادات","المساعدة والدعم","حول أويو"]
HASHES = ["5f554f4812e43a408a9c10c9e140410134e3b1c53ffcea14321597ec2beac35a","51d9b6ee997cfaf550ef9391be1b9cd76311d1e56d618c28e87cb522b3d60ad3","507db12dcc1b60aa2002c50da78a42cf2a443ebafbe83b8d7e5bdfc94a558d0b","3feb5af958c2b4b2bcdeef6ee15b144dfeb962c157f013e5bc6d37b8fce5214c"]

def visible(page, label):
    # Accessibility-backed text; strict failure if the expected element isn't exposed.
    node=page.get_by_text(label,exact=True).first
    try:
        expect(node).to_be_visible(timeout=12000)
        return node
    except AssertionError:
        # Composite accessible names (movement rows, wallet rows) append amount and
        # date to the label, so an exact text node does not exist for those.
        loose=page.get_by_text(label,exact=False).first
        expect(loose).to_be_visible(timeout=12000)
        return loose

def click(page, label, role=None):
    node=page.get_by_role(role,name=label,exact=True).first if role else page.get_by_text(label,exact=True).first
    if node.count()==0:
        node=page.get_by_role(role,name=label).first if role else page.get_by_text(label).first
    expect(node).to_be_visible(timeout=12000)
    # Compose renders into a canvas that receives pointer events; the semantics
    # element is an accessibility layer, so click its on-screen center instead.
    box=node.bounding_box()
    if box is None: raise RuntimeError("No layout box for "+label)
    viewport=page.viewport_size
    center=box["y"]+box["height"]/2
    if center>viewport["height"]-90 or center<50:
        # Menu rows and dialog buttons below the fold must be scrolled into view.
        page.mouse.move(viewport["width"]/2,viewport["height"]/2)
        page.mouse.wheel(0,center-viewport["height"]/2)
        page.wait_for_timeout(450)
        box=node.bounding_box()
        if box is None: raise RuntimeError("Target disappeared while scrolling: "+label)
    page.mouse.click(box["x"]+box["width"]/2,box["y"]+box["height"]/2)
    page.wait_for_timeout(250)

def tab(page,i):
    click(page,TABS[i][0],"tab")
    try:
        visible(page,TABS[i][2])
    except AssertionError:
        # A viewport resize can leave one stale layout frame; retry once.
        click(page,TABS[i][0],"tab")
        visible(page,TABS[i][2])

def field(page,label,value):
    node=page.get_by_role("textbox",name=label,exact=True)
    if node.count()!=1:
        node=page.get_by_label(label,exact=True)
    expect(node).to_have_count(1)
    # contenteditable semantics nodes do not accept Playwright fill(); type through
    # the focused Compose input after focusing the field with a real pointer click.
    box=node.first.bounding_box()
    if box is None: raise RuntimeError("No layout box for field "+label)
    viewport=page.viewport_size
    # Fields inside a tall dialog can be scrolled out of its visible card; a wheel
    # over the dialog center brings them into view. Clicking a clipped position
    # would hit the scrim and dismiss the dialog.
    if page.get_by_role("dialog").count()>0:
        center=box["y"]+box["height"]/2
        if abs(center-viewport["height"]/2)>80:
            page.mouse.move(viewport["width"]/2,viewport["height"]/2)
            page.mouse.wheel(0,center-viewport["height"]/2)
            page.wait_for_timeout(500)
            box=node.first.bounding_box()
            if box is None: raise RuntimeError("Field disappeared while scrolling: "+label)
    page.mouse.click(box["x"]+box["width"]/2,box["y"]+box["height"]/2)
    page.wait_for_timeout(150)
    # Arabic composition can reorder characters when keystrokes arrive faster than
    # Compose commits them; verify the committed text and retry slower if needed.
    secret="المرور" in label
    actual=None
    for delay in (20,80,200):
        # Triple click selects any prefilled value; Control+A alone did not.
        page.mouse.click(box["x"]+box["width"]/2,box["y"]+box["height"]/2,click_count=3)
        page.wait_for_timeout(120)
        page.keyboard.type(value,delay=delay)
        page.wait_for_timeout(250)
        if secret: break
        actual=node.first.evaluate("el=>el.textContent")
        if actual==value: break
    if not secret and actual!=value:
        raise RuntimeError(f"Field {label} did not accept the value (got {actual!r})")
    page.wait_for_timeout(200)

def open_personal(page,url):
    response=page.goto(url,wait_until="domcontentloaded",timeout=60000)
    if response is None or not response.ok: raise RuntimeError("App navigation failed")
    if not page.evaluate("!!document.createElement('canvas').getContext('webgl2')"):
        raise RuntimeError("WebGL2 unavailable; cannot test Compose app")
    page.keyboard.press("Tab") # Enable accessibility tree on Compose web if needed.
    # The Wasm bundle renders after domcontentloaded; wait for the account chooser.
    for _ in range(60):
        if page.get_by_text("اختر حسابك",exact=True).count() or page.get_by_text("حساب شخصي وعائلي",exact=False).count():
            break
        page.wait_for_timeout(500)
    # New account chooser; the older two-button mode screen is kept as fallback.
    if page.get_by_text("اختر حسابك",exact=True).count():
        click(page,"أويو للأفراد")
    elif page.get_by_text("حساب شخصي وعائلي",exact=False).count():
        click(page,"حساب شخصي وعائلي")
    # First run on a device asks for identity, occupation, currency and opening balance.
    # Opening the personal book is asynchronous, so wait for setup or the home screen.
    for _ in range(40):
        if page.get_by_text("إعداد حسابك الشخصي",exact=False).count() or page.get_by_text("ملخصي المالي",exact=False).count():
            break
        page.wait_for_timeout(500)
    if page.get_by_text("إعداد حسابك الشخصي",exact=False).count():
        field(page,"الاسم الأول","QA")
        field(page,"الاسم الثاني","Personal")
        field(page,"الاسم الثالث","Test")
        field(page,"اللقب","User")
        field(page,"رقم الهاتف المحلي","700000001")
        click(page,"اختر طبيعة عملك")
        click(page,"موظف")
        click(page,"متابعة")
        click(page,"حفظ ومتابعة")
    visible(page,"ملخصي المالي")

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
    ap.add_argument("--pixelmatch",action="store_true",help="Include diagnostic Pixelmatch ratios for phone captures")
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
        browser=p.chromium.launch(headless=not args.headed,executable_path=os.environ.get("OYO_CHROMIUM") or None)
        try:
            context=browser.new_context(viewport={"width":390,"height":844},device_scale_factor=1,accept_downloads=True)
            context.tracing.start(screenshots=True,snapshots=True,sources=False)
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
                # Compose lays out asynchronously after a viewport change; clicking
                # before it settles can hit a stale position.
                page.wait_for_timeout(700)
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
                        if args.pixelmatch:
                            # Explicitly normalized diagnostic frames, NOT a strict approval comparison.
                            # Reference values are illustrative; current capture contains no seeded transactions.
                            ref_png=out/f"ref-P0{i+1}.png"
                            actual_png=out/f"{width}-P0{i+1}-normalized.png"
                            pm_diff=out/f"{width}-P0{i+1}-pixelmatch.png"
                            a=Image.open(REF/filename).convert("RGBA")
                            a.save(ref_png)
                            Image.open(capture).convert("RGBA").resize(a.size,Image.Resampling.LANCZOS).save(actual_png)
                            proc=subprocess.run(["node",str(ROOT/"tools/visual-qa/compare.mjs"),
                                str(ref_png),str(actual_png),str(pm_diff),"100","0.1"],
                                capture_output=True,text=True,timeout=60)
                            if proc.returncode!=0:
                                raise RuntimeError("Pixelmatch execution failed: "+proc.stderr[:500])
                            record["pixelmatch_diagnostic"]=json.loads(proc.stdout)
                            record["pixelmatch_diff"]=pm_diff.name
                    report["visual"].append(record)
            page.set_viewport_size({"width":390,"height":844})
            # Let Compose relayout after the last wide capture before clicking tabs.
            page.wait_for_timeout(700)
            # Every operation below uses actual UI, not injected state.
            def income():
                tab(page,0);click(page,"إضافة دخل","button")
                field(page,"المبلغ (ر.ي)","1000");field(page,"البيان","QA-income")
                click(page,"حفظ");visible(page,"QA-income")
            step("income 1000",income)
            def expense():
                tab(page,0);click(page,"إضافة مصروف","button")
                field(page,"المبلغ (ر.ي)","200");field(page,"البيان","QA-expense")
                click(page,"حفظ");visible(page,"QA-expense")
            step("expense 200",expense)
            def debt():
                tab(page,1);click(page,"＋ إضافة دين")
                field(page,"الاسم","QA-debt");field(page,"رقم الهاتف","700000000")
                field(page,"المبلغ (ر.ي)","100");click(page,"حفظ");visible(page,"QA-debt")
            step("named owed debt 100 without cash",debt)
            def settle():
                click(page,"سند صرف");field(page,"المبلغ (ر.ي)","50");click(page,"حفظ")
                if page.get_by_text("تم",exact=True).count(): click(page,"تم")
                visible(page,"QA-debt");click(page,"تفاصيل");visible(page,"كشف الحساب")
            step("partial repayment 50 and debt details",settle)
            def balance():
                tab(page,0)
                visible(page,"750 ر.ي")
            step("cash equals income minus expense and repayment (750)",balance)
            def budget():
                tab(page,2);click(page,"إضافة بند");field(page,"اسم البند / التصنيف","أخرى")
                field(page,"المبلغ (ر.ي)","300");click(page,"حفظ");visible(page,"أخرى");visible(page,"66%")
            step("budget 300",budget)
            for label in MENU:
                def menu(label=label):
                    tab(page,3);click(page,label,"button");visible(page,"رجوع");click(page,"رجوع");visible(page,"حسابي")
                step("account menu "+label,menu)
            def reopen():
                open_personal(page,args.url);visible(page,"QA-income");visible(page,"QA-expense")
                visible(page,"750 ر.ي");tab(page,1);visible(page,"QA-debt");tab(page,2);visible(page,"أخرى")
            step("reload and restore visible records",reopen)
            def offline():
                page.wait_for_function("navigator.serviceWorker.controller !== null",timeout=60000)
                context.set_offline(True)
                try:
                    reopen()
                    tab(page,0)
                    click(page,"إضافة مصروف","button")
                    field(page,"المبلغ (ر.ي)","50");field(page,"البيان","QA-offline")
                    click(page,"حفظ");visible(page,"QA-offline");visible(page,"700 ر.ي")
                    open_personal(page,args.url)
                    visible(page,"QA-offline");visible(page,"700 ر.ي")
                finally:
                    context.set_offline(False)
            step("offline cold reload and expense persists (700)",offline)
            def account_page(label):
                tab(page,3);click(page,label,"button");visible(page,"رجوع")
            def wallets():
                account_page("المحافظ والحسابات")
                click(page,"إضافة محفظة");field(page,"الاسم","QA-wallet")
                click(page,"حفظ");visible(page,"QA-wallet")
                click(page,"تحويل");field(page,"المبلغ (ر.ي)","100")
                click(page,"حفظ");visible(page,"100 ر.ي");visible(page,"600 ر.ي")
                click(page,"QA-wallet","button");field(page,"المبلغ (ر.ي)","20")
                click(page,"حفظ");visible(page,"80 ر.ي");visible(page,"620 ر.ي")
                tab(page,0);visible(page,"700 ر.ي")
            step("wallet creation, transfer and reverse transfer from selected wallet",wallets)
            def goal():
                account_page("الأهداف والادخار")
                click(page,"إضافة هدف");field(page,"الاسم","QA-goal")
                field(page,"المبلغ (ر.ي)","200");click(page,"حفظ");visible(page,"QA-goal")
                click(page,"تحويل إلى الادخار");field(page,"المبلغ (ر.ي)","50")
                click(page,"حفظ");visible(page,"50 ر.ي من 200 ر.ي")
                tab(page,0);visible(page,"700 ر.ي")
            step("saving goal receives transfer without changing total cash",goal)
            def budget_edit():
                tab(page,2);click(page,"إضافة بند");field(page,"اسم البند / التصنيف","أخرى")
                field(page,"المبلغ (ر.ي)","400");click(page,"حفظ")
                visible(page,"البند موجود. اختره من قائمة الميزانية لتعديله.")
                click(page,"إلغاء");click(page,"تعديل الميزانية")
                field(page,"المبلغ (ر.ي)","500");click(page,"حفظ")
                visible(page,"50%")
            step("duplicate budget refused and existing budget edited",budget_edit)
            def collect():
                tab(page,1);click(page,"ديون الناس لي")
                click(page,"＋ إضافة دين");field(page,"الاسم","QA-receivable")
                field(page,"المبلغ (ر.ي)","80");click(page,"حفظ");visible(page,"QA-receivable")
                click(page,"سند قبض");field(page,"المبلغ (ر.ي)","30");click(page,"حفظ")
                if page.get_by_text("تم",exact=True).count(): click(page,"تم")
                tab(page,0);visible(page,"730 ر.ي")
            step("receivable registration and partial collection",collect)
            def full_repayment():
                tab(page,1);click(page,"ديوني عليّ");click(page,"سند صرف")
                field(page,"المبلغ (ر.ي)","50");click(page,"حفظ")
                if page.get_by_text("تم",exact=True).count(): click(page,"تم")
                visible(page,"مسدد")
                tab(page,0);visible(page,"680 ر.ي")
            step("full repayment closes debt",full_repayment)
            def profile():
                account_page("البيانات الشخصية");click(page,"تعديل البيانات")
                field(page,"الاسم الأول","QA-person");field(page,"رقم الهاتف المحلي","700000001")
                click(page,"حفظ");visible(page,"QA-person")
                open_personal(page,args.url);visible(page,"680 ر.ي")
                tab(page,3);visible(page,"QA-person")
            step("profile edit and final reload",profile)
            def assistant():
                tab(page,3);click(page,"مساعد أويو","button")
                visible(page,"مساعد أويو")
                click(page,"خطة شهرية")
                visible(page,"خطة مقترحة")
                click(page,"المحاسب")
                field(page,"اكتب سؤالك","رصيدي")
                click(page,"إرسال")
                visible(page,"إجمالي النقد")
                click(page,"إغلاق")
            step("assistant chat with agents answers from the local book",assistant)
            # Raw reference values differ; no automated claim of pixel-perfect.
        except Exception as e:
            report["blocked_or_failed"]=str(e)[:1800]
            if "page" in locals():
                try: page.screenshot(path=str(out/"failure.png"))
                except Exception: pass
        finally:
            if "context" in locals():
                try: context.tracing.stop(path=str(out/"trace.zip"))
                finally: context.close()
            browser.close()
    report["status"]="partial_or_failed" if report.get("blocked_or_failed") or report["errors"] else "covered_checks_passed"
    report["not_covered"]=["all form variants and invalid operations","native Android UI","file chooser/export/import","native Android offline restart","pixel-perfect sign-off with matched fixtures"]
    (out/"results.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
    print(json.dumps({"status":report["status"],"checks":len(report["checks"]),"screenshots":len(report["visual"]),"report":str(out/"results.json")},ensure_ascii=False))
    return 1 if report["status"]=="partial_or_failed" else 0

if __name__=="__main__":
    raise SystemExit(main())




