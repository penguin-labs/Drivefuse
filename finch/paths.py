"""Report fixed Android installation paths in the pinned runtime before packaging."""
import tarfile,subprocess,pathlib,re
for archive in [pathlib.Path('rootfs.tzst'), *pathlib.Path('box64').glob('*.tzst')]:
    proc=subprocess.Popen(['zstd','-dc',archive],stdout=subprocess.PIPE)
    with tarfile.open(fileobj=proc.stdout,mode='r|') as tf:
        for ent in tf:
            if not ent.isfile():continue
            data=tf.extractfile(ent).read()
            literals=set(re.findall(rb'/data/data/com\.winlator[/a-zA-Z0-9._-]*',data))
            if literals:
                print(archive,ent.name,sorted(literals)[:3])
    proc.stdout.read()
    if proc.wait():raise RuntimeError(archive)
