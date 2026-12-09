import numpy as np
from PIL import Image, ImageDraw, ImageFont
exec(open('flare.py').read().split("# wide logo")[0])
R='app/src/main/res/'
# 1 logo ancho (mismo tamaño que el viejo)
logo(1.95,600,318,300,9).save(R+'drawable-nodpi/diafragma_flare.png')
# 2 icono adaptativo
logo(1.88,432,432,212,7).save(R+'drawable-nodpi/ic_launcher_foreground.png')
Image.open('new_bg.png').save(R+'drawable-nodpi/ic_launcher_background.png')
# 3 diafragma cuadrado (widgets), destello dentro del cuadro
logo(4.0,824,824,410,18).save(R+'drawable-nodpi/diafragma.png')
# 4 banner TV 640x360
W,H=640,360
y,x=np.mgrid[0:H,0:W].astype(float)
base=np.array([3,8,18.]); hi=np.array([16,40,66.])
t=np.exp(-(((x-330)/380)**2+((y-60)/260)**2))
bg=base+(hi-base)*t[...,None]
im=Image.fromarray(bg.clip(0,255).astype('uint8')).convert('RGBA')
lg=logo(1.45,420,240,205,6)
im.alpha_composite(lg,(140-210,178-120))
d=ImageDraw.Draw(im)
f1=ImageFont.truetype(R+'font/montserrat_800_italic.ttf',58); f2=ImageFont.truetype(R+'font/exo_500.ttf',17)
tx,ty=262,138
# FLARE plateado, BELT azul con degradado
def grad_text(txt,pos,font,c1,c2):
  w=int(d.textlength(txt,font=font))+20; hgt=font.size+30
  m=Image.new('L',(w,hgt),0); ImageDraw.Draw(m).text((0,0),txt,font=font,fill=255)
  g=Image.new('RGBA',(w,hgt)); gp=np.zeros((hgt,w,4),'uint8')
  for yy in range(hgt):
    f=min(1,yy/(font.size*1.1)); gp[yy,:,:3]=[int(c1[i]*(1-f)+c2[i]*f) for i in range(3)]
  gp[...,3]=np.asarray(m); g=Image.fromarray(gp,'RGBA'); im.alpha_composite(g,pos); return w-20
w=grad_text('FLARE',(tx,ty),f1,(255,255,255),(201,209,220))
grad_text('BELT',(tx+w,ty),f1,(95,211,255),(10,111,224))
d.text((tx+4,ty+72),'M O V I E S   ·   S E R I E S   ·   E P I S O D E S'.replace('   ','  '),font=f2,fill=(214,221,232))
im.convert('RGB').save(R+'drawable-xhdpi/banner.png')
