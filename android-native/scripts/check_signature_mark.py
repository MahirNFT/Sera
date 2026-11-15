#!/usr/bin/env python3
"""Enforce the official three-part artwork across native brand assets."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
source=(ROOT/"app/src/main/java/et/sera/nativeapp/SeraSignatureIntro.kt").read_text()
expected=[re.search(r'const val SERA_LOGO_'+k+r' = "([^"]+)"',source).group(1) for k in ("UPPER","LOWER","ACCENT")]
ns="{http://schemas.android.com/apk/res/android}"
for name in ("sera_signature_mark","sera_signature_system","sera_launcher_foreground","ic_sera_notification"):
    root=ET.parse(ROOT/f"app/src/main/res/drawable/{name}.xml").getroot()
    paths=list(root.iter("path"))
    assert [p.get(ns+"pathData") for p in paths]==expected,name
    colors=["#FFFFFF"]*3 if name=="ic_sera_notification" else ["#0D7C86","#7C3AED","#7C3AED"]
    assert [p.get(ns+"fillColor") for p in paths]==colors,name
    if name=="sera_launcher_foreground":
        group=root.find("group")
        assert [group.get(ns+k) for k in ("translateX","translateY","scaleX","scaleY")]==["26","22","0.30","0.30"]
print("Official Sera geometry and colors verified; notification mask and adaptive safe-zone preserved.")
