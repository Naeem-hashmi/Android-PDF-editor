import importlib.util
import unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location('release_update',Path(__file__).with_name('update_releases.py'))
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)

def release(tag='v1.0.0'):
 return {'tag_name':tag,'published_at':'2026-12-13T00:00:00Z','body':'• Real update','assets':[{'name':f'pagewell-{abi}.apk','size':100,'browser_download_url':f'https://github.com/{module.REPO}/releases/download/{tag}/pagewell-{abi}.apk'} for abi in module.ABIS]}
class ReleaseMetadataTests(unittest.TestCase):
 def test_only_complete_public_stable_releases_can_supply_downloads(self):
  good=release();draft=release('v2.0.0');draft['draft']=True
  partial=release('v3.0.0');partial['assets']=[]
  values=module.normalized([draft,partial,good])
  self.assertEqual(['1.0.0'],[r['version'] for r in values])
 def test_external_asset_cannot_replace_a_trusted_apk(self):
  value=release();value['assets'][0]['browser_download_url']='https://example.com/unsafe.apk'
  with self.assertRaises(ValueError):module.normalized([value])
 def test_history_keeps_only_five_published_versions_and_preserves_notes_as_data(self):
  values=module.normalized([release(f'v0.{i}.0') for i in range(8,0,-1)])
  self.assertEqual(5,len(values));self.assertEqual('0.8.0',values[0]['version']);self.assertEqual(['Real update'],values[0]['notes'])
if __name__=='__main__':unittest.main()
