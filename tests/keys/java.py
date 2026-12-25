#!/usr/bin/env python3
"""Write the keys and certificates of this folder into tests/same/src/Pems.java, where the comparison with the JDK finds them."""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
NAMES = ['ca', 'middle', 'server', 'rsa', 'other', 'expired', 'stray', 'mute', 'client', 'own']


def lines(name):
    with open('%s/%s.pem' % (HERE, name)) as f:
        return f.read().strip().split('\n')


out = ['package same;', '', '/** The keys and certificates of tests/keys. Written by tests/keys/java.py. */', 'final class Pems {']
for n in NAMES:
    out.append('    static final String %s =\n%s;' % (n.upper(), ' +\n'.join('        "%s\\n"' % s for s in lines(n))))
    out.append('    static final String %s_KEY = "%s";' % (n.upper(), ''.join(s for s in lines(n + '.key') if not s.startswith('-'))))
out += ['}', '']
with open(HERE + '/../same/src/Pems.java', 'w') as f:
    f.write('\n'.join(out))
