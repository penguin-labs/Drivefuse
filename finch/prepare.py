"""Apply the Finch overlay to a clean, pinned Winlator source checkout."""
from pathlib import Path
import shutil

root = Path('runtime/app')
main = root / 'src/main'
java = main / 'java/com/winlator'

def edit(path, old, new):
    s = path.read_text()
    if old not in s:
        raise ValueError(f"Missing patch context in {path}: {old[:80]}")
    path.write_text(s.replace(old, new))

edit(root/'build.gradle', "applicationId 'com.winlator'", "applicationId 'com.finchbox'")
manifest = main/'AndroidManifest.xml'
edit(manifest, 'com.winlator.FileProvider', 'com.finchbox.FileProvider')
edit(manifest, 'android:label="@string/app_name"', 'android:allowBackup="false" android:label="Finch"')
for p in java.rglob('*.java'):
    s = p.read_text()
    updated = s.replace('/data/data/com.winlator/', '/data/data/com.finchbox/').replace('"com.winlator.FileProvider"', '"com.finchbox.FileProvider"')
    if updated != s:
        p.write_text(updated)
