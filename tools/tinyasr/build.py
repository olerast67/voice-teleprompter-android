"""Builds libtinyasr_jni.so, the second speech engine, from source for the app's jniLibs.

    python tools/tinyasr/build.py --ndk PATH_TO_NDK [--work DIR] [--abis arm64-v8a,x86_64]

Clones tinyasr (GPL-3.0-or-later) at the pinned commit, builds its static library with cargo and links it with
tinyasr_jni.c into app/src/main/jniLibs/<abi>/. Needs git, NDK r28 and Rust with the Android targets:

    rustup target add aarch64-linux-android x86_64-linux-android

The built libraries are kept in git, so building the app needs neither Rust nor the NDK.
"""
import argparse
import hashlib
import os
import subprocess
import sys

REPO = 'https://github.com/dkaraush/tinyasr.git'
COMMIT = '39021c5372df3d311c9968583c60331e03ab097b'
API = 29
TARGETS = {'arm64-v8a': 'aarch64-linux-android', 'x86_64': 'x86_64-linux-android'}


def run(*cmd, **kw):
    print('+', ' '.join(cmd))
    subprocess.run(cmd, check=True, **kw)


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    root = os.path.dirname(os.path.dirname(here))
    ap = argparse.ArgumentParser()
    ap.add_argument('--ndk', default=os.environ.get('ANDROID_NDK_HOME'), required='ANDROID_NDK_HOME' not in os.environ)
    ap.add_argument('--work', default=os.path.join(root, 'build', 'tinyasr'))
    ap.add_argument('--abis', default=','.join(TARGETS))
    a = ap.parse_args()
    work = os.path.abspath(a.work)
    src = os.path.join(work, 'src')
    if not os.path.isdir(src):
        os.makedirs(work, exist_ok=True)
        run('git', 'clone', '-q', '--filter=blob:none', '--no-checkout', REPO, src)
        # The models folder is over 1 GB and isn't needed for the library.
        run('git', '-C', src, 'sparse-checkout', 'set', '--no-cone', '/*', '!/models/', '!/web/', '!/benchmark.html')
    run('git', '-C', src, 'checkout', '-q', COMMIT)

    host = {'win32': 'windows-x86_64', 'darwin': 'darwin-x86_64'}.get(sys.platform, 'linux-x86_64')
    exe = '.exe' if sys.platform == 'win32' else ''
    clang = os.path.join(a.ndk, 'toolchains', 'llvm', 'prebuilt', host, 'bin', 'clang' + exe)
    home = os.environ.get('CARGO_HOME') or os.path.join(os.path.expanduser('~'), '.cargo')
    sysroot = subprocess.run(['rustc', '--print', 'sysroot'], check=True, capture_output=True, text=True).stdout.strip()
    for abi in a.abis.split(','):
        target = TARGETS[abi]
        env = dict(os.environ, CARGO_TARGET_DIR=os.path.join(work, 'target'))
        # No paths of the build machine inside the library.
        env['CARGO_ENCODED_RUSTFLAGS'] = '\x1f'.join(
            f'--remap-path-prefix={p}={name}' for p, name in ((src, 'tinyasr'), (home, 'cargo'), (sysroot, 'rust')))
        run('cargo', 'rustc', '--release', '--features', 'c-api', '--lib', '--crate-type', 'staticlib', '--target', target, cwd=src, env=env)
        out = os.path.join(root, 'app', 'src', 'main', 'jniLibs', abi)
        os.makedirs(out, exist_ok=True)
        so = os.path.join(out, 'libtinyasr_jni.so')
        run(clang, f'--target={target}{API}', '-shared', '-O2', '-Wall', '-Wextra', '-fvisibility=hidden',
            '-ffile-prefix-map=' + here + '=tools', '-I' + os.path.join(src, 'include'),
            os.path.join(here, 'tinyasr_jni.c'), os.path.join(work, 'target', target, 'release', 'libtinyasr.a'),
            '-Wl,--gc-sections', '-Wl,--version-script=' + os.path.join(here, 'exports.map'), '-Wl,-s', '-Wl,--build-id=none',
            '-Wl,-z,max-page-size=16384', '-Wl,--no-undefined', '-Wl,-soname,libtinyasr_jni.so', '-lm', '-ldl', '-llog', '-o', so)
        data = open(so, 'rb').read()
        print(f'{abi}: {len(data)} bytes, sha256 {hashlib.sha256(data).hexdigest()}')


if __name__ == '__main__':
    main()
