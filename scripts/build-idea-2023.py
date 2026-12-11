#!/usr/bin/env python3
"""Build the latest reader sources against an installed IDEA 2023.1 SDK."""
import io
import os
from pathlib import Path
import shutil
import subprocess
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
version = '0.11.6-idea2023.1.1'
sdk = Path(os.environ.get('IDEA_SDK', '/Applications/IntelliJ IDEA.app/Contents'))
jbr = sdk / 'jbr/Contents/Home'
compiler = sdk / 'plugins/Kotlin/kotlinc'
build = root / 'build/idea-2023.1'
classes = build / 'classes'
if classes.exists():
    shutil.rmtree(classes)
classes.mkdir(parents=True)
env = dict(os.environ, JAVA_HOME=str(jbr), JAVA_OPTS='-Xmx2g -Xms256m')
sources = sorted(str(p) for p in (root / 'src/main/kotlin').rglob('*.kt') if 'probe' not in p.parts)
classpath = os.pathsep.join(str(p) for p in (sdk / 'lib').glob('*.jar'))
subprocess.run([str(compiler / 'bin/kotlinc'), *sources, '-classpath', classpath,
                '-jdk-home', str(jbr), '-Xadd-modules=jcef', '-jvm-target', '17',
                '-module-name', 'novel-reader', '-d', str(classes)], env=env, check=True)
shutil.copytree(root / 'src/main/resources', classes, dirs_exist_ok=True)
descriptor = classes / 'META-INF/plugin.xml'
tree = ET.parse(descriptor)
plugin = tree.getroot()
# JCEF was part of the platform in 2023.1; it became a separate bundled plugin in 2026.3.
for dependency in list(plugin.findall('depends')):
    if dependency.text == 'com.intellij.modules.jcef':
        plugin.remove(dependency)
ET.SubElement(plugin, 'version').text = version
ET.SubElement(plugin, 'idea-version', {'since-build': '231', 'until-build': '231.*'})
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
    for name in ('kotlin-stdlib.jar', 'kotlin-stdlib-jdk7.jar', 'kotlin-stdlib-jdk8.jar'):
        archive.write(compiler / 'lib' / name, 'Novel Reader/lib/' + name)
with zipfile.ZipFile(output) as archive:
    assert archive.testzip() is None
    with zipfile.ZipFile(io.BytesIO(archive.read('Novel Reader/lib/novel-reader.jar'))) as inner:
        assert inner.testzip() is None
        for path in inner.namelist():
            if path.endswith('.class'):
                assert int.from_bytes(inner.read(path)[6:8], 'big') <= 61, path
        for path in ('dictionary/word.json', 'dictionary/ci.json', 'META-INF/plugin.xml'):
            assert path in inner.namelist(), path
print(output)
