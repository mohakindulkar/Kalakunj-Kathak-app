import subprocess,sys
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from fontTools import subset
R=sys.argv[1]
# text font
f=TTFont("AnekDevanagari%5Bwdth%2Cwght%5D.ttf"); print([(a.axisTag,a.minValue,a.defaultValue,a.maxValue) for a in f["fvar"].axes])
print(sorted({r.FeatureTag for r in f["GSUB"].table.FeatureList.FeatureRecord}))
o=subset.Options(); o.layout_features=['abvs','akhn','blwf','blws','ccmp','cjct','half','liga','locl','nukt','pres','psts','rkrf','rphf','rvrn','tnum','vatu','case','kern','mark','mkmk','abvm','blwm','dist']; o.name_IDs=["*"]; o.notdef_outline=True; o.hinting=False
s=subset.Subsetter(o); s.populate(unicodes=[*range(0x20,0x17F),*range(0x900,0x980),*range(0x2010,0x2028),0x2030,0x2039,0x203A,0x20B9,0x200C,0x200D,0x2122,0x2190,0x2191,0x2192,0x2193,0x2212,0x25CC,0x2713,0x00D7]); s.subset(f)
# One file per width, each varying only in weight: Android 8 spaces letters wrongly when both vary.
import io
buf=io.BytesIO(); f.save(buf)
for name,width in (("anek",100),("anek_wide",120)):
    g=instancer.instantiateVariableFont(TTFont(io.BytesIO(buf.getvalue())),{"wdth":width,"wght":(400,800)})
    h,o2=g["hhea"],g["OS/2"]; total=h.ascent-h.descent; asc=round((total+o2.sCapHeight)/2)  # centre capitals in the line
    h.ascent=o2.sTypoAscender=asc; h.descent=o2.sTypoDescender=asc-total; o2.usWinAscent=max(asc,g["head"].yMax); o2.usWinDescent=total-asc
    g.save(R+f"/res/font/{name}.ttf"); print(name,asc,asc-total,g["head"].yMax,g["head"].yMin)
if "text" in sys.argv: sys.exit()
# icons
names="""home groups payments campaign school settings person qr_code_2 qr_code_scanner check close add edit call chat notifications notifications_active calendar_month schedule location_on share download receipt_long arrow_back chevron_right chevron_left keyboard_arrow_down more_vert delete play_circle image description menu_book assignment link folder lock dark_mode light_mode translate system_update feedback info credit_card account_balance account_balance_wallet currency_rupee content_copy send event_busy celebration priority_high search upload_file logout backup restore videocam today event how_to_reg person_add person_off swap_horiz flash_on palette touch_app hourglass_top task_alt error photo_library push_pin mail bolt open_in_new check_circle cancel contrast remove visibility headphones groups_2 trophy keyboard_arrow_up touch_long history work brightness_auto cloud_off verified pause_circle map quiz refresh music_note fingerprint backspace trending_up""".split()
g=TTFont("node_modules/material-symbols/material-symbols-rounded.woff2")
print([(a.axisTag,a.minValue,a.defaultValue,a.maxValue) for a in g["fvar"].axes])
rev={}
for cp,n in g.getBestCmap().items(): rev.setdefault(n,cp)
# resolve ligatures: icon name -> glyph -> codepoint
cm=g.getBestCmap(); lig={}
for lk in g["GSUB"].table.LookupList.Lookup:
    for st in lk.SubTable:
        st=getattr(st,"ExtSubTable",st)
        if hasattr(st,"ligatures"):
            for first,ls in st.ligatures.items():
                for l in ls: lig[(first,*l.Component)]=l.LigGlyph
def g4(n):
    k=tuple(cm.get(ord(c)) for c in n); return lig.get(k)
out={}
for n in names:
    gl=g4(n) or (n if n in rev else None); cp=rev.get(gl)
    if cp is None: print("MISSING",n,gl); continue
    out[n]=cp
g.flavor=None
g=instancer.instantiateVariableFont(g,{"GRAD":0,"opsz":24,"wght":(400,600)})
o=subset.Options(); o.layout_features=[]; o.hinting=False; o.name_IDs=["*"]
s=subset.Subsetter(o); s.populate(unicodes=list(out.values())); s.subset(g)
em=g["head"].unitsPerEm; print("em",em,g["hhea"].ascent,g["hhea"].descent)
g["hhea"].ascent=em; g["hhea"].descent=0; g["hhea"].lineGap=0; o2=g["OS/2"]; o2.sTypoAscender=em; o2.sTypoDescender=0; o2.sTypoLineGap=0; o2.usWinAscent=em; o2.usWinDescent=0
from fontTools.pens.boundsPen import BoundsPen
gs=g.getGlyphSet(); bp=BoundsPen(gs); gs[g.getBestCmap()[out["home"]]].draw(bp); print("home bounds",bp.bounds)
g.save(R+"/res/font/symbols.ttf")
ident=lambda n:"".join(p.capitalize() for p in n.split("_"))
k="package app.avartan.ui.theme\n\n/**\n * Material Symbols Rounded, subset to the icons the app uses. The font keeps its FILL axis, so an\n * icon can fill in when its tab is selected instead of swapping to a different drawing.\n * Regenerate with the names below if an icon is added.\n */\nenum class Sym(val code: Int) {\n"+"".join(f"    {ident(n)}(0x{c:X}),\n" for n,c in sorted(out.items()))+"}\n"
import os; os.makedirs(R+"/java/app/avartan/ui/theme",exist_ok=True); open(R+"/java/app/avartan/ui/theme/Sym.kt","w").write(k)
