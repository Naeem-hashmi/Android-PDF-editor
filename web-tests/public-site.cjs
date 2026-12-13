const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const base=process.env.PAGEWELL_SITE_URL||'http://127.0.0.1:3000';
const captures=process.env.PAGEWELL_SITE_CAPTURES||'/tmp/pagewell-public-site-review';
const routes=['/','/privacy/','/terms/','/support/','/faq/','/help/','/download/','/changelog/'];
const snapshot=JSON.parse(fs.readFileSync(path.join(__dirname,'../website/releases.json'),'utf8'));
const releaseFixture=snapshot.releases.map(r=>({tag_name:r.tag,published_at:r.published,body:r.notes.join('\n'),assets:Object.entries(r.assets).map(([abi,a])=>({name:`pagewell-${abi}.apk`,browser_download_url:a.url,size:a.bytes}))}));
(async()=>{
 fs.mkdirSync(captures,{recursive:true});
 const browser=await chromium.launch({executablePath:'/usr/bin/chromium',headless:true,args:['--no-sandbox']});
 let checks=0;const checkedLinks=new Set();
 for(const [name,width,height,scheme] of [['desktop',1440,1000,'light'],['mobile',390,844,'dark'],['narrow',320,780,'light'],['tablet',768,1024,'dark']]){
  const page=await browser.newPage({viewport:{width,height},colorScheme:scheme});
  await page.route('https://api.github.com/**',r=>r.fulfill({json:releaseFixture}));
  for(const route of routes){
   const response=await page.goto(base+route);assert.equal(response.status(),200);
   assert.equal(await page.locator('h1').count(),1);
   assert.equal(await page.locator('main').count(),1);
   assert.equal(await page.locator('[aria-current="page"]').count(),1);
   assert.equal(await page.locator('html').getAttribute('lang'),'en');
   assert.equal(await page.locator('form,input,script:not([src="/releases.js"]):not([src="/site.js"])').count(),0);
   if(route==='/'){
    const color=()=>page.locator('body').evaluate(el=>getComputedStyle(el).backgroundColor);
    const dark='rgb(5, 5, 6)', light='rgb(255, 251, 255)';
    assert.equal(await color(),scheme==='dark'?dark:light);
    const theme=page.locator('#appearance');
    await theme.click();
    await page.locator('[data-mode="dark"]').click();
    assert.equal(await color(),dark);
    await page.reload();
    assert.equal(await color(),dark);
    await theme.click();
    await page.locator('[data-mode="light"]').click();
    assert.equal(await color(),light);
    await theme.click();
    await page.locator('[data-mode="system"]').click();
    assert.equal(await color(),scheme==='dark'?dark:light);
    if(width<=1024){
     const button=page.locator('#menu'),nav=page.locator('#navigation');
     assert.equal(await nav.isVisible(),false);
     await button.focus();await page.keyboard.press('Enter');
     assert.equal(await nav.isVisible(),true);
     await page.keyboard.press('Tab');
     assert.ok(await nav.locator('a').first().evaluate(el=>document.activeElement===el));
     await page.keyboard.press('Escape');
     assert.equal(await nav.isVisible(),false);
     assert.ok(await button.evaluate(el=>document.activeElement===el));
     await button.click();await nav.locator('a[href="/help/"]').click();
     await page.waitForURL('**/help/**');
    }
    await page.goto(base+'/');
   }
   if(route==='/'||route==='/download/'){await page.waitForFunction(()=>document.querySelector('[data-abi]'));assert.equal(await page.locator('[data-abi="arm64-v8a"]').getAttribute('href'),snapshot.releases[0].assets['arm64-v8a'].url);}
   if(route==='/privacy/'||route==='/terms/'){
    const file=route==='/privacy/'?'PRIVACY_POLICY.md':'TERMS_OF_USE.md';
    const visible=(await page.locator('main').innerText()).replace(/\s+/g,' ');
    for(const paragraph of fs.readFileSync(path.join(__dirname,'../docs',file),'utf8').split('\n\n')){
     if(!paragraph.trim()||paragraph.startsWith('#'))continue;
     assert.ok(visible.includes(paragraph.replace(/\s+/g,' ').trim()),'Legal text mismatch: '+file);
    }
   }
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,route+name+' overflow');
   await page.keyboard.press('Tab');assert.equal(await page.locator('.skip').evaluate(e=>e===document.activeElement),true);
   await page.keyboard.press('Enter');assert.equal(await page.locator('main').evaluate(e=>e===document.activeElement),true);
   const links=await page.locator('a').evaluateAll(es=>es.map(e=>e.getAttribute('href')));
   for(const href of links){
    if(href.startsWith('mailto:')||href.startsWith('https://'))continue;
    const url=new URL(href,base+route);assert.equal(url.origin,new URL(base).origin);
    if(checkedLinks.has(url.href))continue;checkedLinks.add(url.href);
    const linked=await page.request.get(url.href);assert.equal(linked.status(),200,'Broken '+href);
    if(url.hash){assert.equal(await page.evaluate(async u=>{const d=new DOMParser().parseFromString(await(await fetch(u.pathname)).text(),'text/html');return !!d.getElementById(u.hash.slice(1));},{pathname:url.pathname,hash:url.hash}),true,'Missing anchor '+href);}
   }
   if(route==='/faq/'){
    const summary=page.locator('summary').first();await summary.focus();await page.keyboard.press('Enter');assert.equal(await page.locator('details').first().getAttribute('open'),'');await page.keyboard.press('Space');assert.equal(await page.locator('details').first().getAttribute('open'),null);
   }
   if(name==='desktop'||name==='mobile')await page.screenshot({path:path.join(captures,(route==='/'?'home':route.split('/')[1])+'-'+name+'.png'),fullPage:true});
   await page.evaluate(()=>document.documentElement.style.fontSize='200%');
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,'200% overflow '+route+name);
   await page.evaluate(()=>document.documentElement.style.fontSize='');
   checks++;console.log('PASS',name,route);
  }
  await page.close();
 }
 const offline=await browser.newPage({javaScriptEnabled:false});await offline.goto(base+'/download/');assert.equal(await offline.locator('[data-abi="arm64-v8a"]').getAttribute('href'),snapshot.releases[0].assets['arm64-v8a'].url);await offline.close();
 const malicious=await browser.newPage();await malicious.route('https://api.github.com/**',r=>r.fulfill({json:[{...releaseFixture[0],body:'<img src=x onerror="window.injected=true">'}]}));await malicious.goto(base+'/');await malicious.waitForFunction(()=>document.querySelector('[data-latest-notes]').textContent.includes('<img'));assert.equal(await malicious.locator('img').count(),1);assert.equal(await malicious.evaluate(()=>window.injected),undefined);await malicious.close();
 await browser.close();console.log(`${checks} page/viewport checks passed; navigation, anchors, keyboard skip, FAQ, 200% text and local assets verified.`);
})().catch(e=>{console.error(e);process.exit(1)});
