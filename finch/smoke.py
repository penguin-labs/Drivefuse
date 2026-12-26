"""Exercise real Finch setup on an empty CI Android emulator, without Discord sign-in."""
import re
import subprocess as sp
import time
from xml.etree import ElementTree

def adb(*args):
    return sp.check_output(["adb",*args],timeout=100).decode().strip()

def wait_for(label,tap=True,limit=110):
    stop=time.monotonic()+limit
    seen=[]
    while time.monotonic()<stop:
        time.sleep(1)
        try:
            adb("shell","uiautomator","dump","/data/local/tmp/finch-ui.xml")
            root=ElementTree.fromstring(adb("shell","cat","/data/local/tmp/finch-ui.xml"))
        except (ElementTree.ParseError,sp.CalledProcessError):
            continue
        seen=[item.get("text","") for item in root.iter("node") if item.get("text")]
        for item in root.iter("node"):
            if item.get("text","").casefold()!=label.casefold():continue
            print("Observed",label,flush=True)
            if tap:
                left,top,right,bottom=map(int,re.findall(r"\d+",item.get("bounds")))
                adb("shell","input","tap",str((left+right)//2),str((top+bottom)//2))
            return
    print("Visible labels:",seen[:16])
    raise RuntimeError("Did not find "+label)

print(adb("shell","getprop","ro.product.cpu.abilist"))
adb("shell","wm","density","320")
print(adb("install","-t","Finch-arm64.apk"))
try:
    print(adb("shell","am","start","-W","-n","com.finchbox/com.winlator.MainActivity"))
    wait_for("Prepare runtime")
    wait_for("Create desktop")
    wait_for("Download from Discord",False)
    wait_for("Use saved installer",False)
    wait_for("Install / repair .NET (Wine Mono)")
    wait_for("Cancel")
    wait_for("Runtime tools")
    wait_for("Performance")
    wait_for("Close")
    wait_for("Open Wine desktop",False)
    # Verify retrieval when Discord's CDN is reachable. Never run the installer on CI.
    wait_for("Download from Discord")
    try:
        wait_for("Run DiscordCanarySetup.exe",False,limit=75)
        wait_for("Save installer to Downloads",False)
    except RuntimeError:
        if not adb("shell","pidof","com.finchbox"):
            raise
        print("::warning::Installer retrieval was not confirmed on the emulator.")
finally:
    print(adb("logcat","-d","-b","crash")[-3000:])
