"""Check source paths, known private font blobs and common credential patterns.

This is a bounded release check, not a licence or complete secret audit.
"""
from pathlib import Path
import hashlib
import json
import re
import subprocess

from font_assets import ROOT


def git(*args):
    return subprocess.check_output(['git', *args], cwd=ROOT)


candidates = set(git('ls-files', '--cached', '--others', '--exclude-standard', '-z').decode().split('\0')) - {''}
objects = git('rev-list', '--objects', '--all').decode().splitlines()
findings = []
font_suffixes = {'.ttf', '.otf', '.woff', '.woff2', '.eot'}
private_suffixes = {'.p12', '.pem', '.key', '.csr', '.wgt'}


def forbidden(name):
    path = Path(name)
    return (name.startswith(('.local/', 'dist/', 'node_modules/', 'app/assets/private-fonts/',
                                    'explorations/', 'docs/research/', 'docs/articles/'))
            or path.suffix.lower() in private_suffixes
            or (path.name.startswith('PP') and path.suffix.lower() in font_suffixes)
            or path.name.startswith('.env.')
            or path.name in {'certificate-password.txt', 'profiles.xml', '.env', 'session.json'})


public_fonts = {'app/assets/manrope.woff2': 'e310b55a7fd9677f5e3555e6c6c4d064fa1f1d24393f0ddbe217cea12a8c432f',
                # Google Fonts Manrope v20 subsets (SIL OFL), loaded only for Cyrillic and extended Latin letters.
                'app/assets/manrope-cyrillic.woff2': 'c268b459a9329e59fecf39a17618efd44c71735532048d60b12aab76a8c14914',
                'app/assets/manrope-latin-ext.woff2': '3911b66d9f2e005a4b989223405d0e5032619c668597ba467cc76a23c8fffcfb',
                # Native interface: Google Fonts ofl/manrope/Manrope[wght].ttf (SIL OFL), the variable font Compose draws with.
                'android/app/src/main/assets-android/fonts/Manrope.ttf': '3ae11c49db0455a3cc33e37d380f20fdb8c7f8b41dc07625c177e3d87a9d6ae6',
                # Static weights cut from it by scripts/build-native-fonts.py; Compose draws Manrope from these.
                'android/app/src/main/assets-android/fonts/manrope/Manrope-200.ttf': '002a024302aed3e4df761e0c02e89eb11c85bd1b12640c4904a4e0b3f0dcb63f',
                'android/app/src/main/assets-android/fonts/manrope/Manrope-300.ttf': 'e1db27bf34999e038df7527206c5f5c87ede20ee7464e148c453b5607280752d',
                'android/app/src/main/assets-android/fonts/manrope/Manrope-400.ttf': '2602c71d1f36c96da0022706f15da7d51102d19d10510b77b5a39bf861122807',
                'android/app/src/main/assets-android/fonts/manrope/Manrope-500.ttf': '729037f5dc28daa949c5ce8e69d945bf14faf2649db737e6eb085c120c778dd0',
                'android/app/src/main/assets-android/fonts/manrope/Manrope-600.ttf': '2b2ab8c077256d2849465199657f042e36588a7b88d345acd2ab4e5807ebef99',
                'android/app/src/main/assets-android/fonts/manrope/Manrope-700.ttf': 'f9696798e2d82d52207ac00c4462bc86999d371ab87401db4067feb3def4d27b',
                'android/app/src/main/assets-android/fonts/manrope/Manrope-800.ttf': 'fd48ef02aef3f232b44f7ba94c54316a0d2a079eb04bcadb08ece575e624ae1a'}
for record in json.loads((ROOT / 'app/assets/fonts/SOURCES.json').read_text()):
    if Path(record['file']).suffix.lower() in font_suffixes:
        public_fonts['app/assets/fonts/' + record['file']] = record['sha256']

for name in sorted(candidates):
    if forbidden(name):
        findings.append('Private/generated source path: ' + name)
    path = ROOT / name
    if path.is_symlink():
        findings.append('Symlink in public source: ' + name)
        continue
    if not path.is_file():
        continue
    if path.suffix.lower() in font_suffixes:
        if name not in public_fonts or hashlib.sha256(path.read_bytes()).hexdigest() != public_fonts[name]:
            findings.append('Unrecognised or changed public font: ' + name)
    try:
        content = path.read_text()
    except UnicodeError:
        continue
    # Print filenames only, so a failing check does not leak a matched credential.
    patterns = [r'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----',
                r'gh[pousr]_[A-Za-z0-9]{25,}', r'github_pat_[A-Za-z0-9_]{25,}',
                r'AKIA[A-Z0-9]{16}']
    if any(re.search(pattern, content) for pattern in patterns):
        findings.append('Credential pattern: ' + name)

object_ids = {line.split(' ', 1)[0] for line in objects}
for line in objects:
    parts = line.split(' ', 1)
    if len(parts) == 2 and forbidden(parts[1]):
        findings.append('Private/generated path in reachable Git history: ' + parts[1])
private_root = ROOT / '.local/research/font-candidates'
private_fonts = [p for p in private_root.rglob('*') if p.is_file() and p.name.startswith('PP') and p.suffix.lower() in font_suffixes]
for path in private_fonts:
    if git('hash-object', str(path)).decode().strip() in object_ids:
        findings.append('Known proprietary font bytes in Git history: ' + path.name)

for name in ['app/assets/fonts/geist/OFL.txt', 'app/assets/fonts/newsreader/OFL.txt', 'app/assets/fonts/inter/OFL.txt', 'app/assets/fonts/outfit/OFL.txt', 'app/assets/fonts/spacegrotesk/OFL.txt', 'app/assets/fonts/sora/OFL.txt', 'app/assets/fonts/playfair/OFL.txt', 'app/assets/manrope-OFL.txt']:
    if not (ROOT / name).is_file():
        findings.append('Missing public font licence: ' + name)

if findings:
    raise SystemExit('\n'.join(sorted(set(findings))[:20]) + '\nTotal findings: ' + str(len(set(findings))))
print('Public-source checks passed for ' + str(len(candidates)) + ' candidate files and reachable Git paths.')
print('Compared ' + str(len(private_fonts)) + ' local proprietary font files with reachable Git objects.')
if not private_fonts:
    print('No private fonts on this machine; known-font byte comparison was skipped.')
print('Also review third-party notices, full history, GitHub logs and release assets before publication.')
