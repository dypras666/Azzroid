#!/usr/bin/env python3
"""Install Azzroid on SigerOS and use Android apps there, in QEMU. Usage: tests/vm.py DIR (pictures go there)
Needs package/build.sh and tests/apps/build.sh to have run, also for the apps named below, and a checkout of SigerOS with a
test image; the top of its tests/vm.py says how to make one. The checkout is ../amrbianos, or where SIGEROS says;
SIGEROS_IMAGE names another image. The apps that use the network talk to servers of this computer, through tests/forward.rs."""
import glob, http.server, json, os, re, shutil, subprocess, sys, tempfile, threading, time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SIGEROS = os.path.abspath(os.environ.get("SIGEROS", f"{ROOT}/../amrbianos"))
IMAGE = os.environ.get("SIGEROS_IMAGE", f"{SIGEROS}/build/sigeros-test.img")
sys.path.insert(0, f"{SIGEROS}/tests")
import vm as sigeros  # noqa: E402
from vm import VM, check  # noqa: E402

APPS = "counter", "snake", "language"
# These check something by themselves, those of the second line with servers of this computer.
CHECKS = "threads", "streams", "descriptors", "gson", "xml", "pages", "status", "denied", "retrofit"
ONLINE = {"http": "server.py", "tls": "tls_server.py"}
DATA = "/home/budi/.local/share/azzroid/id.azzura.test"
SAVED = f"{DATA}.counter/data/shared_prefs/counter.prefs"
# Where the contents of a window that is 360 wide begin on the screen of the test, and the counter's button in it.
X, Y = 460, 80
BUTTON = X + 98, Y + 168


class Files(http.server.BaseHTTPRequestHandler):
    files = {}

    def do_GET(self):
        with open(self.files[self.path[1:]], "rb") as f:
            d = f.read()
        self.send_response(200); self.send_header("Content-Length", str(len(d))); self.end_headers(); self.wfile.write(d)

    def log_message(self, *a):
        pass


def running(v):
    """The numbers of the processes that run an app."""
    return [m[1] for m in re.finditer(r"(?m)^ *(\d+) .*/usr/bin/azzroid", v.sh("ps | grep /usr/bin/azzroid")[1]) if "grep" not in m[0]]


def launch(v, name):
    """Find a file by its name, as with Super+Space, and open it."""
    v.key("meta_l", "spc"); time.sleep(0.5); v.type(name); time.sleep(0.7); v.shot(f"{name}-0-search"); v.key("ret"); time.sleep(1.5)


def screen(v):
    """Log in on the screen."""
    at = len(v.log); v.sh(f"kill {v.desktop()}")
    v.wait(r"desktop: 1280x800 ready", 15, at); time.sleep(1); v.type("rahasia\n"); time.sleep(2)


def checks(v, get, ports):
    """The apps that check something by themselves, without a window."""
    # One that nobody listens at stays closed.
    forward = " ".join(str(n) for d in ports.values() for name, n in d.items() if isinstance(n, int) and name not in ("closed", "udp"))
    v.sh(f"wget {get}/forward -O /tmp/forward; chmod 755 /tmp/forward"); v.sh(f"/tmp/forward 10.0.2.2 {forward} > /tmp/forward.txt &"); time.sleep(0.5)
    for a in (*CHECKS, *ONLINE):
        files = f"{DATA}.{a}/data/files"
        v.sh(f"su budi -c 'wget {get}/{a}.apk -O /tmp/{a}.apk; mkdir -p {files}'")
        if a in ports:
            v.sh(f"su budi -c 'wget {get}/{a}.json -O {files}/ports.json'")
        c, o = v.sh(f"su budi -c 'azzroid --lang en --do \"until 60000 CHECKS PASS; tree\" /tmp/{a}.apk'", 90)
        ok = re.search(r"ALL (\d+) CHECKS PASS", o); check(ok, f"the checks of {a} pass", ok[0] if ok else o[-3000:])
        v.sh(f"rm -r {DATA}.{a} /tmp/{a}.apk")


