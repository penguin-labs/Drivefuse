"""Relocate bundled Winlator assets to Deskport's own private Android directory.
Paths must be the same size (including in ELF program interpreter fields).
Rebuild tar metadata for symbolic links. Never modify the downloaded installer.
"""
import io, subprocess, tarfile
from pathlib import Path
from tempfile import TemporaryDirectory

OLD=b"/data/data/com.winlator"
NEW=b"/data/data/com.deskport"
assert len(OLD)==len(NEW)

def relocate(archive, workspace):
    source=workspace/'in.tar'
    dest=workspace/'out.tar'
    subprocess.run(['zstd','-q','-f','-d',archive,'-o',source],check=True)
    if OLD not in source.read_bytes(): return
    count=0
    with tarfile.open(source,'r:') as r, tarfile.open(dest,'w',format=tarfile.GNU_FORMAT) as w:
        for ent in r:
            ent.linkname=ent.linkname.replace(OLD.decode(),NEW.decode())
            if ent.isfile():
                data=r.extractfile(ent).read()
                count+=data.count(OLD)
                w.addfile(ent,io.BytesIO(data.replace(OLD,NEW)))
            else:
                w.addfile(ent)
    if OLD in dest.read_bytes():
        raise RuntimeError(f"Unrelocated paths in {archive}")
    subprocess.run(['zstd','-q','-f','-T2','-9',dest,'-o',archive],check=True)
    print(archive, count, "runtime references relocated")

with TemporaryDirectory() as temp:
    root=Path("runtime/app/src/main")
    for path in sorted((root/"assets").rglob("*.tzst")):
        relocate(path,Path(temp))
    for directory in ("assets","cpp","jniLibs"):
        for p in (root/directory).rglob("*"):
            if p.is_file() and p.suffix!=".tzst":
                data=p.read_bytes()
                if OLD in data:
                    print(p, "relocated")
                    p.write_bytes(data.replace(OLD,NEW))
