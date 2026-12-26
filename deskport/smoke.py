"""Exercise real Deskport setup on an empty CI Android emulator, without Discord sign-in."""
import re
import subprocess as sp
import time
from xml.etree import ElementTree

def adb(*args):
    return sp.check_output(["adb",*args],timeout=100).decode().strip()

def wait_for(label,tap=True,limit=120):
    previous={"Create desktop":"Prepare runtime","Start desktop":"Create desktop","Run DiscordSetup.exe":"Download Discord for Windows","Run":"Run DiscordSetup.exe","OK":"My files (D:)","Cancel":"Install / repair .NET (Wine Mono)"}
    last=time.monotonic()
    stop=time.monotonic()+limit
    seen=[]
    while time.monotonic()<stop:
        time.sleep(1)
        try:
            adb("shell","uiautomator","dump","/data/local/tmp/deskport-ui.xml")
            root=ElementTree.fromstring(adb("shell","cat","/data/local/tmp/deskport-ui.xml"))
        except (ElementTree.ParseError,sp.CalledProcessError):
            continue
        seen=[item.get("text","") for item in root.iter("node") if item.get("text")]
        retry=previous.get(label,"-")
        if time.monotonic()-last>7 and retry in seen and label not in seen:
            for element in root.iter("node"):
                if element.get("text")==retry:
                    x,y,r,b=map(int,re.findall(r"\d+",element.get("bounds")))
                    print("Retrying",retry,flush=True)
                    adb("shell","input","tap",str((x+r)//2),str((y+b)//2))
                    last=time.monotonic()
                    break
            continue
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
time.sleep(6)
adb("shell","wm","dismiss-keyguard")
print(adb("install","-t","Deskport-arm64.apk"))
try:
    print(adb("shell","am","start","-W","-n","com.deskport/com.winlator.MainActivity"))
    time.sleep(3)
    wait_for("Prepare runtime")
    wait_for("Create desktop")
    wait_for("Start desktop",False)
    wait_for("Browse the web",False)
    wait_for("Import file to D:",False)
    wait_for("My files (D:)")
    wait_for("OK")
    wait_for("Install / repair .NET (Wine Mono)")
    wait_for("Cancel")
    wait_for("Download Discord for Windows")
    wait_for("Run DiscordSetup.exe",limit=100)
    wait_for("Run")
    # A translated ARM64 runtime may not work on the hosted x86_64 AVD.
    for attempt in range(15):
        time.sleep(4)
        print(adb("shell","dumpsys","activity","activities").split("mResumedActivity:")[-1][:125],flush=True)
        matches=adb("shell","run-as com.deskport find files/rootfs/home -iname Discord.exe 2>/dev/null || true")
        if matches:
            print("Installed file detected",matches[:200])
            break
    else:
        print("::warning::Windows installation was not confirmed on the hosted emulator.")
finally:
    print(adb("logcat","-d","-b","crash")[-2200:])
