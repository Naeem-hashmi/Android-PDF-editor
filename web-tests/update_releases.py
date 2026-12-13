#!/usr/bin/env python3
"""Publish only validated release metadata; never send GitHub credentials to the website."""
import argparse, html, json, os, re, urllib.request
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]; SITE=ROOT/'website'
REPO='Naeem-hashmi/Android-PDF-editor'
ABIS={'arm64-v8a':'ARM64 — most current phones','armeabi-v7a':'ARMv7 — older 32-bit phones','universal':'Universal — if you are unsure','x86_64':'x86_64 — Intel devices and emulators'}
def normalized(source):
    result=[]
    for release in source:
        if release.get('draft') or release.get('prerelease'): continue
        tag=release.get('tag_name','')
        if not re.fullmatch(r'v\d+\.\d+\.\d+',tag): continue
        assets={}
        for a in release.get('assets',[]):
            for abi in ABIS:
                if a.get('name')==f'pagewell-{abi}.apk':
                    expected=f'https://github.com/{REPO}/releases/download/{tag}/{a["name"]}'
                    if a.get('browser_download_url')!=expected or not isinstance(a.get('size'),int) or a['size']<=0: raise ValueError('Unexpected APK asset metadata')
                    assets[abi]={'url':expected,'bytes':a['size']}
        if not all(a in assets for a in ABIS): continue
        notes=[line.strip().lstrip('•-* ').replace('`','') for line in release.get('body','').splitlines() if line.strip() and not line.lstrip().startswith('#')]
        result.append({'version':tag[1:],'tag':tag,'published':release['published_at'][:10],'url':f'https://github.com/{REPO}/releases/tag/{tag}','assets':assets,'notes':notes or ['See the release details for changes.']})
        if len(result)==5:break
    if not result: raise ValueError('No published release with complete APK assets')
    return result

