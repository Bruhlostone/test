# Temporary: prints how the published Palladium jar draws layers, so the converter can match it.
import re, subprocess, sys, zipfile
jar = sys.argv[1]
z = zipfile.ZipFile(jar)
names = z.namelist()
classes = [n[:-6] for n in names if n.endswith('.class')]
for n in classes:
    b = z.read(n + '.class')
    for needle in (b'entity animations', b'animation_controllers', b'player_animations', b'data_attachment', b'ability_animation_timer_value'):
        if needle in b:
            print('HAS', needle.decode(), n.replace('net/threetag/palladium/', ''))
for n in names:
    if n.startswith('assets/') and re.search(r'player_anim|animation', n):
        print('ASSET', n)
wanted = [n for n in classes if re.search(
    r'pack/(ClientEntityRenderLayers|PackRenderLayerRenderer|PackRenderLayerProvider\$Lookup)$'
    r'|client/renderer/power/PowerRenderer(Manager)?$'
    r'|power/ability/RenderLayerAbility$|compat/geckolib/(GeckoAbilityHandler|client/GeckoClientAbilityHandler)$'
    r'|client/util/DynamicIdentifier$|client/texture/(ConfiguredTexture|DynamicTexture\$Codecs)$'
    r'|client/texture/transformer/(ColorTransformer|OverlayTransformer)$'
    r'|client/animation/PackAnimationControllerManager$', n)]
# the libraries Palladium draws with: which file paths become which ids
jars = [jar]
import glob, io, os
for n in names:
    if n.startswith('META-INF/jarjar/') and 'nimation' in n:
        open('pal.jar', 'wb').write(z.read(n))
        jars.append('pal.jar')
gecko = glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/**/geckolib-neoforge*[0-9].jar'), recursive=True)
extra = []
for j in jars[1:] + gecko[:1]:
    zj = zipfile.ZipFile(j)
    for n in zj.namelist():
        if n.endswith('.class') and re.search(r'(cache/GeckoLibResources|loading/UniversalAnimLoader|neoforge/PlayerAnimationLibModInit|PlayerAnimResources)$', n[:-6]):
            extra.append((j, n[:-6]))
mc = [p for p in glob.glob('build/**/*.jar', recursive=True) if 'net/minecraft/client/model/player/PlayerModel.class' in zipfile.ZipFile(p).namelist()]
for n in ('client/model/player/PlayerModel', 'client/model/HumanoidModel', 'client/renderer/entity/player/AvatarRenderer',
          'client/renderer/entity/LivingEntityRenderer', 'client/renderer/entity/state/AvatarRenderState'):
    if mc:
        sig = subprocess.run(['javap', '-p', '-classpath', mc[0], 'net.minecraft.' + n.replace('/', '.')], capture_output=True, text=True).stdout
        print('@@SIG', n)
        print(sig.replace('net.minecraft.', 'm.'))
keep = re.compile(r'^\s*\d+: (invoke\w+|ldc\w*|getfield|putfield|getstatic|instanceof|if\w+|goto|\w?return|tableswitch|lookupswitch|[fd]?const\w*|bipush|sipush)\b')
for jar_path, n in [(jar, n) for n in wanted] + extra:
    out = subprocess.run(['javap', '-c', '-p', '-classpath', jar_path, n.replace('/', '.')], capture_output=True, text=True).stdout
    print('@@@', n.replace('net/threetag/palladium/', ''))
    for line in out.splitlines():
        if line and not line.startswith(' '):
            print(line)
        elif re.match(r'^  \S.*[);]$', line):
            print(line.replace('net.threetag.palladium.', 'p.').replace('net.minecraft.', 'm.'))
        elif keep.match(line):
            line = re.sub(r'#\d+(,\s*\d+)?\s*//\s*', '', line).strip()
            print('   ', line.replace('net/threetag/palladium/', 'p/').replace('net/minecraft/', 'm/').replace('java/lang/', ''))
