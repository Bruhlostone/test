# Prints the data fields each Palladium codec reads, taken from the published jar with javap.
import glob, re, subprocess, sys, zipfile
jar = glob.glob('/home/runner/.gradle/caches/modules-2/files-2.1/maven.modrinth/threetag-palladium/**/*.jar', recursive=True)[0]
names = [n[:-6] for n in zipfile.ZipFile(jar).namelist() if n.endswith('.class')]
wanted = [n for n in names if re.search(r'net/threetag/palladium/(power/|logic/|icon/|condition/)', n)
          or re.search(r'(Ability|Condition|Icon|Serializer|Properties|Type|Mode|Operator|Behaviour|SwingingArm)[^/]*$', n) and n.startswith('net/threetag/palladium/')]
for i in range(0, len(wanted), 60):
    out = subprocess.run(['javap', '-c', '-p', '-classpath', jar] + wanted[i:i+60], capture_output=True, text=True).stdout
    cls = None; seen = []
    def flush():
        if cls and seen:
            print('@@', cls, ' | '.join(seen))
    for line in out.splitlines():
        m = re.match(r'^(?:[\w ]*)(?:class|interface) ([\w.$]+)', line)
        if m:
            flush(); cls = m.group(1).replace('net.threetag.palladium.', ''); seen = []; continue
        m = re.search(r'// String (.*)$', line)
        if m: seen.append('"%s"' % m.group(1)); continue
        m = re.search(r'invoke\w+ .*// (?:Interface)?Method .*?\.?(optionalFieldOf|fieldOf|lenientOptionalFieldOf|hashedCodec|codec|listOf|byNameCodec|fromEnum|withAlternative|either):', line)
        if m: seen.append(m.group(1)); continue
        m = re.search(r'getstatic .*// Field ([\w/$]*?)([\w$]+)\.(\w*CODEC\w*|TYPE_\w+|FLOAT|INT|BOOL|STRING|DOUBLE):', line)
        if m: seen.append(m.group(2) + '.' + m.group(3))
    flush()

# Helper types outside the packages above, plus the data files Palladium itself ships.
extra = [n for n in names if n.startswith('net/threetag/palladium') and re.search(r'/(\w*Comparator|AbilityColor|ArmSetting|PlayerSlot|TextureSource|ParsedCommands|IntValueHolder)(\$\w+)?$', n)]
for n in extra:
    out = subprocess.run(['javap', '-c', '-p', '-classpath', jar, n], capture_output=True, text=True).stdout
    strings = re.findall(r'// String (.*)$', out, re.M)
    print('##', n.replace('net/threetag/palladium', ''), strings)
z = zipfile.ZipFile(jar)
for n in z.namelist():
    if re.match(r'data/[\w]+/palladium/(size_change_type|power)/.*\.json$', n):
        print('%%', n, ' '.join(z.read(n).decode().split())[:600])

for n in ('entity.sizechange.SizeChangeType', 'power.ability.AbilityReference', 'power.ability.SizeAbility', 'logic.condition.CommandResultCondition'):
    out = subprocess.run(['javap', '-c', '-p', '-constants', '-classpath', jar, 'net.threetag.palladium.' + n], capture_output=True, text=True).stdout
    keep = [l.strip() for l in out.splitlines() if re.search(r'ldc|[fid]const|bipush|sipush|optionalFieldOf|orElse|lambda\$|^\s*(public|private|static)', l)]
    print('BEGIN', n)
    for l in keep[:220]:
        print('>>', l[:200])

# Model layer id mapping.
for n in [x for x in names if re.search(r'net/threetag/palladium/.*(ModelLayerManager|ModelLayerLocationCodec)[^/]*$', x)]:
    out = subprocess.run(['javap', '-c', '-p', '-constants', '-classpath', jar, n.replace('/', '.')], capture_output=True, text=True).stdout
    print('BEGINML', n)
    for l in out.splitlines():
        if re.search(r'ldc|invoke|iconst|bipush|public|private|static \{', l):
            print('ml>', l.strip()[:220])
