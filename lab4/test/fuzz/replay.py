"""Build the interval example with GCC, then check the seed and saved cases."""

from hashlib import sha256
from pathlib import Path
import resource
import signal
import subprocess
from tempfile import TemporaryDirectory


def replay(binary, path, expected_signal):
    data = path.read_bytes()
    run = subprocess.run([binary], input=data, capture_output=True)
    print(f"{path}: {len(data)} bytes, sha256={sha256(data).hexdigest()}")
    print(run.stdout.decode().rstrip())
    if run.stderr:
        print(run.stderr.decode().rstrip())
    print(f"returncode={run.returncode}")
    if run.returncode != -expected_signal:
        raise SystemExit(f"Unexpected result for {path}")
    if expected_signal and b"length >= 0" not in run.stderr:
        raise SystemExit(f"Missing interval assertion in {path}")


def main():
    resource.setrlimit(resource.RLIMIT_CORE, (0, 0))
    version = subprocess.check_output(["gcc", "--version"], text=True)
    print(version.splitlines()[0])
    with TemporaryDirectory(prefix="lab4-overlap-gcc-") as work:
        binary = Path(work) / "overlap-gcc"
        subprocess.run(["gcc", "-std=c11", "-Wall", "-Wextra", "-O0", "-g",
                        "overlap.c", "-o", binary], check=True)
        replay(binary, Path("seeds/partial.txt"), 0)
        for path in (Path("crashes/id-000000.txt"), Path("crashes/id-000001.txt")):
            replay(binary, path, signal.SIGABRT)


if __name__ == "__main__":
    main()
