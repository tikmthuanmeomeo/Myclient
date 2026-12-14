import glob, json, sys, zipfile

BASE = 'base/SoberClient.jar'
OUT = 'out/SoberClient-SpeedMine.jar'
REFMAP = 'sober-speedmine-refmap.json'
NEW_MIXINS = ['SpeedMineAttackMixin', 'SpeedMineSequenceAccessor', 'SpeedMinePacketMixin', 'ModuleManagerFilterMixin', 'ZioCrystalSpawnMixin', 'ZioCrystalMovementMixin', 'ZioCrystalRenderMixin']

print('built jar entries:', *zipfile.ZipFile(glob.glob('build/libs/*.jar')[0]).namelist(), sep='\n  ')
cands = [p for p in glob.glob('build/libs/*.jar') if not p.endswith('-sources.jar') and not p.endswith('-dev.jar')]
if len(cands) != 1:
    sys.exit('expected exactly one built jar, got %s' % cands)
built = zipfile.ZipFile(cands[0])
base = zipfile.ZipFile(BASE)

def is_new(name):
    return (name.startswith('dev/sober/modules/SpeedMine') and name.endswith('.class')) \
        or name == 'dev/sober/modules/ModuleFilter.class' \
        or name == 'dev/sober/setting/DoubleSetting.class' \
        or name == 'dev/sober/modules/FakePlayer.class' \
        or (name.startswith('dev/sober/modules/ZioCrystal') and name.endswith('.class')) \
        or (name.startswith('dev/sober/mixin/ZioCrystal') and name.endswith('.class')) \
        or name == 'dev/sober/mixin/ModuleManagerFilterMixin.class' \
        or (name.startswith('dev/sober/mixin/SpeedMine') and name.endswith('.class'))

new_entries = {n: built.read(n) for n in built.namelist() if is_new(n)}
need = ['dev/sober/modules/SpeedMine.class', 'dev/sober/mixin/SpeedMineAttackMixin.class',
        'dev/sober/mixin/SpeedMineSequenceAccessor.class', 'dev/sober/mixin/SpeedMinePacketMixin.class',
        'dev/sober/modules/ModuleFilter.class', 'dev/sober/mixin/ModuleManagerFilterMixin.class',
        'dev/sober/modules/ZioCrystal.class', 'dev/sober/mixin/ZioCrystalSpawnMixin.class', 'dev/sober/mixin/ZioCrystalMovementMixin.class', 'dev/sober/mixin/ZioCrystalRenderMixin.class',
        'dev/sober/setting/DoubleSetting.class', 'dev/sober/modules/FakePlayer.class']
for n in need:
    if n not in new_entries:
        sys.exit('missing in built jar: ' + n)

cfg = json.loads(base.read('soberclient.mixins.json'))
for m in NEW_MIXINS:
    if m not in cfg['client']:
        cfg['client'].append(m)

import os
os.makedirs('out', exist_ok=True)
with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED) as z:
    for info in base.infolist():
        n = info.filename
        if n == 'soberclient.mixins.json':
            z.writestr(n, json.dumps(cfg, indent=2))
        elif (n.startswith('dev/sober/modules/SpeedMine') and n.endswith('.class')):
            continue  # old module (incl. SpeedMine$Mode) removed
        elif n in new_entries:
            continue
        else:
            z.writestr(info, base.read(n))
    for n, data in new_entries.items():
        z.writestr(n, data)
print('wrote', OUT, 'new entries:', sorted(new_entries))
