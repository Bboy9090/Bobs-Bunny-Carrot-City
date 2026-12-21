#!/usr/bin/env python3
"""Original procedural duo-finisher musical accent for Bob's Bunny: Carrot City."""
import argparse, hashlib, math, random, struct, wave
from pathlib import Path
RATE=32000
DURATION=.84
TAU=math.tau
def main():
    ap=argparse.ArgumentParser();ap.add_argument('--out',type=Path,required=True);a=ap.parse_args()
    a.out.mkdir(parents=True,exist_ok=True)
    rng=random.Random(20261220)
    values=[]
    for i in range(round(DURATION*RATE)):
        t=i/RATE
        attack=min(1,t/.012)
        tail=max(0,1-t/DURATION)**1.35
        # Warm rising chord, original voicing. Detuned harmonics evoke cartoon brass.
        brass=0.
        for n,f in enumerate((196,246.942,293.665,392)):
            delay=n*.033
            u=t-delay
            if u<0:continue
            env=min(1,u/.028)*math.exp(-u*2.7)
            phase=TAU*f*(u+.026*u*u)
            brass+=env*(.62*math.sin(phase)+.19*math.sin(phase*2)+.09*math.sin(phase*3))*.22
        boom=.49*math.sin(TAU*(79*t-27*t*t))*math.exp(-t*14)
        sparkle=.12*math.sin(TAU*(660*t+290*t*t))*math.exp(-t*6)
        noise=.13*rng.uniform(-1,1)*math.exp(-t*42)
        values.append((brass+boom+sparkle+noise)*attack*tail)
    gain=.73/max(map(abs,values))
    out=a.out/'sfx_duo_sting.wav'
    with wave.open(str(out),'wb') as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h',round(x*gain*32767)) for x in values))
    print(out.name,out.stat().st_size,hashlib.sha256(out.read_bytes()).hexdigest())
if __name__=='__main__':main()
