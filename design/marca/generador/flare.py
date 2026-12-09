import math, numpy as np
from PIL import Image, ImageDraw, ImageFont
src=Image.open('design/marca/icono-app-ber-2026-12-09.png').convert('RGB')
cx,cy,h=119.5,110,85
def disc(k):
  crop=src.crop((int(cx-h),int(cy-h),int(cx+h),int(cy+h))); sz=int(2*h*k)
  im=crop.resize((sz,sz),Image.LANCZOS).convert('RGBA')
  y,x=np.mgrid[0:sz,0:sz]; d=np.hypot(x-sz/2,y-sz/2)/k
  a=np.clip(1-(d-70)/3,0,1)*255
  im.putalpha(Image.fromarray(a.astype('uint8'))); return im
def streak(W,H,cxp,cyp,L,th):
  y,x=np.mgrid[0:H,0:W].astype(float); dx=np.abs(x-cxp); dy=np.abs(y-cyp)
  ends=np.clip(1-dx/L,0,1)**1.6
  core=np.exp(-(dy/(th*0.35))**2)*ends
  glow=np.exp(-(dy/th)**2)*ends*0.8
  halo=np.exp(-((dx/(th*3))**2+(dy/(th*3))**2))*0.9
  blue=np.array([0,179,255])/255.; white=np.array([1,1,1.])
  rgb=glow[...,None]*blue+core[...,None]*np.array([.6,.9,1])+halo[...,None]*(white*.6+blue*.4)
  return rgb
def logo(k,W,H,L,th):
  base=Image.new('RGBA',(W,H),(0,0,0,0)); dsk=disc(k); base.alpha_composite(dsk,((W-dsk.width)//2,(H-dsk.height)//2))
  arr=np.asarray(base).astype(float)/255.; rgb=arr[...,:3]*arr[...,3:4]
  s=streak(W,H,W/2,H/2+(k*0),L,th)
  out=1-(1-rgb)*(1-np.clip(s,0,1))   # screen
  a=np.clip(np.maximum(arr[...,3],np.max(np.clip(s,0,1),axis=2)),0,1)
  col=np.where(a[...,None]>0,out/np.maximum(a[...,None],1e-4),0)
  return Image.fromarray((np.dstack([np.clip(col,0,1),a])*255).astype('uint8'),'RGBA')
# wide logo like diafragma_flare (600x318)
lg=logo(1.95,600,318,300,9); lg.save('diafragma_nuevo_largo.png')
# icon fg
S=432; fg=logo(1.88,S,S,212,7); fg.save('icon_fg_largo.png')
