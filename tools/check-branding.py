#!/usr/bin/env python3
"""Verify the owner-approved release identity and launcher resources."""
from pathlib import Path
from hashlib import sha256
from struct import unpack
import re
import xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[1]
main = root / 'app/src/main'
ns = '{http://schemas.android.com/apk/res/android}'
app = ET.parse(main / 'AndroidManifest.xml').getroot().find('application')
assert app.attrib[ns+'icon'] == '@drawable/ic_launcher_3bot'
assert app.attrib[ns+'banner'] == '@drawable/banner_tv'
for name, dims, fingerprint in [
    ('ic_launcher_3bot.png', (512,512), 'c65a904e264e938fbfdc8739d5ddeb4ee096def74ab346126c244ddf045ab2c6'),
    ('banner_tv.png', (320,180), '123c4a528195f339fcc4b63a44c00376769157084017e4b2ed1121c66a1260fd'),
]:
    data=(main / 'res/drawable-nodpi' / name).read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n' and unpack('>II', data[16:24]) == dims, name
    assert sha256(data).hexdigest() == fingerprint, f'{name} is not the approved image'
assert ET.parse(main / 'res/values/strings.xml').getroot().find("string[@name='app_name']").text=='3BOT Player'
gradle=(root/'app/build.gradle.kts').read_text()
assert re.search(r'applicationId\s*=\s*"dev\.bot3\.player"',gradle)
assert re.search(r'versionCode\s*=\s*5\b',gradle)
assert re.search(r'versionName\s*=\s*"0\.1\.4"',gradle)
print('Approved icon, TV banner, label, package and release version verified.')
