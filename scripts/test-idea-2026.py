#!/usr/bin/env python3
"""Run standalone Kotlin regression checks using the installed IDEA SDK."""
import os
from pathlib import Path
import subprocess

root = Path(__file__).resolve().parents[1]
sdk = Path(os.environ.get('IDEA_SDK', '/Applications/IntelliJ IDEA.app/Contents'))
jbr = sdk / 'jbr/Contents/Home'
compiler = sdk / 'plugins/Kotlin/kotlinc'
build = root / 'build/idea-2026.3'
jar = build / 'novel-reader.jar'
if not jar.exists():
    raise SystemExit('Run python3 scripts/build-idea-2026.py first.')
classpath = os.pathsep.join([str(jar), *(str(p) for p in (sdk / 'lib').glob('*.jar')),
                           *(str(p) for p in (sdk / 'plugins/jcef-plugin/lib').rglob('*.jar'))])
checks = build / 'regression-checks.jar'
env = dict(os.environ, JAVA_HOME=str(jbr), JAVA_OPTS='-Xmx2g')
subprocess.run([str(compiler / 'bin/kotlinc'), str(root / 'src/test/kotlin/com/chen/reader/RegressionChecks.kt'),
                '-classpath', classpath, f'-Xfriend-paths={jar}', '-jvm-target', '25', '-d', str(checks)],
               env=env, check=True, cwd=root)
runtime = os.pathsep.join([str(checks), classpath])
subprocess.run([str(jbr / 'bin/java'), '-Djava.awt.headless=true', '-Xmx1g', '-cp', runtime,
                'com.chen.reader.RegressionChecksKt', str(jar)], check=True, cwd=root)
