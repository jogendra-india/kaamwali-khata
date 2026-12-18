import re, sys
from PIL import Image, ImageDraw, ImageFont

FONT = sys.argv[1]  # font dir
OUT = sys.argv[2]
TEAL=(14,124,123); DARK=(11,95,94); CREAM=(255,248,238); MARIGOLD=(244,163,0)
RUPEE="M47,42h18v3.5h-6.2c0.9,1 1.5,2.2 1.8,3.5h4.4v3.5h-4.4c-0.7,4.2 -4,6.9 -8.7,7.2l9.6,10.3h-5.2l-9.3,-10v-3.4h3.2c3,0 5,-1.5 5.6,-4.1h-8.8v-3.5h8.6c-0.7,-2 -2.6,-3.4 -5.4,-3.4h-3.2z"

def path_points(d):
    toks=re.findall(r'[A-Za-z]|-?\d*\.?\d+', d)
    pts=[]; x=y=0; i=0; cmd=None
    def num():
        nonlocal i; v=float(toks[i]); i+=1; return v
    while i<len(toks):
        if re.match('[A-Za-z]',toks[i]): cmd=toks[i]; i+=1
        if cmd=='M': x,y=num(),num(); pts.append((x,y)); cmd='L'
        elif cmd=='L': x,y=num(),num(); pts.append((x,y))
        elif cmd=='h': x+=num(); pts.append((x,y))
        elif cmd=='v': y+=num(); pts.append((x,y))
        elif cmd=='l': x+=num(); y+=num(); pts.append((x,y))
        elif cmd=='c':
            x1,y1,x2,y2,dx,dy=[num() for _ in range(6)]
            p0=(x,y); p1=(x+x1,y+y1); p2=(x+x2,y+y2); p3=(x+dx,y+dy)
            for k in range(1,13):
                t=k/12; a=(1-t)**3; b=3*(1-t)**2*t; c=3*(1-t)*t*t; e=t**3
                pts.append((a*p0[0]+b*p1[0]+c*p2[0]+e*p3[0], a*p0[1]+b*p1[1]+c*p2[1]+e*p3[1]))
            x,y=p3
        elif cmd in 'zZ': pass
        else: raise ValueError(cmd)
    return pts

def icon(size, rounded=False):
    s=4  # supersample
    S=size*s; k=S/108
    im=Image.new('RGBA',(S,S),(0,0,0,0)); d=ImageDraw.Draw(im)
    if rounded: d.rounded_rectangle([0,0,S-1,S-1], radius=int(S*0.22), fill=TEAL)
    else: d.rectangle([0,0,S,S], fill=TEAL)
    # scale so the 108 safe-zone art fills more of a flat icon
    z=1.35; off=54-54*z
    def T(p): return ((p[0]*z+off)*k, (p[1]*z+off)*k)
    d.rounded_rectangle([*T((32,30)), *T((74,78))], radius=int(4*z*k), fill=CREAM)
    d.rectangle([*T((38,30)), *T((41,78))], fill=DARK)
    d.polygon([T(p) for p in path_points(RUPEE)], fill=MARIGOLD)
    return im.resize((size,size), Image.LANCZOS)

icon(512).convert('RGB').save(f'{OUT}/icon-512.png')

# Feature graphic 1024 x 500
W,H=1024,500
fg=Image.new('RGB',(W,H),TEAL); d=ImageDraw.Draw(fg)
d.ellipse([700,-180,1200,320], fill=DARK)
d.ellipse([-120,330,260,710], fill=(12,110,109))
ic=icon(300, rounded=True)
fg.paste(ic,(70,100),ic)
bold=ImageFont.truetype(f'{FONT}/mukta_bold.ttf',74, layout_engine=ImageFont.Layout.RAQM)
semi=ImageFont.truetype(f'{FONT}/mukta_semibold.ttf',46, layout_engine=ImageFont.Layout.RAQM)
reg=ImageFont.truetype(f'{FONT}/mukta_regular.ttf',34, layout_engine=ImageFont.Layout.RAQM)
d.text((420,112),"Kaamwali Khata", font=bold, fill=(255,255,255))
d.text((422,212),"कामवाली खाता", font=semi, fill=MARIGOLD)
d.text((422,292),"Haazri aur salary ka hisaab,", font=reg, fill=CREAM)
d.text((422,338),"ek tap mein.", font=reg, fill=CREAM)
fg.save(f'{OUT}/feature-graphic-1024x500.png')
print('ok')
