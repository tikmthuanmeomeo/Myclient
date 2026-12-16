import glob, json, os, sys, zipfile

BASE = 'base/SoberClient-patched.jar'
OUT = 'out/SoberClient-SpeedMine.jar'
NEW_MIXINS = ['SpeedMineAttackMixin', 'SpeedMineSequenceAccessor', 'SpeedMinePacketMixin', 'ModuleManagerFilterMixin',
              'RotationSyncMixin', 'SilentMovementMixin', 'InputForwardMixin', 'PlayerInputPacketMixin', 'SilentModelMixin']

cands = [p for p in glob.glob('build/libs/*.jar') if not p.endswith('-sources.jar') and not p.endswith('-dev.jar')]
if len(cands) != 1:
    sys.exit('expected exactly one built jar, got %s' % cands)
built = zipfile.ZipFile(cands[0])
base = zipfile.ZipFile(BASE)

# every class the repo compiles (all of dev/sober/**) replaces the same class in the base jar
new_entries = {n: built.read(n) for n in built.namelist() if n.startswith('dev/sober/') and n.endswith('.class')}
need = ['dev/sober/modules/SpeedMine.class', 'dev/sober/modules/ModuleFilter.class', 'dev/sober/mixin/ModuleManagerFilterMixin.class',
        'dev/sober/modules/ZenoCrystal.class', 'dev/sober/modules/ZenoAnchor.class', 'dev/sober/modules/ZenoWeb.class',
        'dev/sober/modules/RotationManager.class', 'dev/sober/modules/SilentRotation.class', 'dev/sober/modules/RelativeInput.class',
        'dev/sober/mixin/RotationSyncMixin.class', 'dev/sober/mixin/SilentMovementMixin.class', 'dev/sober/mixin/SilentModelMixin.class']
for n in need:
    if n not in new_entries:
        sys.exit('missing in built jar: ' + n)

cfg = json.loads(base.read('soberclient.mixins.json'))
for m in NEW_MIXINS:
    if m not in cfg['client']:
        cfg['client'].append(m)

os.makedirs('out', exist_ok=True)
with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED) as z:
    for info in base.infolist():
        n = info.filename
        if n == 'soberclient.mixins.json':
            z.writestr(n, json.dumps(cfg, indent=2))
        elif n.startswith('dev/sober/modules/SpeedMine') and n.endswith('.class'):
            continue  # old module (incl. SpeedMine$Mode) removed
        elif n in new_entries:
            continue
        else:
            z.writestr(info, base.read(n))
    for n, data in new_entries.items():
        z.writestr(n, data)
print('wrote', OUT, 'new entries:', len(new_entries))
