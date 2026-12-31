"""Shows what the installed debug build has stored: every table of diary.db, and the settings files.

    tools/emulator.sh run python3 tools/dump_diary.py
    from dump_diary import dump; text = dump()          in a script of your own, with tools on sys.path

Take it before and after an update and compare. Works with debug builds only, and needs ANDROID_SERIAL.
"""
import os
import re
import sqlite3
import subprocess
import sys
import tempfile

APP = "com.kalorisparare.app"


def _pull(path):
    return subprocess.run(["adb", "exec-out", "run-as", APP, "cat", path], capture_output=True).stdout


def _listing(folder):
    out = subprocess.run(["adb", "shell", "run-as", APP, "ls", "-1", folder], capture_output=True, text=True).stdout
    return [line.strip() for line in out.splitlines() if line.strip() and "No such file" not in line]


def dump():
    if not os.environ.get("ANDROID_SERIAL"):
        sys.exit("dump_diary.py: ANDROID_SERIAL is not set. Run it through tools/emulator.sh run.")
    lines = []
    with tempfile.TemporaryDirectory() as folder:
        names = [n for n in _listing("databases") if n.startswith("diary.db")]
        lines.append("database files: " + (", ".join(names) or "none")
                     + ("   <- a -wal file means the unsafe write-ahead mode is on" if "diary.db-wal" in names else ""))
        for name in names:
            with open(os.path.join(folder, name), "wb") as f:
                f.write(_pull("databases/" + name))
        if "diary.db" in names:
            db = sqlite3.connect(os.path.join(folder, "diary.db"))
            lines.append(f"schema version: {db.execute('pragma user_version').fetchone()[0]}")
            for (table,) in db.execute("select name from sqlite_master where type='table' order by name").fetchall():
                if table in ("android_metadata", "room_master_table", "sqlite_sequence"):
                    continue
                columns = [c[1] for c in db.execute(f'pragma table_info("{table}")')]
                lines.append(f"\n{table} ({', '.join(columns)})")
                lines += [f"   {row}" for row in db.execute(f'select * from "{table}" order by 1')]
            db.close()
    for name in _listing("files/datastore"):
        data = _pull("files/datastore/" + name)
        readable = [s.decode() for s in re.findall(rb"[\x20-\x7e]{3,}", data)]
        lines.append(f"\nsettings file {name}: {len(data)} bytes; readable parts: {readable}")
    return "\n".join(lines)


if __name__ == "__main__":
    print(dump())
