import sys, math
from PIL import Image, ImageDraw, ImageFont
k=float(sys.argv[1])
src=Image.open('design/marca/icono-app-ber-2026-12-09.png').convert('RGB')
cx,cy,h=119.5,110,85
crop=src.crop((int(cx-h),int(cy-h),int(cx+h),int(cy+h)))
S=432; sz=int(2*h*k)
fg=crop.resize((sz,sz),Image.LANCZOS)
m=Image.new('L',(sz,sz),0); px=m.load()
for y in range(sz):
  for x in range(sz):
    d=math.hypot(x-sz/2,y-sz/2)/k
    px[x,y]=255 if d<70 else max(0,int(255*(1-(d-70)/14)))
fgl=Image.new('RGBA',(S,S),(0,0,0,0)); t=fg.convert('RGBA'); t.putalpha(m)
fgl.paste(t,((S-sz)//2,(S-sz)//2),t)
bg=Image.new('RGB',(S,S)); bp=bg.load()
top=(16,36,56); bot=(4,10,19)
for y in range(S):
  f=y/S; c=tuple(int(top[i]*(1-f)+bot[i]*f) for i in range(3))
  for x in range(S): bp[x,y]=c
bg.save('new_bg.png'); fgl.save('new_fg.png')
def icon(bgp,fgp,shape,size):
  b=Image.open(bgp).convert('RGBA').resize((S,S)); f=Image.open(fgp).convert('RGBA').resize((S,S))
  b.alpha_composite(f)
  v=int(S*72/108); o=(S-v)//2; im=b.crop((o,o,o+v,o+v))
  mk=Image.new('L',(v*4,v*4),0); d=ImageDraw.Draw(mk)
  if shape=='circle': d.ellipse((0,0,v*4-1,v*4-1),fill=255)
  elif shape=='squircle': d.rounded_rectangle((0,0,v*4-1,v*4-1),radius=int(v*4*0.36),fill=255)
  else: d.rounded_rectangle((0,0,v*4-1,v*4-1),radius=int(v*4*0.18),fill=255)
  mk=mk.resize((v,v),Image.LANCZOS); im.putalpha(mk)
  return im.resize((size,size),Image.LANCZOS)
W,H=1000,560
sheet=Image.new('RGBA',(W,H),(14,18,28,255)); d=ImageDraw.Draw(sheet)
fnt=ImageFont.load_default(size=22)
for r,(lab,bgp,fgp) in enumerate([('Nuevo','new_bg.png','new_fg.png'),('Actual','cur_bg.png','cur_fg.png')]):
  y=40+r*260; d.text((30,y+70),lab,fill=(220,228,240),font=fnt)
  for i,sh in enumerate(['circle','squircle','rounded']):
    sheet.alpha_composite(icon(bgp,fgp,sh,170),(200+i*200,y))
  sheet.alpha_composite(icon(bgp,fgp,'circle',56),(820,y+57))
sheet.convert('RGB').save('preview.png')
