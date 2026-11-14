#!/usr/bin/env python3
"""Require complete, valid English, Amharic and Afaan Oromoo Android string resources."""
from pathlib import Path
from xml.etree import ElementTree as ET
import re
import sys

root = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res"
languages = ("am", "om")
errors = []
format_pattern = re.compile(r"%(?:\d+\$)?[sd]")

def strings(directory):
    result = {}
    folder = root / directory
    if not folder.is_dir():
        errors.append(f"Missing {folder}")
        return result
    for path in sorted(folder.glob("*.xml")):
        try:
            parsed = ET.parse(path)
        except ET.ParseError as exc:
            errors.append(f"Invalid XML in {path}: {exc}")
            continue
        for element in parsed.getroot():
            if element.tag not in ("string", "plurals"):
                continue
            key = element.attrib.get("name")
            if not key or key in result:
                errors.append(f"Duplicate or missing resource key in {path}: {key}")
                continue
            if element.attrib.get("translatable") == "false":
                continue
            value = "".join(element.itertext()).strip()
            if not value:
                errors.append(f"Empty string in {path}: {key}")
            result[key] = (element.tag, sorted(format_pattern.findall(value)))
    return result

base = strings("values")
for language in languages:
    localized = strings(f"values-{language}")
    for label, keys in (("missing", set(base) - set(localized)), ("unknown", set(localized) - set(base))):
        if keys:
            errors.append(f"{language}: {label} resource keys {sorted(keys)}")
    for key in base.keys() & localized.keys():
        if localized[key] != base[key]:
            errors.append(f"{language}: format or type mismatch in {key}")
    print(f"{language}: {len(set(localized) & set(base))}/{len(base)} translated Android resource entries")

try:
    locale_root = ET.parse(root / "xml" / "locales_config.xml").getroot()
    declared = {node.attrib.get("{http://schemas.android.com/apk/res/android}name") for node in locale_root}
    expected = set(languages) | {"en"}
    if declared != expected:
        errors.append(f"Expected exactly {sorted(expected)}, found {sorted(declared)}")
except (ET.ParseError, FileNotFoundError) as exc:
    errors.append(f"Invalid locale config: {exc}")

for error in errors:
    print(f"ERROR: {error}", file=sys.stderr)
sys.exit(1 if errors else 0)
