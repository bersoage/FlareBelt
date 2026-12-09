import numpy as np, subprocess, sys
from scipy.ndimage import binary_dilation, gaussian_filter
W,H=1920,1080; fps=60
dec=subprocess.Popen(['ffmpeg','-v','error','-i','in.mp4','-f','rawvideo','-pix_fmt','rgb24','-'],stdout=subprocess.PIPE)
enc=subprocess.Popen(['ffmpeg','-v','error','-y','-f','rawvideo','-pix_fmt','rgb24','-s',f'{W}x{H}','-r','60','-i','-','-c:v','libx264','-crf','16','-pix_fmt','yuv420p','vid.mp4'],stdin=subprocess.PIPE)
Y0,Y1,X0,X1=640,860,480,1440
i=0; boxes=[]
while True:
  b=dec.stdout.read(W*H*3)
  if len(b)<W*H*3: break
  f=np.frombuffer(b,np.uint8).reshape(H,W,3).astype(np.float32)
  t=i/fps
  if t>=1.3:
    r=f[Y0:Y1,X0:X1]
    top=r[:6].mean(0); bot=r[-6:].mean(0)
    w=np.linspace(0,1,Y1-Y0)[:,None,None]
    interp=gaussian_filter(top*(1-w)+bot*w,(0,9,0))
    interp=gaussian_filter(top[None]*(1-w)+bot[None]*w,(0,12,0))
    fill=gaussian_filter(np.minimum(top,np.median(top,0)+4),(40,0))[None]*(1-w)+gaussian_filter(bot,(40,0))[None]*w
    L=r.mean(2); Lb=interp.mean(2)
    dark=(Lb-L)>7
    rows=np.where(dark.mean(1)>0.25)[0]; cols=np.where(dark.mean(0)>0.25)[0]
    if len(rows)>5 and len(cols)>20:
      y0,y1,x0,x1=rows.min(),rows.max(),cols.min(),cols.max()
      boxes.append((round(t,2),y0+Y0,y1+Y0,x0+X0,x1+X0))
      m=np.zeros(L.shape,np.float32); m[max(0,y0-6):y1+7,max(0,x0-6):x1+7]=1
      m=gaussian_filter(m,3)
      ta=np.clip((L-45)/70,0,1)[...,None]
      fixed=fill*(1-ta)+r*ta
      r[:]=r*(1-m[...,None])+fixed*m[...,None]
  enc.stdin.write(np.clip(f,0,255).astype(np.uint8).tobytes()); i+=1
enc.stdin.close(); enc.wait()
print(boxes[:3], boxes[-3:], len(boxes), i)
