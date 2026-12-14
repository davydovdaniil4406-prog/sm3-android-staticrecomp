import json
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TC = json.loads((ROOT / 'config' / 'android-toolchain.json').read_text('utf-8'))
BUILD_DIR = ROOT / 'out' / 'build' / 'android-arm64-release'
OUT_DIR = ROOT / '.local' / 'android'
STAGE_DIR = OUT_DIR / 'stage'
APK_OUT = OUT_DIR / 'spiderman3-recomp.apk'
PKG_REMOTE = '/sdcard/Android/data/studio.deimos.sm3recomp/files'


def run(cmd, env=None, check=True):
    print('>', ' '.join(str(x) for x in cmd))
    return subprocess.run([str(x) for x in cmd], env=env, check=check)


def java_env():
    env = os.environ.copy()
    env['JAVA_HOME'] = TC['java_home']
    env['PATH'] = str(Path(TC['java_home']) / 'bin') + os.pathsep + env.get('PATH', '')
    return env


def collect_so_files():
    candidates = [
        BUILD_DIR / 'libmain.so',
        BUILD_DIR / 'librexgpu-fh1.so',
        BUILD_DIR / 'rexglue-artifacts' / 'librexruntime.so',
        BUILD_DIR / 'rexglue-artifacts' / 'libhook_impl.so',
        BUILD_DIR / 'rexglue-artifacts' / 'libmain_hook.so',
        BUILD_DIR / 'rexglue-artifacts' / 'libfile_redirect_hook.so',
        BUILD_DIR / 'rexglue-artifacts' / 'libgsl_alloc_hook.so',
        Path(TC['libcpp_shared']),
    ]
    if TC.get('fidelityfx_vk') and Path(TC['fidelityfx_vk']).is_file():
        candidates.append(Path(TC['fidelityfx_vk']))
    libs = []
    for p in candidates:
        if not p.is_file():
            raise RuntimeError(f'Missing native library: {p}')
        libs.append(p)
    return libs


def sign_apk(aligned_apk, out_apk, env):
    bt = Path(TC['build_tools'])
    apksigner_jar = bt / 'lib' / 'apksigner.jar'
    apksigner_bat = bt / 'apksigner.bat'
    keystore = OUT_DIR / 'debug.keystore'
    if not keystore.is_file():
        keytool = Path(TC['java_home']) / 'bin' / 'keytool.exe'
        run([
            keytool, '-genkeypair', '-v',
            '-keystore', keystore,
            '-alias', 'androiddebugkey',
            '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000',
            '-storepass', 'android', '-keypass', 'android',
            '-dname', 'CN=Android Debug,O=Android,C=US',
        ], env=env)

    if apksigner_jar.is_file():
        java_exe = Path(TC['java_home']) / 'bin' / 'java.exe'
        run([
            java_exe, '-jar', apksigner_jar, 'sign',
            '--ks', keystore, '--ks-pass', 'pass:android',
            '--key-pass', 'pass:android', '--out', out_apk, aligned_apk,
        ], env=env)
    elif apksigner_bat.is_file():
        run([
            apksigner_bat, 'sign',
            '--ks', keystore, '--ks-pass', 'pass:android',
            '--key-pass', 'pass:android', '--out', out_apk, aligned_apk,
        ], env=env)
    elif TC.get('apk_sign_py') and Path(TC['apk_sign_py']).is_file():
        shutil.copy2(aligned_apk, out_apk)
        run([sys.executable, TC['apk_sign_py'], out_apk], env=env)
    else:
        raise RuntimeError('No apksigner or apk_sign.py available')


