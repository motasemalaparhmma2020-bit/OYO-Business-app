"""Mobile viewport integration test. Optional local receipt never leaves loopback."""
from playwright.sync_api import sync_playwright, expect
import tempfile,os,subprocess,time,sys
from pathlib import Path
from urllib.request import urlopen
url='http://127.0.0.1:18789/connect/'
with tempfile.TemporaryDirectory() as root,sync_playwright() as pw:
    code=Path(root)/'otp'
    proc=subprocess.Popen(['node',str(Path(__file__).with_name('fixture.mjs'))],env={**os.environ,'OYO_TEST_CODE':str(code)})
    try:
        for _ in range(50):
            try:
                urlopen(url).close()
                break
            except OSError:time.sleep(.1)
        browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM_EXECUTABLE'))
        errors=[]
        def login(i):
            page=browser.new_page(viewport={'width':390,'height':840},is_mobile=True)
            page.set_default_timeout(7000)
            page.on('dialog',lambda d:d.accept())
            page.on('pageerror',lambda e:errors.append(str(e)))
            page.route('**/runtime/*.ttf',lambda route:route.fulfill(path='render/'+route.request.url.split('/')[-1]))
            page.goto(url)
            if i==1:page.screenshot(path='journeys/img/login.png')
            page.fill('#phone','70000000'+str(i))
            if i==1:page.select_option('#kind','shop')
            page.fill('#name','عميل'+str(i))
            page.click('#login');page.wait_for_selector('#identity')
            return page
        a=login(1);b=login(2)
        a.get_by_text('فريق النشاط والصلاحيات',exact=True).click()
        a.fill('#staff-phone','+967700000002')
        a.click('#assign')
        expect(a.locator('#staff-list')).to_contain_text('كاشير')
        b.get_by_text('فريق النشاط والصلاحيات',exact=True).click()
        b.click('#refresh-team')
        expect(b.locator('#organizations')).to_contain_text('كاشير')
        a.locator('#assign').scroll_into_view_if_needed()
        a.screenshot(path='journeys/img/team.png')
        a.select_option('#staff-role','remove');a.click('#assign')
        expect(a.locator('#staff-list')).to_be_empty()
        b.click('#refresh-team')
        expect(b.locator('#organizations')).to_be_empty()
        b.get_by_text('المزامنة التلقائية للدفاتر',exact=True).click()
        b.click('#device-pair')
        assert len(b.locator('#device-code input').input_value())==64
        b.click('#revoke-devices')
        expect(b.locator('#device-code')).to_be_empty()
        a.locator('#screen-home [data-go="lookup"]').click()
        expect(a.locator('#screen-title')).to_have_text('البحث عن مستخدم')
        a.fill('#target','٧٠٠٠٠٠٠٠٢');a.click('#lookup')
        expect(a.locator('#peer')).to_contain_text('عميل2')
        a.screenshot(path='journeys/img/lookup.png')
        a.click('#choose-peer')
        b.locator('#screen-nav [data-go="incoming"]').click()
        ref='10000000000001'
        if len(sys.argv)>1:
            a.set_input_files('#file',sys.argv[1]);a.click('#scan')
            a.wait_for_selector('#suggest:not(:empty)',timeout=25000)
            print('OCR amount',a.input_value('#amount'),'reference length',len(a.input_value('#reference')))
            ref=a.input_value('#reference') or ref
        a.fill('#beneficiary','+967700000002')
        a.fill('#reference',ref);a.fill('#amount','6000')
        a.locator('#compose').evaluate('(el)=>el.scrollIntoView()')
        a.screenshot(path='journeys/img/send.png')
        a.context.set_offline(True);a.click('#send')
        a.wait_for_selector('#queue article')
        a.screenshot(path='journeys/img/queue.png')
        a.context.set_offline(False)
        b.wait_for_selector('#list article')
        b.evaluate('window.scrollTo(0,0)')
        b.screenshot(path='journeys/img/incoming.png')
        b.get_by_text('مراجعة واعتماد').click()
        b.fill('#verified','+967700000002')
        b.fill('#actual','6000');b.fill('#actualRef',ref);b.check('#confirm');b.screenshot(path='journeys/img/review.png');b.click('#approve')
        a.locator('#screen-nav [data-go="outgoing"]').click()
        expect(a.locator('#list')).to_contain_text('معتمد')
        if len(sys.argv)>1:
            b.get_by_text('عرض الإثبات').first.click()
            b.wait_for_selector('article img[src]')
        b.get_by_text('ترحيل إلى دفتري').click()
        token=b.locator('article input[readonly]').input_value()
        assert len(token)==32
        record=b.evaluate('''async token => (await fetch('/connect/redeem',{method:'POST',headers:{'Content-Type':'text/plain'},body:token})).text()''',token)
        assert record.split('\t')[7:10]==['receive','6000','YER']
        a.reload();a.locator('#screen-nav [data-go="account"]').click()
        expect(a.locator('#screen-title')).to_have_text('الحساب المشترك')
        a.get_by_text('عرض كشف الحساب المشترك').click()
        expect(a.locator('#account-list')).to_contain_text('6,000')
        a.screenshot(path='journeys/img/statement.png')
        a.locator('#screen-nav [data-go="home"]').click()
        expect(a.locator('#count-ok')).to_have_text('1')
        expect(a.locator('#count-peers')).to_have_text('1')
        a.evaluate('window.scrollTo(0,0)')
        a.screenshot(path='journeys/img/connect.png')
        a.click('#count-ok')
        expect(a.locator('#status-filter')).to_have_value('accepted')
        expect(a.locator('#list article')).to_have_count(1)
        a.click('#screen-nav [data-go="home"]')
        a.click('#recent button')
        expect(a.locator('#screen-title')).to_have_text('السندات الصادرة')
        expect(a.locator('#list')).to_contain_text('6,000')
        a.evaluate('window.scrollTo(0,0)')
        a.screenshot(path='journeys/img/outgoing.png')
        a.click('#alerts')
        expect(a.locator('#status-filter')).to_have_value('pending')
        expect(a.locator('#search')).to_have_value('')
        a.click('#screen-nav [data-go="home"]')
        a.click('.actions [data-go="pending"]')
        expect(a.locator('#list article')).to_have_count(0)
        a.click('#screen-nav [data-go="backup"]')
        expect(a.locator('#screen-backup')).to_be_visible()
        a.screenshot(path='journeys/img/backup.png')
        for width in (320,390,768):
            a.set_viewport_size({'width':width,'height':800})
            for tab in ('home','incoming','outgoing','account'):
                a.click('#screen-nav [data-go="'+tab+'"]')
                a.wait_for_url('**/#'+tab)
                assert a.evaluate('document.documentElement.scrollWidth<=window.innerWidth'),(width,tab)
        print('PASS mobile contexts, offline queue, reconnect, notification, approval and reload')
        assert not errors,errors
        browser.close()
    finally:
        proc.terminate();proc.wait()
