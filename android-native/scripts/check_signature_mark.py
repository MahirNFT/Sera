#!/usr/bin/env python3
"""Keep the supplied Sera Signature ribbons and accent consistent across Android assets."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
ROOT = Path(__file__).resolve().parents[1]
source = (ROOT / "app/src/main/java/et/sera/nativeapp/SeraSignatureIntro.kt").read_text()
ribbons = re.search(r'private const val SIGNATURE_S = "([^"]+)"', source).group(1).split("Z ")
expected = [ribbons[0]+"Z", ribbons[1], re.search(r'private const val SIGNATURE_ACCENT = "([^"]+)"', source).group(1)]
ns = "{http://schemas.android.com/apk/res/android}"
for name in ("sera_signature_mark", "sera_signature_system"):
    paths = list(ET.parse(ROOT / f"app/src/main/res/drawable/{name}.xml").getroot().iter("path"))
    assert [p.get(ns+"pathData") for p in paths] == expected, name
    assert [p.get(ns+"fillColor") for p in paths] == ["#FFFFFF", "#FFFFFF", "#C4B5FD"], name
launcher = ET.parse(ROOT / "app/src/main/res/drawable/sera_launcher_foreground.xml").getroot()
group = launcher.find("group")
assert group is not None
assert [group.get(ns + key) for key in ("translateX", "translateY", "scaleX", "scaleY")] == ["26", "22", "0.30", "0.30"], "Launcher must retain the supplied adaptive-icon safe-zone transform"
paths = list(group.iter("path"))
assert [p.get(ns+"pathData") for p in paths] == ["M125 10C91 14 47 29 20 49C-4 67 2 88 29 99C43 105 60 108 78 111C89 103 94 94 86 85C81 79 70 74 56 69C70 60 89 55 106 48C124 40 134 24 136 12C136 9 131 9 125 10Z", "M79 77C107 81 135 95 143 113C153 137 127 158 91 175C68 186 38 193 11 198C6 199 5 195 8 187C16 163 34 147 57 136C79 126 101 116 102 103C104 94 96 85 79 77Z", "M148 10H172V34H148Z"]
assert [p.get(ns+"fillColor") for p in paths] == ["#FFFFFF", "#FFFFFF", "#C4B5FD"]
print("Sera Signature artwork consistent across splash and launcher; supplied safe-zone preserved.")
