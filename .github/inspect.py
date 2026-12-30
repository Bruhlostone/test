# Temporary: prints the published signatures the animation code hooks into.
import re, subprocess, sys, zipfile, glob, os
jar = sys.argv[1]
mc = [p for p in glob.glob('build/**/*.jar', recursive=True)
      if 'net/minecraft/client/model/player/PlayerModel.class' in zipfile.ZipFile(p).namelist()]
mc += [p for p in glob.glob(os.path.expanduser('~/.gradle/**/*.jar'), recursive=True)
       if not mc and 'net/minecraft/client/model/player/PlayerModel.class' in zipfile.ZipFile(p).namelist()]
print('MC', mc[:2])
def javap(cp, name, code=None):
    out = subprocess.run(['javap', '-p'] + (['-c'] if code else []) + ['-classpath', cp, name], capture_output=True, text=True).stdout
    print('@@@', name)
    method = None
    for line in out.splitlines():
        line = line.replace('net.threetag.palladium.', 'p.').replace('net.minecraft.', 'm.')
        if not line.startswith('    '):
            if code is None or re.search(code, line):
                print(line)
            method = line
        elif code and method and re.search(code, method) and re.search(r'invoke|putfield', line):
            print('   ', re.sub(r'^.*?(invoke\w+|putfield)\s+#\d+(,\s*\d+)?\s*//\s*', r'\1 ', line).replace('net/minecraft/', 'm/').replace('net/threetag/palladium/', 'p/').replace('java/lang/', ''))
for n in ('power.ability.AbilityInstance', 'power.ability.AnimationTimer', 'power.ability.AbilityUtil', 'power.PowerUtil'):
    javap(jar, 'net.threetag.palladium.' + n)
if mc:
    javap(mc[0], 'net.minecraft.client.renderer.entity.LivingEntityRenderer', r' submit\(.*LivingEntityRenderState')
    javap(mc[0], 'net.minecraft.client.renderer.entity.player.AvatarRenderer', r'renderHand|setupRotations')
    javap(mc[0], 'net.minecraft.client.model.player.PlayerModel', r'setupAnim')
    javap(mc[0], 'net.minecraft.client.model.HumanoidModel', r'setupAnim')
    javap(mc[0], 'net.minecraft.world.entity.WalkAnimationState')
    javap(mc[0], 'net.minecraft.client.Options', r'CameraType|bobView')
    javap(mc[0], 'net.minecraft.client.renderer.entity.state.EntityRenderState', r'partialTick')
z = zipfile.ZipFile(jar)
for n in z.namelist():
    if n.endswith('.mixins.json') or n.endswith('mixins.json'):
        print('@@@', n, z.read(n).decode())
