#!/usr/bin/env python3
import os, re, subprocess, sys, zipfile, hashlib
root = os.path.expanduser('~/workspace/lumina-lock')
if not os.path.exists('/tmp/lumina-cp.log') or 'TESTCP=' not in open('/tmp/lumina-cp.log').read():
    env = dict(os.environ, JAVA_HOME=os.path.expanduser('~/workspace/toolchain/jdk'),
               ANDROID_HOME=os.path.expanduser('~/workspace/toolchain/android-sdk'),
               GRADLE_USER_HOME=root + '/.gradle-home', GRADLE_OPTS='-Xmx1200m')
    subprocess.run([os.path.expanduser('~/workspace/toolchain/gradle-8.9/bin/gradle'),
                    ':app:printTestCp', '--init-script', root + '/tools/cp.init.gradle.kts', '--no-daemon'],
                   cwd=root, env=env, stdout=open('/tmp/lumina-cp.log', 'w'), stderr=subprocess.STDOUT)
log = open('/tmp/lumina-cp.log').read()
m = re.search(r'TESTCP=(.+)', log)
entries = m.group(1).strip().split(':') if m else []
junit_console = '/tmp/junit-console.jar'
if not os.path.exists(junit_console):
    import glob
    cands = sorted(glob.glob(os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/junit/platform/junit-platform-console/*/*.jar'))
    junit_console = cands[0] if cands else junit_console
import glob as _g
_platform = [j for j in _g.glob(os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/junit/platform/*/1.9.3/*.jar')
             if 'sources' not in j and 'javadoc' not in j]
_platform += [os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/junit/vintage/junit-vintage-engine/5.9.3/junit-vintage-engine-5.9.3.jar',
              os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/opentest4j/opentest4j/1.2.0/opentest4j-1.2.0.jar',
              os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/apiguardian/apiguardian-api/1.1.2/apiguardian-api-1.1.2.jar',
              os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/junit/junit/4.13.2/junit-4.13.2.jar',
              os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar']
cp = _platform + [
      root + '/app/build/tmp/kotlin-classes/debugUnitTest',
      root + '/app/build/tmp/kotlin-classes/debug',
      root + '/app/build/intermediates/unit_test_config_directory/debugUnitTest/generateDebugUnitTestConfig/out',
      root + '/app/build/intermediates/compile_and_runtime_not_namespaced_r_class_jar/debug/processDebugResources/R.jar',
      os.path.expanduser('~/workspace/toolchain/android-sdk/platforms/android-35/android.jar')]
os.makedirs('/tmp/aar-exact', exist_ok=True)
for e in entries:
    if e.endswith('.aar'):
        name = hashlib.md5(e.encode()).hexdigest()[:12] + '.jar'
        out = '/tmp/aar-exact/' + name
        if not os.path.exists(out):
            try:
                with zipfile.ZipFile(e) as z:
                    data = z.read('classes.jar')
                open(out, 'wb').write(data)
            except Exception:
                continue
        cp.append(out)
        # also nested jars in aar libs/
        try:
            with zipfile.ZipFile(e) as z:
                for n in z.namelist():
                    if n.startswith('libs/') and n.endswith('.jar'):
                        out2 = '/tmp/aar-exact/' + hashlib.md5((e + n).encode()).hexdigest()[:12] + '.jar'
                        if not os.path.exists(out2):
                            open(out2, 'wb').write(z.read(n))
                        cp.append(out2)
        except Exception:
            pass
    elif os.path.exists(e):
        cp.append(e)
classes = sys.argv[1:]
cmd = [os.path.expanduser('~/workspace/toolchain/jdk/bin/java'), '-Xmx1400m',
       '-Djava.io.tmpdir=' + root + '/.tmp',
       '-Drobolectric.offline=true',
       '-Drobolectric.dependency.dir=' + os.path.expanduser('~/workspace/aegis-lock/.local-maven') + '/org/robolectric/android-all-instrumented/14-robolectric-10818077-i6',
       '-Drobolectric.graphicsMode=NATIVE', '-Droborazzi.record=true', '-Droborazzi.test.record=true',
       '-cp', ':'.join(cp), 'org.junit.platform.console.ConsoleLauncher']
for c in classes:
    if '#' in c:
        cmd += ['--select-method', c]
    else:
        cmd += ['--select-class', c]
cmd += ['--details=tree']
print('CP entries', len(cp), flush=True)
r = subprocess.run(cmd, cwd=root + '/app')
sys.exit(r.returncode)
