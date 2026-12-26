"""Exercise real Finch setup on an empty CI Android emulator, without Discord sign-in."""
import re
import subprocess as sp
import time
from xml.etree import ElementTree

def adb(*args):
    return sp.check_output(["adb",*args],timeout=100).decode().strip()

def wait_for(label,tap=True,limit=110):
    retry={"Create desktop":"Prepare runtime","Download from Discord":"Create desktop","Direct install":"Download from Discord","Launch Discord Canary":"Direct install"}.get(label)
    last=time.monotonic()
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
        if retry in seen and label not in seen and time.monotonic()-last>8:
            for x in root.iter("node"):
                if x.get("text")==retry:
                    l,t,r,b=map(int,re.findall(r"\d+",x.get("bounds")))
                    adb("shell","input","tap",str((l+r)//2),str((t+b)//2))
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
print(adb("install","-t","Finch-arm64.apk"))
try:
    print(adb("shell","am","start","-W","-n","com.finchbox/com.winlator.MainActivity"))
    time.sleep(4)
    wait_for("Prepare runtime")
    wait_for("Create desktop")
    wait_for("Download from Discord",False)
    wait_for("Use saved installer",False)
    wait_for("Download from Discord")
    wait_for("Direct install",limit=120)
    wait_for("Launch Discord Canary",False,limit=100)
    adb("shell","am","force-stop","com.finchbox")
    adb("shell","am","start","-W","-n","com.finchbox/com.winlator.MainActivity")
    wait_for("Launch Discord Canary",False,limit=30)
finally:
    print(adb("logcat","-d","-b","crash")[-1500:])
