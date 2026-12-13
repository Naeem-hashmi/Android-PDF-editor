/* Optional live metadata enhancement. The generated download links work without JavaScript. */
(async () => {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 8000);
  try {
    const response = await fetch('https://api.github.com/repos/Naeem-hashmi/Android-PDF-editor/releases?per_page=10', {signal: controller.signal, headers: {Accept: 'application/vnd.github+json'}, credentials: 'omit'});
    if (!response.ok) return;
    const releases = await response.json();
    const release = releases.find(r => !r.draft && !r.prerelease && /^v\d+\.\d+\.\d+$/.test(r.tag_name));
    if (!release) return;
    const assets = {};
    for (const abi of ['arm64-v8a','armeabi-v7a','universal','x86_64']) {
      const name = `pagewell-${abi}.apk`;
      const asset = release.assets.find(a => a.name === name);
      const expected = `https://github.com/Naeem-hashmi/Android-PDF-editor/releases/download/${release.tag_name}/${name}`;
      if (!asset || asset.browser_download_url !== expected || !(asset.size > 0)) return;
      assets[abi] = asset;
    }
    document.querySelectorAll('[data-release-current]').forEach(e => { e.textContent = release.tag_name.slice(1); });
    document.querySelectorAll('[data-abi]').forEach(e => { e.href = assets[e.dataset.abi].browser_download_url; });
    document.querySelectorAll('[data-size]').forEach(e => { e.textContent = `(${(assets[e.dataset.size].size/1000000).toFixed(1)} MB)`; });
    document.querySelectorAll('[data-latest-notes]').forEach(e => {
      const list = document.createElement('ul');
      for (const line of (release.body || '').split('\n').filter(v => v.trim() && !v.trim().startsWith('#'))) {
        const item = document.createElement('li'); item.textContent = line.trim().replace(/^[•*\- ]+/, '').replace(/`/g, '');list.append(item);
      }
      if (list.children.length) e.replaceChildren(list);
    });
  } catch (_) { /* Keep the verified generated fallback during offline/rate-limit failures. */ }
  finally { clearTimeout(timer); }
})();
