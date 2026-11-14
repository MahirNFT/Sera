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
for name in ("sera_signature_mark", "sera_signature_system", "sera_launcher_foreground"):
    paths = list(ET.parse(ROOT / f"app/src/main/res/drawable/{name}.xml").getroot().iter("path"))
    assert [p.get(ns+"pathData") for p in paths] == expected, name
    assert [p.get(ns+"fillColor") for p in paths] == ["#FFFFFF", "#FFFFFF", "#C4B5FD"], name
print("Sera Signature artwork consistent across splash and launcher.")
