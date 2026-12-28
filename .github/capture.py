import pathlib, subprocess, time, xml.etree.ElementTree as ET, re
p=pathlib.Path("screenshots");p.mkdir(exist_ok=True)
def adb(*args):
    return subprocess.check_output(["adb",*args])
def shot(name):
    time.sleep(.7)
    (p/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
def tap(label):
    time.sleep(.35)
    adb("shell","uiautomator","dump","/sdcard/calcora-ui.xml")
    root=ET.fromstring(adb("exec-out","cat","/sdcard/calcora-ui.xml"))
    matches=[n for n in root.iter("node") if n.get("text")==label or n.get("content-desc")==label]
    if not matches:
        print("Not found:",label,[n.get("text") for n in root.iter("node") if n.get("text")]);return
    bounds=list(map(int,re.findall(r"\d+",matches[-1].get("bounds"))))
    adb("shell","input","tap",str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))
time.sleep(3)
shot("calculator-empty")
for label in ["7","+","8","="]:tap(label)
shot("calculator")
tap("Graph")
shot("graph")
tap("3D")
shot("surface")
tap("Tools")
shot("tools")
