"""Launch isolated Java 8 server/client scenarios and require their explicit success markers."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import time

parser = argparse.ArgumentParser()
parser.add_argument('--java8', required=True, type=Path, help='Java 8 installation used by Minecraft')
parser.add_argument('--java-home', type=Path, help='JDK 17+ used to launch Gradle')
parser.add_argument('--mode', choices=['both', 'server', 'client'], default='both')
args = parser.parse_args()
root = Path(__file__).resolve().parent.parent
server = root / 'build/runtime-validation-server'
server.mkdir(parents=True, exist_ok=True)
(server / 'eula.txt').write_text('eula=true\n')
(server / 'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=flat\ngenerate-structures=false\nspawn-protection=0\nview-distance=2\nmax-tick-time=180000\n')
shutil.copytree(root / 'validation/fixtures/datapack', server / 'world/datapacks/clt-runtime', dirs_exist_ok=True)
report_dir = root / 'build/reports'
report_dir.mkdir(exist_ok=True)
log = report_dir / ('runtime-validation-' + args.mode + '.log')
environment = os.environ.copy()
if args.java_home:
    environment['JAVA_HOME'] = str(args.java_home.resolve())
tasks = (['runServer'] if args.mode == 'server' else ['runClient'] if args.mode == 'client' else ['runServer', 'runClient'])
command = ['cmd.exe', '/d', '/c', str(root / 'gradlew.bat'), *tasks,
           '-PruntimeValidation', '-Porg.gradle.java.installations.paths=' + args.java8.resolve().as_posix(),
           '--no-daemon', '--max-workers=2', '--console=plain']
start = time.monotonic()
print('Running isolated Minecraft ' + args.mode + ' validation', flush=True)
with log.open('w', encoding='utf-8') as output:
    result = subprocess.run(command, cwd=root, env=environment, stdout=output, stderr=subprocess.STDOUT,
                            creationflags=subprocess.CREATE_NO_WINDOW, timeout=900)
text = log.read_text(encoding='utf-8', errors='replace')
markers = []
if args.mode != 'client':
    markers += ['CLT_RUNTIME_VALIDATION_PASS:', 'CLT_PORTABLE_PREDICATES_PASS:', 'CLT_MAP_AND_PROVIDER_PASS:', 'CLT_MULTIBLOCK_PASS:']
if args.mode != 'server':
    markers += ['CLT_CLIENT_VALIDATION_PASS:']
checks = {marker: marker in text for marker in markers}
success = result.returncode == 0 and all(checks.values()) and '_VALIDATION_FAIL' not in text
report = {'status': 'PASS' if success else 'FAIL', 'mode': args.mode, 'exit_code': result.returncode,
          'seconds': round(time.monotonic() - start, 1), 'markers': checks, 'log': str(log)}
(report_dir / ('runtime-validation-' + args.mode + '.json')).write_text(json.dumps(report, indent=2) + '\n')
print(json.dumps(report, indent=2))
raise SystemExit(0 if success else 1)