def cmd_package():
    if STAGE_DIR.exists():
        shutil.rmtree(STAGE_DIR)
    STAGE_DIR.mkdir(parents=True, exist_ok=True)
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    env = java_env()
    bt = Path(TC['build_tools'])
    aapt2 = bt / 'aapt2.exe'
    zipalign = bt / 'zipalign.exe'
    d8_jar = bt / 'lib' / 'd8.jar'
    d8_bat = bt / 'd8.bat'
    java_exe = Path(TC['java_home']) / 'bin' / 'java.exe'
    javac_exe = Path(TC['java_home']) / 'bin' / 'javac.exe'

    res_zip = STAGE_DIR / 'res.zip'
    gen_dir = STAGE_DIR / 'gen'
    cls_dir = STAGE_DIR / 'classes'
    dex_dir = STAGE_DIR / 'dex'
    for d in (gen_dir, cls_dir, dex_dir):
        d.mkdir(parents=True, exist_ok=True)

    run([aapt2, 'compile', '--dir', ROOT / 'android' / 'res', '-o', res_zip], env=env)

    base_apk = STAGE_DIR / 'base.apk'
    run([
        aapt2, 'link',
        '-o', base_apk,
        '-I', TC['platform_jar'],
        '--manifest', ROOT / 'android' / 'AndroidManifest.xml',
        '--java', gen_dir,
        '--min-sdk-version', '29',
        '--target-sdk-version', str(TC['target_sdk']),
        '--auto-add-overlay',
        res_zip,
    ], env=env)

    sdl_java = sorted((Path(TC['rexsdk']) / 'thirdparty' / 'sdl3' / 'android-project' / 'app' / 'src' / 'main' / 'java').rglob('*.java'))
    java_files = sdl_java + sorted((ROOT / 'android' / 'src').rglob('*.java')) + sorted(gen_dir.rglob('*.java'))
    run([
        javac_exe, '-encoding', 'UTF-8', '-Xlint:-options',
        '-source', '1.8', '-target', '1.8',
        '-bootclasspath', TC['platform_jar'],
        '-d', cls_dir,
        *java_files,
    ], env=env)

    class_files = sorted(cls_dir.rglob('*.class'))
    if d8_jar.is_file():
        run([
            java_exe, '-cp', d8_jar, 'com.android.tools.r8.D8',
            '--min-api', '29',
            '--lib', TC['platform_jar'],
            '--output', dex_dir,
            *class_files,
        ], env=env)
    else:
        run([
            d8_bat, '--min-api', '29',
            '--lib', TC['platform_jar'],
            '--output', dex_dir,
            *class_files,
        ], env=env)

    unaligned = STAGE_DIR / 'unaligned.apk'
    shutil.copy2(base_apk, unaligned)
    libs = collect_so_files()
    with zipfile.ZipFile(unaligned, 'a') as zf:
        zf.write(dex_dir / 'classes.dex', 'classes.dex', compress_type=zipfile.ZIP_DEFLATED)
        for so in libs:
            zf.write(so, f'lib/arm64-v8a/{so.name}', compress_type=zipfile.ZIP_STORED)
        turnip = Path(TC['turnip_dir']) if TC.get('turnip_dir') else None
        if turnip and turnip.is_dir():
            for f in sorted(turnip.rglob('*')):
                if f.is_file():
                    rel = f.relative_to(turnip).as_posix()
                    zf.write(f, f'assets/drivers/turnip-gen8-v37/{rel}', compress_type=zipfile.ZIP_DEFLATED)

    aligned = STAGE_DIR / 'aligned.apk'
    run([zipalign, '-p', '-f', '4', unaligned, aligned], env=env)
    sign_apk(aligned, APK_OUT, env)
    print(f'Built APK: {APK_OUT} ({APK_OUT.stat().st_size / (1024 * 1024):.2f} MB)')


def cmd_install():
    if not APK_OUT.is_file():
        raise RuntimeError(f'APK missing: {APK_OUT}')
    run([TC['adb'], 'install', '-r', APK_OUT])


def cmd_push_data():
    src_root = ROOT / 'assets'
    if not (src_root / 'default.xex').is_file():
        raise RuntimeError(f'Missing {src_root / "default.xex"}')
    remote_base = f'{PKG_REMOTE}/game/base'
    run([TC['adb'], 'shell', f'mkdir -p {remote_base}'])
    for name in ('default.xex', 'amalga.toc', 'packs', 'movies', 'sound'):
        p = src_root / name
        if p.exists():
            run([TC['adb'], 'push', p, f'{remote_base}/'])
    run([TC['adb'], 'shell', f"find '{PKG_REMOTE}' -user shell -exec chmod a+rwX {{}} +"])


def cmd_logs():
    run([TC['adb'], 'shell', f'cat {PKG_REMOTE}/state/logs/spiderman3.log'], check=False)


if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'package'
    if cmd == 'package':
        cmd_package()
    elif cmd == 'install':
        cmd_install()
    elif cmd == 'push-data':
        cmd_push_data()
    elif cmd == 'logs':
        cmd_logs()
    else:
        raise SystemExit(f'Unknown command: {cmd}')
