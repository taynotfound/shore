"""Check that the app and the resources it references are present."""
from pathlib import Path
import json
import re
import subprocess

root = Path(__file__).resolve().parents[1]
app = root / 'app'
assert all((app / name).is_file() for name in ['main.js', 'style.css'])
for reference in ['assets/wallpapers/catalog.js', 'assets/adaptive-ink.js', 'assets/font-catalog.js']:
    assert (app / reference).is_file(), 'Missing runtime catalogue: ' + reference
for filename in ['index.html']:
    source = (app / filename).read_text()
    pattern = r'(?:src|href)=[\"\']([^\"\']+)' if filename.endswith('.html') else r'from\s+[\"\']([^\"\']+)'
    for reference in re.findall(pattern, source):
        if ':' in reference or reference.startswith('$'):
            continue
        assert (app / reference).is_file(), 'Missing bundled resource: ' + reference
        if filename.endswith('.js'):
            assert reference.startswith(('./', '../')), 'Module imports must be relative paths'
for css in app.rglob('*.css'):
    for reference in re.findall(r'url\([\"\']?([^\)\"\']+)', css.read_text()):
        if ':' not in reference:
            assert (css.parent / reference.split('?')[0]).is_file(), 'Missing CSS resource: ' + reference
# These resource names are constructed at runtime, so HTML/CSS reference checks cannot find them.
walls = json.loads((app / 'assets/wallpapers/SOURCES.json').read_text())
for wall in walls:
    for field in ['src', 'thumb']:
        assert (app / wall[field]).is_file(), 'Missing wallpaper: ' + wall[field]
    wall_id = wall['id']
    for suffix in ['study-soft', 'field-blur', 'field-frost', 'field-clear']:
        assert (app / ('assets/materials/' + wall_id + '-' + suffix + '.jpg')).is_file(), 'Missing registered material: ' + wall_id + '/' + suffix
    assert (app / ('assets/wallpapers/' + wall_id + '-panel.jpg')).is_file(), 'Missing panel backdrop: ' + wall_id
for icon in ['stremio', 'netflix', 'disneyplus', 'youtube', 'appletv', 'primevideo', 'abciview', 'sbs', 'applemusic', 'art', 'apps', 'settings']:
    assert (app / ('assets/icons/' + icon + '.svg')).is_file(), 'Missing icon: ' + icon
# Add-ons are fetched by name when switched on (main.js, ADDONS), so the startup page must not load them.
addon_files = sorted(set(re.findall(r"'(addons/[\w-]+\.(?:js|css))'", (app / 'main.js').read_text())))
assert addon_files, 'No add-on files found in main.js'
for reference in addon_files:
    assert (app / reference).is_file(), 'Missing add-on file: ' + reference
    assert reference not in (app / 'index.html').read_text(), 'Add-ons load on demand, not from index.html: ' + reference
for script in sorted((app / 'addons').glob('*.js')):
    assert 'addons/' + script.name in addon_files, 'Add-on file not listed in main.js ADDONS: ' + script.name
    subprocess.run(['node', '--check', str(script)], check=True)
# A player button gets the class pl-<id> (prev, toggle, next, ...), so a bare .pl-<id> rule would restyle the button.
player_ids = re.search(r"var PB = \[([^\]]*)\]", (app / 'addons/player.js').read_text()).group(1)
for button in re.findall(r"'(\w+)'", player_ids):
    for selector in re.findall(r"(?<![\w-])\.pl-" + button + r"(?![\w-])", (app / 'addons/player.css').read_text()):
        raise AssertionError('player.css has a bare .pl-' + button + ' rule that also matches the ' + button + ' button; name the class differently')
print('Bundled resources and ' + str(len(addon_files)) + ' add-on files are valid.')
# Community themes (themes/index.json): the TV drops what it doesn't know, but a pull request should not add it.
kotlin = (root / 'android/app/src/main/java/app/cleanframe/tv')
state = (kotlin / 'ShoreState.kt').read_text()
values = {k: re.findall(r'"([^"]+)"', v) for k, v in re.findall(r'"(\w+)" to listOf\(([^)]*)\)', state.split('val VALUES')[1].split('val DEFAULTS')[0])}
values['font'] = re.findall(r'"(\w+)" to "', (kotlin / 'Design.kt').read_text().split('val names = linkedMapOf(')[1].split(')')[0])
for toggle in re.findall(r'"(\w+)"', state.split('val TOGGLES = listOf(')[1].split(')')[0]):
    values.setdefault(toggle, ['off', 'on'])
look = re.findall(r'"(\w+)"', (kotlin / 'Community.kt').read_text().split('val LOOK = listOf(')[1].split(')')[0])
wall_ids = {wall['id'] for wall in walls}
themes = json.loads((root / 'themes/index.json').read_text())['themes']
seen = set()
for theme in themes:
    tid = theme.get('id', '')
    assert re.fullmatch(r'[a-z0-9][a-z0-9-]{0,39}', tid) and tid not in seen, 'Community theme needs a unique lower-case id: ' + repr(tid)
    seen.add(tid)
    assert 0 < len(theme.get('name', '').strip()) <= 40 and len(theme.get('author', '')) <= 40 and len(theme.get('description', '')) <= 120, 'Community theme name/author/description too long or empty: ' + tid
    assert theme.get('look'), 'Community theme has no look: ' + tid
    for key, value in theme['look'].items():
        assert key in look, 'Community theme ' + tid + ' sets ' + key + ', which is not a Look setting'
        assert value in values.get(key, []), 'Community theme ' + tid + ': ' + key + ' cannot be ' + repr(value)
    assert theme.get('wallpaper', '') in wall_ids | {''}, 'Community theme ' + tid + ' names an unknown wallpaper'
print(str(len(themes)) + ' community themes are valid.')