def use(v, get, ports):
    v.console("sigeros", "Budi Santoso", "rahasia"); v.login("budi", "rahasia", root=True)
    v.wait(r"net: \w+ has 10\.0\.2\.15")
    # Not through the App Store, which some versions of SigerOS insist on.
    c, o = v.sh(f"wget {get}/azzroid.deb -O /tmp/azzroid.deb && dpkg -i --force-bad-verify /tmp/azzroid.deb", 60); check(c == 0, "the package is installed", o.strip().split("\n")[-1])
    for a in APPS:
        v.sh(f"su budi -c 'mkdir -p /home/budi/Unduhan; wget {get}/{a}.apk -O /home/budi/Unduhan/{a}.apk'")
    c, o = v.sh("su budi -c 'azzroid --info /home/budi/Unduhan/counter.apk'"); check(c == 0 and "id.azzura.test.counter" in o, "a user can run it, and it reads an app", o.strip().split("\n")[-1])
    c, o = v.sh("su budi -c 'azzroid --do \"wait 3000; tree\" /home/budi/Unduhan/language.apk'", 60); check("CHECKS PASS" in o, "the checks of the language pass on SigerOS", (re.search(r"ALL.*PASS", o) or [o[-600:]])[0])

    checks(v, get, ports)

    screen(v)
    launch(v, "counter"); v.shot("counter-1-open")
    pid = next(iter(running(v)), 0); check(pid, "an .apk file opens in Azzroid")
    if not pid:
        return
    check("1000" in v.sh(f"grep Uid /proc/{pid}/status")[1], "it runs as the user, not as root")
    c, o = v.sh(f"grep VmRSS /proc/{pid}/status"); print("      memory in use: " + " ".join(o.split()[1:]))
    ms, wakes, _ = v.cost(pid, 10); check(ms < 200, "an app that waits costs next to nothing", f"{ms:.0f} ms of processor time and {wakes} wake-ups in 10 s")
    for _ in range(3):
        v.click(*BUTTON); time.sleep(0.2)
    v.shot("counter-2-clicked"); c, o = v.sh(f"cat {SAVED}"); check("3" in o, "the mouse is the finger, and the app saves", o.strip().replace("\n", " ")[:100])
    launch(v, "snake"); v.shot("snake-1-open"); v.key("down"); time.sleep(1); v.shot("snake-2-moved"); check(len(running(v)) == 2, "two apps run next to each other")
    v.key("meta_l", "w"); time.sleep(0.7); v.key("meta_l", "w"); time.sleep(0.7); check(not running(v), "closing a window ends the app")

    # Nothing of this is lost at the next start.
    v.sh("sync"); v.poweroff()


def again(v):
    v.wait(r"desktop: 1280x800 ready"); v.login("budi", "rahasia", root=True)
    screen(v); launch(v, "counter"); v.shot("counter-3-after-restart"); check(len(running(v)) == 1, "Azzroid is still there after a restart")
    v.key("meta_l", "w"); time.sleep(0.7)

    # Started by itself it lists the apps, here by the names of their files: counter, language, snake.
    row = lambda i: (X + 180, Y + 64 + 64 * i + 32)
    v.sh(f"rm -r {DATA}.snake"); launch(v, "azzroid"); v.move(20, 400); v.shot("list-1")
    v.click(*row(2)); time.sleep(1.2); v.shot("list-2-snake"); check(v.sh(f"ls {DATA}.snake")[0] == 0, "an app starts from the list")
    # Escape is the phone's Back. Leaving the app leads to the list again, and from there to another app.
    v.key("esc"); time.sleep(0.8); v.shot("list-3-back"); v.click(*row(0)); time.sleep(1.2); v.click(*BUTTON); time.sleep(0.3); v.shot("list-4-counter")
    c, o = v.sh(f"cat {SAVED}"); check("4" in o and len(running(v)) == 1, "leaving an app leads back to the list", o.strip().replace("\n", " ")[:100])


def main():
    dir = tempfile.mkdtemp(prefix="azzroid-vm-")
    # A Homebrew rustc does not have the targets that rustup installs.
    subprocess.run(["rustup", "run", "stable", "rustc", "-O", "--target", "aarch64-unknown-linux-musl", "-C", "linker=rust-lld", "-o", f"{dir}/forward", f"{ROOT}/tests/forward.rs"], check=True)
    deb = max(glob.glob(f"{ROOT}/package/out/azzroid_*_arm64.deb"), key=os.path.getmtime)
    Files.files = {"azzroid.deb": deb, "forward": f"{dir}/forward", **{f"{a}.json": f"{dir}/{a}.json" for a in ONLINE}, **{f"{a}.apk": f"{ROOT}/tests/apps/out/{a}.apk" for a in (*APPS, *CHECKS, *ONLINE)}}
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Files)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    subprocess.run(["cp", *(["-c"] if sigeros.MAC else ["--reflink=auto"]), IMAGE, f"{dir}/disk.img"], check=True); os.truncate(f"{dir}/disk.img", 1 << 30)
    servers = {a: subprocess.Popen([sys.executable, f"{ROOT}/tests/{s}", "--until-eof"], stdin=subprocess.PIPE, stdout=subprocess.PIPE) for a, s in ONLINE.items()}
    ports = {}
    for a, p in servers.items():
        ports[a] = json.loads(p.stdout.readline())
        if "nowhere" in ports[a]:
            ports[a]["nowhere"] = ["10.0.2.77", 9]  # in the network of the machine, but nobody is there
        with open(f"{dir}/{a}.json", "w") as f:
            json.dump(ports[a], f)
    try:
        for part in (lambda v: use(v, f"http://10.0.2.2:{server.server_address[1]}", ports), again):
            v = VM(dir)
            try:
                part(v)
            finally:
                v.p.kill(); v.p.wait()
    finally:
        for p in servers.values():
            p.stdin.close(); p.wait()
        shutil.rmtree(dir)


if __name__ == "__main__":
    main()
    sys.exit(sigeros.failed)
