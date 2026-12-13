#!/usr/bin/env python3
"""Check real Play field limits and deployable legal-page structure using the stdlib."""
from pathlib import Path
from html.parser import HTMLParser
import re

ROOT = Path(__file__).resolve().parents[2]
DOCS = ROOT / 'docs'
pack = (DOCS / 'PLAY_CONSOLE_SUBMISSION.md').read_text()
for title, limit in [('App name —', 30), ('Short description —', 80), ('Full description —', 4000)]:
    start = pack.index(title)
    block = re.search(r'```text\n(.*?)\n```', pack[start:], re.S)
    assert block and 0 < len(block[1]) <= limit, f'{title}: invalid length'
    assert not re.search(r'\[(?:OWNER|REQUIRED|TODO)', block[1]), f'{title}: unresolved listing field'
notes = re.search(r'<en-US>\n(.*?)\n</en-US>', pack, re.S)
assert notes and len(notes[1]) <= 500, 'Release notes exceed locale limit'
assert 'Pricing: **Free**' in pack and '12 testers' in pack and '14 days' in pack

class Page(HTMLParser):
    def __init__(self):
        super().__init__(); self.h1 = 0; self.lang = None; self.main = False; self.hrefs = []; self.ids = set(); self.text = []
    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'html': self.lang = attrs.get('lang')
        if tag == 'h1': self.h1 += 1
        if tag == 'main': self.main = True
        if 'id' in attrs: self.ids.add(attrs['id'])
        if tag in ('a', 'link') and 'href' in attrs: self.hrefs.append(attrs['href'])
        assert tag != 'script', 'Unexpected executable code on a static legal page'
    def handle_data(self, data):
        self.text.append(data)

for slug, source in [('privacy', 'PRIVACY_POLICY.md'), ('terms', 'TERMS_OF_USE.md')]:
    path = DOCS / slug / 'index.html'
    text = path.read_text(); page = Page(); page.feed(text)
    assert page.h1 == 1 and page.lang == 'en' and page.main
    assert '#content' in page.hrefs and 'content' in page.ids
    assert 'mailto:naeemuldeen99@gmail.com' in page.hrefs
    for href in page.hrefs:
        if href.startswith(('#', 'mailto:', 'https://')): continue
        target = (path.parent / href).resolve()
        assert DOCS.resolve() in target.parents, 'Link escapes published folder'
        assert target.exists(), f'Broken relative link: {href}'
    markdown = (DOCS / source).read_text()
    assert 'Naeem Hashmi' in markdown and 'naeemuldeen99@gmail.com' in markdown
    rendered = ' '.join(''.join(page.text).split())
    for paragraph in markdown.split('\n\n'):
        if paragraph.startswith('#') or not paragraph.strip(): continue
        assert ' '.join(paragraph.split()) in rendered, f'Legal HTML/source mismatch: {source}'
privacy = (DOCS / 'PRIVACY_POLICY.md').read_text()
assert 'diagnostics and usage analytics' in privacy and 'android-data-disclosure' in privacy
assert (DOCS / '.nojekyll').exists()
print('Play field limits, release notes, legal structure, contact and relative links passed')
