#!/usr/bin/env python3
"""Original procedural ambience and footfall for Bob's Bunny. No recordings or paid samples."""
import argparse,math,random,struct,wave,hashlib,json
from pathlib import Path
RATE=24000
TAU=2*math.pi
def write(p,values,peak):
    norm=peak/max(abs(v) for v in values)
    with wave.open(str(p),'wb') as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h',round(v*norm*32767)) for v in values))
def cyclic_layer(name,out,seed):
    rng=random.Random(seed);duration=8;N=RATE*duration
    bands={'stage':[(5,30,16,.45),(100,700,24,.18),(800,1700,12,.05)],
           'city':[(20,80,18,.55),(90,400,22,.14),(700,1800,10,.06)],
           'court':[(35,130,18,.48),(145,600,24,.22),(700,2250,16,.08)]}[name]
    tones=[]
    for lo,hi,count,gain in bands:
        for _ in range(count):
            k=rng.randint(lo*duration,hi*duration)
            tones.append((TAU*k/N,rng.uniform(0,TAU),rng.uniform(.45,1)*gain/math.sqrt(count)))
    vals=[]
    for i in range(N):
        t=i/N
        # All resonances and envelopes have an integer number of periods within the loop.
        wind=(.73+.18*math.sin(TAU*t+1.1)+.09*math.sin(TAU*3*t+2.1))
        if name=='court': wind=.76+.16*math.sin(TAU*2*t+.7)+.08*math.sin(TAU*5*t)
        v=sum(g*math.sin(w*i+phase) for w,phase,g in tones)*wind
        if name=='stage':
            # Two soft, nonvocal distant chirps; envelope is circular.
            for c in (.23,.71):
                d=min(abs(t-c),1-abs(t-c))
                e=max(0,1-d/.026)**2
                v+=.055*e*math.sin(TAU*1200*i/RATE+4*math.sin(TAU*12*t))
        vals.append(v)
    write(out,vals,.57)
def footstep(out):
    rng=random.Random(993);vals=[];n=int(.135*RATE)
    last=0.
    for i in range(n):
        t=i/RATE;last=.68*last+.32*rng.uniform(-1,1)
        e=min(1,t/.004)*math.exp(-t*42)*max(0,1-t/.135)
        v=(.56*math.sin(TAU*(105*t-95*t*t))+.30*last)*e
        vals.append(v)
    write(out,vals,.75)
def main():
    p=argparse.ArgumentParser();p.add_argument('--out',type=Path,required=True);a=p.parse_args();a.out.mkdir(parents=True,exist_ok=True)
    for n,seed in [('stage',20261221),('city',20261222),('court',20261223)]:
        cyclic_layer(n,a.out/f'ambience_{n}.wav',seed)
    footstep(a.out/'sfx_footstep.wav')
    names=['ambience_stage.wav','ambience_city.wav','ambience_court.wav','sfx_footstep.wav']
    print(json.dumps({n:dict(bytes=(a.out/n).stat().st_size,sha256=hashlib.sha256((a.out/n).read_bytes()).hexdigest()) for n in names},indent=2))
if __name__=='__main__':main()
