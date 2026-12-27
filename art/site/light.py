import bpy,sys,numpy as np
from PIL import Image
def read(p):
  i=bpy.data.images.load(p); i.colorspace_settings.name='Non-Color'; a=np.empty(i.size[0]*i.size[1]*4,np.float32); i.pixels.foreach_get(a); a=a.reshape(i.size[1],i.size[0],4)[::-1].copy(); bpy.data.images.remove(i); return a
def tone(x,e=1.0):
  x=np.maximum(x*e,0); y=(x*(2.51*x+.03))/(x*(2.43*x+.59)+.14); y=np.clip(y,0,1); return np.where(y<=.0031308,12.92*y,1.055*y**(1/2.4)-.055)
if __name__=='__main__':
  a=read(sys.argv[1]);e=float(sys.argv[3]) if len(sys.argv)>3 else .8
  Image.fromarray((tone(a[...,:3],e)*255).astype('uint8')).save(sys.argv[2])
