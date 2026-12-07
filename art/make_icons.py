from PIL import Image, ImageFilter, ImageDraw
import numpy as np, os
import sys; SRC=sys.argv[1] if len(sys.argv)>1 else 'art/icon-source.jpg'
RES='app/src/main/res'
im=Image.open(SRC).convert('RGB'); a=np.array(im).astype(int)
s=a.sum(2)
alpha=np.clip((760-s)/(760-690),0,1)
tile=np.dstack([a,(alpha*255).astype(int)]).astype('uint8')
tile=Image.fromarray(tile,'RGBA').crop((331-6,306-6,1716+7,1723+7))
# inner artwork square
inner=im.crop((403,394,1643,1634))  # 1240
dens={'mdpi':1,'hdpi':1.5,'xhdpi':2,'xxhdpi':3,'xxxhdpi':4}
def feather(img,px):
    w,h=img.size; m=Image.new('L',(w,h),0); d=ImageDraw.Draw(m)
    d.rectangle((px,px,w-px,h-px),fill=255); m=m.filter(ImageFilter.GaussianBlur(px/2))
    img=img.convert('RGBA'); img.putalpha(m); return img
for name,f in dens.items():
    d=f'{RES}/mipmap-{name}'; os.makedirs(d,exist_ok=True)
    L=int(108*f)
    # background: inner art stretched + blurred = matching gradient
    col=np.array(inner).astype(float)[:, 20:60].mean(1)  # tile's own top-to-bottom gradient, from its edge
    col=np.array([np.interp(np.linspace(0,len(col)-1,L),np.arange(len(col)),col[:,k]) for k in range(3)]).T
    bg=Image.fromarray(np.repeat(col[:,None,:],L,1).astype('uint8'),'RGB').filter(ImageFilter.GaussianBlur(max(1,L/40)))
    bg.save(f'{d}/ic_launcher_background.png')
    c=int(L*292/432)
    fg=Image.new('RGBA',(L,L),(0,0,0,0))
    art=feather(inner.resize((c,c),Image.LANCZOS),max(2,int(c*0.05)))
    fg.paste(art,((L-c)//2,(L-c)//2),art)
    fg.save(f'{d}/ic_launcher_foreground.png')
    # monochrome: bright glyph parts (yellow + glass highlights) as alpha
    g=np.array(inner.resize((c,c),Image.LANCZOS)).astype(float)
    lum=0.3*g[...,0]+0.59*g[...,1]+0.11*g[...,2]
    al=np.clip((lum-110)/70,0,1)*255
    yy,xx=np.mgrid[0:c,0:c]; al[((xx-c/2)**2+(yy-c/2)**2)>(0.47*c)**2]=0
    mono=Image.new('RGBA',(L,L),(0,0,0,0))
    mi=Image.fromarray(np.dstack([np.full((c,c,3),255),al]).astype('uint8'),'RGBA')
    mono.paste(mi,((L-c)//2,(L-c)//2),mi); mono.save(f'{d}/ic_launcher_monochrome.png')
    # legacy square + round
    S=int(48*f)
    t=tile.resize((S,S),Image.LANCZOS); t.save(f'{d}/ic_launcher.png')
    r=inner.resize((S,S),Image.LANCZOS).convert('RGBA')
    m=Image.new('L',(S*4,S*4),0); ImageDraw.Draw(m).ellipse((0,0,S*4-1,S*4-1),fill=255)
    r.putalpha(m.resize((S,S),Image.LANCZOS)); r.save(f'{d}/ic_launcher_round.png')
tile.resize((512,512),Image.LANCZOS).save(f'{RES}/drawable-nodpi/app_logo.png')
tile.resize((512,512),Image.LANCZOS).save('app/src/main/ic_launcher-playstore.png')
# preview sheet
sheet=Image.new('RGB',(1100,300),(240,240,240))
fgx=Image.open(f'{RES}/mipmap-xxxhdpi/ic_launcher_foreground.png'); bgx=Image.open(f'{RES}/mipmap-xxxhdpi/ic_launcher_background.png').convert('RGBA')
comp=Image.alpha_composite(bgx,fgx)
def masked(img,shape):
    m=Image.new('L',img.size,0); d=ImageDraw.Draw(m); w=img.size[0]; inset=int(w*18/108)
    if shape=='circle': d.ellipse((inset,inset,w-inset,w-inset),fill=255)
    else: d.rounded_rectangle((inset,inset,w-inset,w-inset),radius=int(w*0.12),fill=255)
    o=img.copy(); o.putalpha(m); return o.crop((inset,inset,w-inset,w-inset))
x=20
for img in [masked(comp,'circle'),masked(comp,'sq'),Image.open(f'{RES}/mipmap-xxxhdpi/ic_launcher.png'),Image.open(f'{RES}/mipmap-xxxhdpi/ic_launcher_round.png')]:
    img=img.resize((240,240),Image.LANCZOS); sheet.paste(img,(x,30),img); x+=260
sheet.save('/tmp/preview.png')
monox=Image.open(f'{RES}/mipmap-xxxhdpi/ic_launcher_monochrome.png'); mb=Image.new('RGBA',monox.size,(60,70,90,255)); Image.alpha_composite(mb,monox).save('/tmp/mono.png')
