# Everyday Mandarin font provenance

`mandarin.ttf` is a static weight-500 subset of Noto Sans SC version 2.004-H2.
The input is [`NotoSansSC[wght].ttf`](https://github.com/google/fonts/blob/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/notosanssc/NotoSansSC%5Bwght%5D.ttf) at `google/fonts` revision `ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9`.
The input TTF SHA-256 is `a3041811a78c361b1de50f953c805e0244951c21c5bd412f7232ef0d899af0da`.
The output TTF SHA-256 is `af9a96801adf3d8bf3dab7912d5fabb989071eb9074e37ece5c331618ce921f2`.
The modified family is **Everyday Mandarin**. The font retains the upstream copyright and license metadata. `OFL.txt` is a byte-for-byte copy of the upstream license.

## Rebuild the font

Run these PowerShell commands in a scratch directory with Python 3.12.

```powershell
$upstream = 'https://raw.githubusercontent.com/google/fonts/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/notosanssc'
curl.exe --fail --location "$upstream/NotoSansSC%5Bwght%5D.ttf" --output 'NotoSansSC[wght].ttf'
curl.exe --fail --location "$upstream/OFL.txt" --output 'OFL.txt'
python -m pip install --target deps fonttools==4.61.1
$env:PYTHONPATH = (Resolve-Path 'deps').Path
python -m fontTools.varLib.instancer 'NotoSansSC[wght].ttf' wght=500 --static --update-name-table --no-recalc-timestamp -o instance-500.ttf
```

Save the following as `subset-font.py`. The ranges cover CJK ideographs, CJK
punctuation, and fullwidth forms. The exclusions remove fullwidth Latin letters,
math symbols, and pictographic marks inside those ranges.
The subset drops hinting and layout tables. For Minecraft, the weight-500 font
sets left side bearings to zero and preserves the glyph outlines and advances.
FontTools recalculates the horizontal header metric bounds when it saves the font.

```python
import sys
from fontTools import subset
from fontTools.ttLib import TTFont

weight, output = sys.argv[1:]
font = TTFont(f'instance-{weight}.ttf', recalcTimestamp=False)
ranges = ((0x3400, 0x4DBF), (0x4E00, 0x9FFF), (0xF900, 0xFAFF),
          (0x3000, 0x303F), (0xFF01, 0xFF60), (0xFFE0, 0xFFE6))
excluded = {0x3004, 0x3012, 0x3020, 0x3036, 0xFF0B, 0xFF1C, 0xFF1D,
            0xFF1E, 0xFF5C, 0xFF5E, 0xFFE2}
excluded.update(range(0xFF21, 0xFF3B))
excluded.update(range(0xFF41, 0xFF5B))
codepoints = {cp for first, last in ranges for cp in range(first, last + 1)}
options = subset.Options(hinting=False, name_IDs=list(range(25)), layout_features=[])
options.drop_tables += ['BASE', 'GDEF', 'GPOS', 'GSUB', 'STAT', 'gasp', 'vhea', 'vmtx']
subsetter = subset.Subsetter(options=options)
subsetter.populate(unicodes=codepoints - excluded)
subsetter.subset(font)
for record in font['name'].names:
    value = record.toUnicode().replace('Noto Sans SC', 'Everyday Mandarin')
    value = value.replace('NotoSansSC', 'EverydayMandarin')
    record.string = value.encode(record.getEncoding())
if weight == '500':
    font['hmtx'].metrics = {glyph: (advance, 0) for glyph, (advance, _) in font['hmtx'].metrics.items()}
    font['head'].flags &= ~(1 << 1)
font.save(output)
```

```powershell
python subset-font.py 500 mandarin.ttf
Get-FileHash -LiteralPath 'mandarin.ttf' -Algorithm SHA256
```
