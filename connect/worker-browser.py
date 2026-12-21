"""Use only against loopback Wrangler dev. OAuth, ledger responses and Drive are test doubles."""
import os
from urllib.parse import parse_qs, urlparse
from playwright.sync_api import sync_playwright,expect

base='http://127.0.0.1:9013'
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=os.environ.get('CHROMIUM_EXECUTABLE'))
    ctx=browser.new_context(viewport={'width':390,'height':840})
    errors=[]
    def api(route):
        op=route.request.post_data_json['op']
        replies={'me':dict(id='testuser',kind='shop',phone='+12025550111',name='اختبار',edge=True,
                           key='AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',driveClient='fixture'),
                 'list':[], 'team':dict(members=[],owners=[]),
                 'archive':dict(revision=2,encrypted='OYO-ENC-1:fixture')}
        route.fulfill(json=replies[op])
    def google(route):
        state=parse_qs(urlparse(route.request.url).query)['state'][0]
        redirect=base+'/connect/drive-callback#state='+state+'&access_token=fixture&expires_in=3600'
        route.fulfill(content_type='text/html',body='<script>location.replace("'+redirect+'")</script>')
    uploads=[]
    def drive(route):
        if route.request.method=='POST':
            assert route.request.headers.get('authorization')=='Bearer fixture'
            assert b'OYO-ENC-1:fixture' in route.request.post_data_buffer
            uploads.append(True)
        route.fulfill(json={'id':'fixture'},headers={'Access-Control-Allow-Origin':base,
            'Access-Control-Allow-Headers':'authorization,content-type','Access-Control-Allow-Methods':'POST'})
    ctx.route(base+'/connect/api',api)
    ctx.route('https://accounts.google.com/**',google)
    ctx.route('https://www.googleapis.com/**',drive)
    page=ctx.new_page()
    page.on('pageerror',lambda exc:errors.append(str(exc)))
    page.set_default_timeout(8000)
    page.goto(base+'/connect/#backup')
    page.click('#drive')
    expect(page.locator('#drive-state')).to_contain_text('حُفظت')
    page.click('#stop-drive')
    assert uploads==[True]
    assert not errors,errors
    print('PASS simulated OAuth callback, encrypted upload and stop')
    browser.close()
