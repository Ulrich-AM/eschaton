"""Run the actual initial mechanical build locally and in a loopback client/server session."""
import os, pathlib, shutil, subprocess, sys, tempfile, time
mode, game, mod, capture = sys.argv[1:5]
game, mod, capture = map(lambda x: str(pathlib.Path(x).resolve()), (game, mod, capture))
with tempfile.TemporaryDirectory(prefix="eschaton-direct-") as tmp:
    root = pathlib.Path(tmp)
    procs = []
    logs = []
    def launch(command, cwd, data, name):
        cwd.mkdir(parents=True, exist_ok=True)
        (data / "mods").mkdir(parents=True)
        shutil.copy2(mod, data / "mods" / "yugen.jar")
        log = root / (name + ".log")
        with log.open("wb") as out:
            proc = subprocess.Popen(command, cwd=cwd, stdin=subprocess.PIPE, stdout=out, stderr=subprocess.STDOUT, start_new_session=True)
        procs.append(proc)
        logs.append(log)
        return proc, log
    def wait(proc, log, marker, seconds=120):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            text = log.read_text(errors="replace")
            if marker in text:
                return
            if proc.poll() is not None:
                raise RuntimeError(f"{log.name} exited {proc.returncode}")
            time.sleep(.5)
        raise RuntimeError(f"{marker} not reached")
    try:
        if mode == "client":
            server = str(pathlib.Path(sys.argv[5]).resolve())
            sp, sl = launch(["java", "-Deschaton.initial.smoke=server", "-jar", server], root / "server", root / "server" / "config", "server")
            wait(sp, sl, "ESCHATON DIRECT HOST READY")
            time.sleep(3)
        cp, cl = launch(["xvfb-run","-a","java","-Dmindustry.data.dir="+str(root/"client-data"),"-Deschaton.initial.smoke="+mode,"-Deschaton.initial.capture="+capture,"-jar",game], root/"client", root/"client-data", "client")
        wait(cp, cl, "ESCHATON DIRECT MULTIPLAYER PASSED" if mode=="client" else "ESCHATON DIRECT GRAPHICAL PASSED")
        if mode=="client": wait(sp,sl,"ESCHATON DIRECT SERVER CONFIG PASSED",15)
        assert pathlib.Path(capture).is_file()
    finally:
        for log in logs:
            print(log.read_text(errors="replace"))
        for proc in procs:
            try: os.killpg(proc.pid,15)
            except ProcessLookupError: pass
        for proc in procs:
            try: proc.wait(timeout=8)
            except subprocess.TimeoutExpired: os.killpg(proc.pid,9);proc.wait()
