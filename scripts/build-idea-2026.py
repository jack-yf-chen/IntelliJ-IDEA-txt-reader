#!/usr/bin/env python3
"""Build the latest reader sources against an installed IDEA 2026.3 SDK."""
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
version = '0.11.7-idea2026.3'
sdk = Path(os.environ.get('IDEA_SDK', '/Applications/IntelliJ IDEA.app/Contents'))
product = json.loads((sdk / 'Resources/product-info.json').read_text())
if not product['buildNumber'].startswith('263.'):
    raise SystemExit(f"Expected IDEA 2026.3 (263.*), found {product['buildNumber']}")
jbr = sdk / 'jbr/Contents/Home'
compiler = sdk / 'plugins/Kotlin/kotlinc'
build = root / 'build/idea-2026.3'
classes = build / 'classes'
if classes.exists():
    shutil.rmtree(classes)
classes.mkdir(parents=True)
env = dict(os.environ, JAVA_HOME=str(jbr), JAVA_OPTS='-Xmx2g -Xms256m')
sources = sorted(str(p) for p in (root / 'src/main/kotlin').rglob('*.kt') if 'probe' not in p.parts)
classpath = os.pathsep.join(str(p) for p in [
    *sorted((sdk / 'lib').glob('*.jar')),
    *sorted((sdk / 'plugins/jcef-plugin/lib').rglob('*.jar')),
])
subprocess.run([str(compiler / 'bin/kotlinc'), *sources, '-classpath', classpath,
                '-jdk-home', str(jbr), '-jvm-target', '25',
                '-module-name', 'novel-reader', '-d', str(classes)], env=env, check=True)
shutil.copytree(root / 'src/main/resources', classes, dirs_exist_ok=True)
descriptor = classes / 'META-INF/plugin.xml'
tree = ET.parse(descriptor)
plugin = tree.getroot()
ET.SubElement(plugin, 'version').text = version
ET.SubElement(plugin, 'idea-version', {'since-build': '263', 'until-build': '263.*'})
tree.write(descriptor, encoding='utf-8', xml_declaration=True)
jar = build / 'novel-reader.jar'
with zipfile.ZipFile(jar, 'w', zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(classes.rglob('*')):
        if path.is_file():
            archive.write(path, path.relative_to(classes))
output = root / f'build/distributions/Novel-Reader-{version}.zip'
output.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(output, 'w', zipfile.ZIP_DEFLATED) as archive:
    archive.write(jar, 'Novel Reader/lib/novel-reader.jar')
    # Use IDEA's Kotlin runtime, as required by the platform plugin class loader.
with zipfile.ZipFile(output) as archive:
    assert archive.testzip() is None
    with zipfile.ZipFile(io.BytesIO(archive.read('Novel Reader/lib/novel-reader.jar'))) as inner:
        assert inner.testzip() is None
        for path in inner.namelist():
            if path.endswith('.class'):
                assert int.from_bytes(inner.read(path)[6:8], 'big') <= 69, path
        for path in ('dictionary/word.json', 'dictionary/ci.json', 'META-INF/plugin.xml'):
            assert path in inner.namelist(), path
        packaged = ET.fromstring(inner.read('META-INF/plugin.xml'))
        assert packaged.find('idea-version').attrib == {'since-build': '263', 'until-build': '263.*'}
        assert 'com.intellij.modules.jcef' in [node.text for node in packaged.findall('depends')]
print(output)