def render(releases):
    latest=releases[0];e=html.escape
    def notes(r):return '<ul>'+''.join(f'<li>{e(n)}</li>' for n in r['notes'])+'</ul>'
    def download(abi,primary=False):
        a=latest['assets'][abi]
        return f'<a data-abi="{abi}" href="{e(a["url"],quote=True)}"'+(' class="primary"' if primary else '')+f'>Download {e(ABIS[abi].split(" — ")[0])} APK <span data-size="{abi}">({a["bytes"]/1_000_000:.1f} MB)</span></a>'
    fragment=f'<section class="release-summary"><h2>What’s new in Pagewell</h2><p>Latest version <strong data-release-current>{e(latest["version"])}</strong> · Android 10 or later</p><div data-latest-notes>{notes(latest)}</div><a href="/changelog/">All recent release notes</a></section>'
    home=(SITE/'index.html').read_text()
    if '<!-- RELEASE_START -->' in home:home=re.sub(r'<!-- RELEASE_START -->.*?<!-- RELEASE_END -->',lambda _: '<!-- RELEASE_START -->'+fragment+'<!-- RELEASE_END -->',home,flags=re.S)
    else:home=home.replace('<section><h2>From the original page','<!-- RELEASE_START -->'+fragment+'<!-- RELEASE_END --><section><h2>From the original page')
    actions=f'<div class="actions">{download("arm64-v8a",True)}<a href="/download/">Other devices</a><a href="/help/">Explore the guide</a></div>'
    if '<!-- DOWNLOAD_ACTIONS_START -->' in home:
        home=re.sub(r'<!-- DOWNLOAD_ACTIONS_START -->.*?<!-- DOWNLOAD_ACTIONS_END -->',lambda _: '<!-- DOWNLOAD_ACTIONS_START -->'+actions+'<!-- DOWNLOAD_ACTIONS_END -->',home,flags=re.S)
    else:home=re.sub(r'<div class="actions">.*?</div>',lambda _:'<!-- DOWNLOAD_ACTIONS_START -->'+actions+'<!-- DOWNLOAD_ACTIONS_END -->',home,count=1,flags=re.S)
    (SITE/'index.html').write_text(home)
    header=re.search(r'<body>(.*?)<main[^>]*>',home,re.S)[1];footer=re.search(r'</main>(.*?)</body>',home,re.S)[1]
    header=re.sub(r' aria-current="page"','',header)
    def write(slug,title,body):
        h=header.replace(f'href="/{slug}/"',f'href="/{slug}/" aria-current="page"')
        content=f'<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="light dark"><title>{e(title)} — Pagewell</title><meta name="description" content="Pagewell {e(title.lower())}, published APK downloads and verified release history."><link rel="icon" href="/assets/pagewell-mark.webp"><script src="/site.js"></script><link rel="stylesheet" href="/site.css"><script src="/releases.js" defer></script></head><body>{h}<main id="content" tabindex="-1">{body}</main>{footer}</body></html>'
        target=SITE/slug/'index.html';target.parent.mkdir(exist_ok=True);target.write_text(content)
    choices=''.join(f'<section><h2>{e(label)}</h2><div class="actions">{download(abi,abi=="arm64-v8a")}</div></section>' for abi,label in ABIS.items())
    write('download','Download Pagewell',f'<h1>Get Pagewell for Android</h1><p class="lead">Version <strong data-release-current>{e(latest["version"])}</strong>. Free. Android 10 or later.</p><p>Most current phones use ARM64. For an older 32-bit phone choose ARMv7. If you are unsure, use Universal. It contains all supported architectures and is larger.</p>{choices}<section><h2>Install and update</h2><ol><li>Choose one APK above. Open the downloaded file on your Android device.</li><li>Keep Play Protect enabled. Review any scan or installation prompts, then confirm installation in Android.</li><li>For future updates, open Settings → Updates and about in Pagewell. If Android refuses an update, keep your current installation to protect your local data.</li></ol><p><a href="/help/#install">Installation guide</a></p><p><a href="/changelog/">Read what changed</a> or <a href="/support/">get help installing</a>.</p></section>')
    body='<h1>What changed in Pagewell</h1><p class="lead">The five most recent published versions, with their actual release notes.</p>'
    for r in releases:body+=f'<section id="v{e(r["version"])}"><h2>Version {e(r["version"])}</h2><p>Published {e(r["published"])}</p>{notes(r)}<a href="{e(r["url"],quote=True)}">Version {e(r["version"])} release and downloads</a></section>'
    body+='<p><a href="/download/">Download the latest version</a></p>'
    write('changelog','Release notes',body)
    readme = ROOT/'README.md'
    value = readme.read_text()
    section = '<!-- PAGEWELL_LATEST_START -->\n### Latest published update\n\n**Version '+latest['version']+'** · '+latest['published']+'\n\n'+'\n'.join('- '+html.escape(n) for n in latest['notes'])+'\n<!-- PAGEWELL_LATEST_END -->'
    if '<!-- PAGEWELL_LATEST_START -->' in value:
        value = re.sub(r'<!-- PAGEWELL_LATEST_START -->.*?<!-- PAGEWELL_LATEST_END -->',lambda _:section,value,flags=re.S)
    else: value = value.replace('\n## App structure', '\n'+section+'\n\n## App structure')
    if tuple(map(int,latest['version'].split('.'))) >= (0,23,0): value = value.replace('The upcoming 0.23 refinement covers','The 0.23 refinement includes').replace('These changes are in development until the matching release is published and verified.','See the latest published release above for availability.')
    readme.write_text(value)
    (SITE/'releases.json').write_text(json.dumps({'repository':REPO,'releases':releases},ensure_ascii=False,indent=2)+'\n')

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--source',type=Path);args=parser.parse_args()
    if args.source:data=json.loads(args.source.read_text())
    else:
        headers={'Accept':'application/vnd.github+json','User-Agent':'Pagewell-public-site'}
        if os.environ.get('GH_TOKEN'):headers['Authorization']='Bearer '+os.environ['GH_TOKEN']
        with urllib.request.urlopen(urllib.request.Request(f'https://api.github.com/repos/{REPO}/releases?per_page=10',headers=headers),timeout=30) as response:data=json.load(response)
    render(normalized(data))
    print('Updated latest downloads and the last five published releases.')
