#!/usr/bin/env python3
"""Static Manrope weights for the native interface.

Writes android/app/src/main/assets-android/fonts/manrope/Manrope-<weight>.ttf (200 to 800) from the variable
Google Fonts file next to it, and prints the SHA-256 lines for scripts/check-public.py. Needs fontTools
(pip install fonttools). Compose draws Manrope from these files instead of setting the variable font's wght axis.
"""
import hashlib
import sys
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parent.parent
FONTS = ROOT / 'android/app/src/main/assets-android/fonts'

for weight in range(200, 900, 100):
    source = TTFont(FONTS / 'Manrope.ttf', recalcTimestamp=False)
    stamp = source['head'].modified
    font = instantiateVariableFont(source, {'wght': weight}, static=True, updateFontNames=True)
    font.recalcTimestamp = False
    font['head'].modified = stamp  # reproducible files, so the hashes in check-public.py stay valid
    out = FONTS / 'manrope' / f'Manrope-{weight}.ttf'
    out.parent.mkdir(exist_ok=True)
    font.save(out)
    print(f"'{out.relative_to(ROOT)}': '{hashlib.sha256(out.read_bytes()).hexdigest()}',", file=sys.stdout)
