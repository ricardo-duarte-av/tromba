#!/usr/bin/env python3
"""Gathers the English text of all modules into one strings.xml, for translation tools that ask for a file.

Usage: scripts/play-strings.py > docs/play/strings.xml
"""
import pathlib
import re
import sys

root = pathlib.Path(__file__).resolve().parent.parent
names = set()
print('<?xml version="1.0" encoding="utf-8"?>\n<resources>')
for path in sorted(root.glob("**/src/main/res/values/strings.xml")):
    if ".claude" in path.parts:
        continue
    text = path.read_text(encoding="utf-8")
    for name in re.findall(r'<(?:string|plurals) name="(\w+)"', text):
        # The app would show the text of one module in the other too.
        if name in names:
            sys.exit(f"{name} is in more than one module")
        names.add(name)
    body = re.search(r"<resources[^>]*>\n(.*)</resources>", text, re.S).group(1)
    print(f"    <!-- {path.relative_to(root).as_posix().split('/src/')[0]} -->\n{body.rstrip()}")
print("</resources>")
