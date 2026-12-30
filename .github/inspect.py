# Temporary: prints how the published Palladium jar draws layers, so the converter can match it.
import re, subprocess, sys, zipfile
jar = sys.argv[1]
z = zipfile.ZipFile(jar)
names = z.namelist()
classes = [n[:-6] for n in names if n.endswith('.class')]
for n in classes:
    if re.search(r'palladium/(client/(animation|renderer/(entity|power))|compat/(geckolib|playeranim)|compat/[a-z]*anim)', n):
        print('CLASS', n.replace('net/threetag/palladium/', ''))
for n in names:
    if n.startswith('assets/') and '/palladium/' in n:
        print('ASSET', n)
wanted = [n for n in classes if re.search(
    r'compat/geckolib/client/(?!.*Armor)|client/renderer/entity/layer/(PackRenderLayer|ClientEntityRenderLayers|.*Manager)'
    r'|client/renderer/entity/layer/pack/(PackRenderLayer|CompoundPackRenderLayer|DefaultPackRenderLayer)(\$\w+)?$'
    r'|power/ability/(RenderLayerAbility|GeoLayer)'
    r'|client/animation/[^/]*(Manager|Loader|Animations|Layers)[^/]*$', n)]
keep = re.compile(r'^\s*\d+: (invoke\w+|ldc\w*|getfield|putfield|getstatic|instanceof|if\w+|goto|\w?return|tableswitch|lookupswitch|[fd]?const\w*|bipush|sipush)\b')
for n in wanted:
    out = subprocess.run(['javap', '-c', '-p', '-classpath', jar, n.replace('/', '.')], capture_output=True, text=True).stdout
    print('@@@', n.replace('net/threetag/palladium/', ''))
    for line in out.splitlines():
        if line and not line.startswith(' '):
            print(line)
        elif re.match(r'^  \S.*[);]$', line):
            print(line.replace('net.threetag.palladium.', 'p.').replace('net.minecraft.', 'm.'))
        elif keep.match(line):
            line = re.sub(r'#\d+(,\s*\d+)?\s*//\s*', '', line).strip()
            print('   ', line.replace('net/threetag/palladium/', 'p/').replace('net/minecraft/', 'm/').replace('java/lang/', ''))
