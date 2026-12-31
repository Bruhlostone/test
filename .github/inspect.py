# Temporary: prints how the published Palladium jar poses first-person arm layers.
import subprocess, sys, zipfile
jar = sys.argv[1]
def javap(name, only=None):
    out = subprocess.run(['javap', '-c', '-p', '-classpath', jar, name], capture_output=True, text=True).stdout
    print('@@@', name)
    show = only is None
    for line in out.splitlines():
        line = line.replace('net.threetag.palladium.', 'p.').replace('net.minecraft.', 'm.').replace('net/minecraft/', 'm/').replace('net/threetag/palladium/', 'p/')
        if line.startswith('  ') and not line.startswith('    '):
            show = only is None or any(k in line for k in only)
        if show:
            print(line)
base = 'net.threetag.palladium.'
javap(base + 'mixin.client.AvatarRendererMixin')
javap(base + 'compat.geckolib.client.layer.GeoRenderLayerRenderer', ['lambda$adjustModelBonesForRender', 'void adjustModelBonesForRender'])
javap(base + 'compat.geckolib.client.layer.GeoRenderLayerRenderer$ArmorSegment')
z = zipfile.ZipFile(jar)
for n in z.namelist():
    if n.startswith('net/threetag/palladium/') and n.endswith('.class') and b'submitArm' in z.read(n):
        print('USES submitArm', n)
