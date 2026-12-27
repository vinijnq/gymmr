"""One picture of the full wide room, with the middle of the wall free for words."""
import json, os
from PIL import Image, ImageChops
WEB=os.path.dirname(os.path.abspath(__file__))+'/../../server/web/'; A=WEB+'assets/'
room=Image.open(A+'wide-room.webp').convert('RGBA'); W,H=room.size
red=Image.new('L',(W,H),0)
items=json.load(open(WEB+'layers.json'))['wide']['items']
use={'crossover','dumbbells','rack','leg_press','leg_extension','bench','elliptical','treadmill','barbell'}
box=lambda b:(round(b[0]*W/100),round(b[1]*H/100),max(1,round(b[2]*W/100)),max(1,round(b[3]*H/100)))
items=[i for i in items if i['model'] in use]
for part in ('shade','item'):
  for i in items:
    x,y,w,h=box(i[part]); im=Image.open(A+f"wide-{i['model']}-{part}.webp").convert('RGBA').resize((w,h))
    room.alpha_composite(im,(max(0,x),max(0,y)))
    if part=='item':
      t=Image.open(A+f"wide-{i['model']}-tint.webp").convert('RGBA').getchannel('A').resize((w,h)); c=red.crop((x,y,x+w,y+h))
      c=ImageChops.multiply(c,ImageChops.invert(im.getchannel('A'))); red.paste(ImageChops.add(c,t),(x,y))
room.convert('RGB').save(A+'sala.webp',quality=80,method=6)
z=Image.new('L',(W,H),0); Image.merge('RGBA',(z,z,z,red)).save(A+'sala-tint.webp',quality=80,method=6)
