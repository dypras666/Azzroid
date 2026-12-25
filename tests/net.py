#!/usr/bin/env python3
"""Run the test apps that need a server against tests/server.py ("tls": tests/tls_server.py), and print what they find wrong.

    tests/net.py [APP...]      apps from tests/apps/out, "http" if none is named; the environment variable AZZROID names another program
"""
import json, os, shutil, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
AZZROID = os.environ.get('AZZROID', HERE + '/../target/fast/azzroid')


def run(app, ports, folder):
    files = '%s/id.azzura.test.%s/data/files' % (folder, app)
    os.makedirs(files)
    with open(files + '/ports.json', 'w') as f:
        json.dump(ports, f)
    limit = os.environ.get('LIMIT', '120000')
    p = subprocess.run([AZZROID, '--data', folder, '--lang', 'en', '--verbose', '--do', 'until %s CHECKS PASS; shot %s/%s.png' % (limit, folder, app), '%s/apps/out/%s.apk' % (HERE, app)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    try:
        with open(files + '/result.txt') as f:
            result = f.read()
    except OSError:
        result = 'It has not come to an end.\n' + p.stdout.decode('utf-8', 'replace')
    print('%s: %s' % (app, result))
    if os.environ.get('LOG'):
        print(p.stdout.decode('utf-8', 'replace'))
    return result.startswith('ALL ')


def main(apps):
    return all([with_server('tls_server.py' if a == 'tls' else 'server.py', a) for a in apps])


def with_server(name, app):
    server = subprocess.Popen([sys.executable, HERE + '/' + name, '--until-eof'], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    folder = tempfile.mkdtemp()
    try:
        ports = json.loads(server.stdout.readline())
        return run(app, ports, folder)
    finally:
        server.stdin.close()
        server.wait()
        shutil.rmtree(folder)


if __name__ == '__main__':
    sys.exit(0 if main(sys.argv[1:] or ['http']) else 1)
