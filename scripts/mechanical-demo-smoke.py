"""Launch the actual v160.8 game in isolated temporary data directories."""
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import time

mode, game, mod = sys.argv[1:]
game = str(pathlib.Path(game).resolve())
mod = pathlib.Path(mod).resolve()
with tempfile.TemporaryDirectory(prefix="yugen-smoke-") as temp:
    root = pathlib.Path(temp)
    data = root / "config" if mode == "server" else root / "client-data"
    (data / "mods").mkdir(parents=True)
    shutil.copy2(mod, data / "mods" / "yugen.jar")
    command = ["java", "-jar", game] if mode == "server" else [
        "xvfb-run", "-a", "java", "-Dmindustry.data.dir=" + str(data), "-jar", game
    ]
    log = root / "startup.log"
    with log.open("wb") as output:
        proc = subprocess.Popen(command, cwd=root, stdin=subprocess.PIPE, stdout=output,
                                stderr=subprocess.STDOUT, start_new_session=True)
        marker = "Server loaded." if mode == "server" else "Total time to load:"
        try:
            deadline = time.monotonic() + 100
            while time.monotonic() < deadline:
                content = log.read_text(errors="replace")
                if marker in content and "ESCHATON MECHANICAL DEMO CONTENT PASSED" in content and (mode == "server" or "ESCHATON MECHANICAL DEMO ATLAS PASSED" in content):
                    if "Error occurred loading mod content" in content or "Exception in thread" in content:
                        raise RuntimeError("mod load error")
                    print(content)
                    print(f"YUGEN {mode} STARTUP PASSED")
                    break
                if proc.poll() is not None:
                    raise RuntimeError(f"game exited {proc.returncode}")
                time.sleep(1)
            else:
                raise RuntimeError("startup marker not reached")
        except Exception:
            print(log.read_text(errors="replace"))
            raise
        finally:
            try:
                os.killpg(proc.pid, 15)
            except ProcessLookupError:
                pass
            try:
                proc.wait(timeout=10)
            except subprocess.TimeoutExpired:
                os.killpg(proc.pid, 9)
                proc.wait()
