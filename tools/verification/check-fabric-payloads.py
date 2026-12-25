"""Check the shipped Fabric payload registry against both receiver classes, not source overlays."""
import argparse
import collections
import os
from pathlib import Path
import re
import subprocess
import zipfile


def check(jar, javap):
    with zipfile.ZipFile(jar) as archive:
        expected = {Path(n).stem for n in archive.namelist()
                    if '/networking/payloads/' in n and n.endswith(('S2CPayload.class', 'C2SPayload.class')) and '$' not in n}
        legacy = 'dev/xantha/vss/networking/payloads/LegacyPayload.class' in archive.namelist()
    prefix = 'dev.xantha.vss.networking.'
    text = subprocess.check_output([javap, '-p', '-c', '-classpath', str(jar), prefix + 'VSSNetworking',
                                    prefix + 'client.VSSClientPacketHandlers'], encoding='utf8', errors='replace')
    registered, received = collections.Counter(), collections.Counter()
    current, codec = None, None
    for line in text.splitlines():
        match = re.search(r'/payloads/(\w+Payload)\.(TYPE|STREAM_CODEC):', line)
        if match:
            if match[2] == 'TYPE':
                current, codec = match[1], None
            else:
                codec = match[1]
        if ('Method codec:' if legacy else 'PayloadTypeRegistry.register:') in line:
            if current != codec or not current:
                raise ValueError(f'{jar}: codec mismatch {current}/{codec}')
            registered[current] += 1
        if legacy:
            if 'ClientLoginNetworking.registerGlobalReceiver:' in line:
                received[current] += 1
            if 'Method receive:' not in line:
                continue
            client = 'function/Consumer;' in line
        else:
            if 'Networking.registerGlobalReceiver:' not in line:
                continue
            client = 'Client' in line
        if not current or client != current.endswith('S2CPayload'):
            raise ValueError(f'{jar}: wrong receiver for {current}')
        received[current] += 1
    if not expected or registered != collections.Counter(expected) or received != collections.Counter(expected):
        raise ValueError(f'{jar}: missing codecs={sorted(expected - registered.keys())}, '
                         f'missing receivers={sorted(expected - received.keys())}, '
                         f'unexpected/duplicate={registered - collections.Counter(expected)}, '
                         f'{received - collections.Counter(expected)}')
    print(f'{jar.name}: {len(expected)} codecs and receivers OK')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jars', nargs='+', type=Path)
    parser.add_argument('--javap', default=str(Path(os.environ['JAVA_HOME']) / 'bin' / 'javap')
                        if 'JAVA_HOME' in os.environ else 'javap')
    args = parser.parse_args()
    for path in args.jars:
        check(path, args.javap)
