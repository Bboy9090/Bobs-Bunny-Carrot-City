#!/usr/bin/env python3
"""Original Bob's Bunny: Carrot City score + SFX, no external samples.

All motifs, notes, envelopes, percussion and effects are defined below.
Requires Python 3 standard library and ffmpeg (native Vorbis encoder).
Produces 5 loopable stereo Ogg tracks and 19 short mono PCM WAV effects.
"""
import argparse, array, hashlib, json, math, random, subprocess, tempfile, wave
from pathlib import Path

RATE = 32000
TAU = 2*math.pi
SEED = 20261220

def midi(n): return 440.0 * 2**((n-69)/12)
def env(t,d,a=.012,r=.09):
    return min(1.0,t/a,max(0.0,(d-t)/r))

def render_music(theme, bpm, chords, motif, style, out):
    beat=60/bpm; bars=16; count=round(bars*4*beat*RATE)
    left=array.array('f',[0])*count; right=array.array('f',[0])*count
    rng=random.Random(SEED+sum(map(ord,theme)))
    def note(pitch, at, length, gain, instrument, pan=0.0):
        d=length*beat; phase=TAU*midi(pitch)/RATE; start=round(at*beat*RATE)
        n=round(d*RATE); gl=math.sqrt((1-pan)*.5)*gain; gr=math.sqrt((1+pan)*.5)*gain
        for i in range(n):
            t=i/RATE; p=phase*i
            if instrument=='bass':
                v=(math.sin(p)+.35*math.sin(2*p)+.17*math.sin(3*p))*env(t,d,.012,.1)*math.exp(-1.5*t)
            elif instrument=='brass':
                v=math.tanh(1.45*(math.sin(p+.13*math.sin(TAU*5.1*t))+.40*math.sin(2*p)+.22*math.sin(3*p)))*env(t,d,.045,.1)
            elif instrument=='glass':
                v=(math.sin(p)+.22*math.sin(2.01*p)+.14*math.sin(3.98*p))*env(t,d,.005,.14)*math.exp(-5*t)
            elif instrument=='pad':
                v=(math.sin(p)+.35*math.sin(p*1.003)+.25*math.sin(2*p))*env(t,d,.12,.18)*.66
            else:
                v=(math.sin(p)+.48*math.sin(2*p)+.23*math.sin(3*p)+.10*math.sin(5*p))*env(t,d,.007,.09)*math.exp(-4*t)
            j=(start+i)%count; left[j]+=v*gl; right[j]+=v*gr
    def drum(kind,at,gain,pan=0.0):
        d={'kick':.22,'snare':.16,'hat':.075,'clap':.115}[kind]; n=int(d*RATE); start=round(at*beat*RATE)
        gl=math.sqrt((1-pan)*.5)*gain; gr=math.sqrt((1+pan)*.5)*gain; old=0.
        for i in range(n):
            t=i/RATE; noise=rng.uniform(-1,1); high=noise-old;old=noise
            if kind=='kick': v=math.sin(TAU*(48*t+55*.04*(1-math.exp(-t/.04))))*math.exp(-t/0.055)+.09*noise*math.exp(-t/.009)
            elif kind=='snare': v=(.62*high+.38*math.sin(TAU*185*t))*math.exp(-t/.043)
            elif kind=='clap': v=high*(math.exp(-t/.028)+(math.exp(-(t-.018)/.021) if t>.018 else 0))*.48
            else: v=high*math.exp(-t/.015)*.75
            v*=env(t,d,.002,.008); j=(start+i)%count;left[j]+=v*gl;right[j]+=v*gr
    for bar in range(bars):
        chord=chords[bar%len(chords)]; root=chord[0]; base=bar*4
        # Bass movement is arranged against each real chord, not random notes.
        bass=[root-12,root-12,root-5,root-12,root-12,root-5,root-12,root-12]
        for i,p in enumerate(bass):
            if style=='court' and i in (1,5):continue
            note(p,base+i*.5,.40 if i%2==0 else .31,.19,'bass',-.02)
        # Off-beat stabs and counters; contrasting colors across each score.
        for k,t in enumerate((.5,1.5,2.5,3.5)):
            if style=='hub' and k==2:continue
            for c in chord:
                note(c+12,base+t,.34,.051 if style!='court' else .063,'pluck' if style in ('hub','city') else 'brass',-.38 if k%2==0 else .38)
        if style in ('city','stage'):
            for c in chord:note(c+12,base,3.8,.025,'pad',.45)
        pattern=motif[bar%len(motif)]
        for pos,interval,length in pattern:
            # Lead stays uniquely arranged to each track, with a second phrase on bars 8–15.
            p=root+24+interval
            if bar>=8 and bar%4==3: p-=12
            note(p,base+pos,length,.145 if style!='court' else .118,'glass' if style in ('hub','stage') else 'brass',.12)
            if bar>=8 and int(pos*2)%3==0:note(p-12,base+pos+.20,length*.62,.038,'pluck',-.5)
        for k,t in enumerate((0,1,2,3)):
            if k in (0,2) or (style in ('court','chase') and k==3):drum('kick',base+t,.25)
            if k in (1,3):drum('snare' if style!='city' else 'clap',base+t,.13,.06)
        for i in range(8):drum('hat',base+i*.5+(0.035 if i%2 else 0),.045 if i%2==0 else .065,.44 if i%2 else -.32)
        if bar%4==3:
            for t in (3.25,3.5,3.75):drum('snare',base+t,.075,.12)
    peak=max(max(abs(x) for x in left),max(abs(x) for x in right)); scale=.75/max(peak,.001)
    with tempfile.TemporaryDirectory() as td:
        wav=Path(td)/'mix.wav'; pcm=array.array('h')
        for l,r in zip(left,right):pcm.extend((int(l*scale*32767),int(r*scale*32767)))
        with wave.open(str(wav),'wb') as w:w.setparams((2,2,RATE,0,'NONE','not compressed'));w.writeframes(pcm.tobytes())
        subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-i',str(wav),'-c:a','vorbis','-strict','-2','-b:a','96k','-metadata','title='+theme,'-metadata','artist=Bob\'s Bunny: Carrot City (original synthesized score)',str(out)],check=True)
    return dict(bpm=bpm,bars=bars,samples=count,seconds=round(count/RATE,3),peak=round(peak*scale,4))

def effect(name,d,parts,output):
    n=round(d*RATE); rng=random.Random(SEED+sum(map(ord,name))); result=array.array('f',[0])*n
    # Layer a distinct swept oscillator or shaped noise per authored event.
    for start,length,f0,f1,gain,shape in parts:
        total=round(length*RATE); phase=0.; old=0.
        for i in range(total):
            t=i/RATE; j=round(start*RATE)+i
            if j>=n:break
            freq=f0*(f1/max(f0,1))**(t/max(length,.001));phase+=TAU*freq/RATE
            noise=rng.uniform(-1,1); high=noise-old;old=noise
            e=env(t,length,.006,min(.09,length*.35))*math.exp(-t/(length*.8))
            if shape=='noise':v=high*.65+noise*.35
            elif shape=='spring':v=math.sin(phase+1.1*math.sin(TAU*24*t))+.25*math.sin(2*phase)
            elif shape=='metal':v=math.sin(phase)+.5*math.sin(2.17*phase)+.22*math.sin(3.91*phase)
            elif shape=='punch':v=math.tanh(2*math.sin(phase))+.18*noise
            else:v=math.sin(phase)+.23*math.sin(2*phase)
            result[j]+=gain*e*v
    peak=max(abs(x) for x in result); scale=.74/max(peak,.001)
    pcm=array.array('h',(int(x*scale*32767) for x in result))
    with wave.open(str(output),'wb') as w:w.setparams((1,2,RATE,0,'NONE','not compressed'));w.writeframes(pcm.tobytes())
    return dict(seconds=d,samples=n,peak=round(peak*scale,4))

def main():
    ap=argparse.ArgumentParser();ap.add_argument('--out',type=Path,required=True);args=ap.parse_args()
    args.out.mkdir(parents=True,exist_ok=True);manifest={}
    # Four-beat melodic phrases encoded as (beat, semitone interval, beat duration).
    a=[[(0,0,.40),(.75,4,.44),(1.5,7,.39),(2,9,.55),(3,7,.42),(3.5,4,.38)],[(0,2,.6),(1,5,.42),(1.75,7,.36),(2.5,11,.6),(3.4,7,.4)],[(0,7,.45),(.5,4,.45),(1,0,.62),(2,4,.5),(2.75,7,.5),(3.5,9,.38)],[(0,5,.54),(.75,2,.5),(1.5,0,.65),(2.5,4,.68),(3.5,2,.4)]]
    b=[[(0,7,.28),(.5,9,.3),(1,12,.45),(1.75,9,.3),(2.25,7,.4),(3,4,.7)],[(0,4,.4),(.75,7,.4),(1.5,9,.4),(2,14,.45),(3,12,.65)],[(0,2,.36),(.5,5,.4),(1.25,7,.6),(2.25,5,.35),(3,2,.6)],[(0,0,.5),(.75,4,.4),(1.5,7,.4),(2.25,9,.45),(3,12,.65)]]
    c=[[(0,0,.55),(1.25,7,.48),(2,10,.5),(3,7,.65)],[(.5,3,.5),(1.5,5,.4),(2.25,7,.7),(3.5,2,.35)],[(0,7,.35),(.75,5,.4),(1.5,3,.7),(2.5,10,.45),(3.25,7,.5)],[(0,5,.48),(1,3,.6),(2.5,0,.6),(3.5,2,.32)]]
    e=[[(.25,0,.35),(1,3,.32),(1.75,7,.35),(2.5,10,.35),(3.25,7,.42)],[(0,12,.38),(.75,10,.4),(1.5,7,.36),(2.25,3,.6),(3.5,5,.3)],[(0,7,.45),(1,0,.35),(1.5,3,.35),(2.75,5,.35),(3.5,7,.3)],[(0,10,.55),(1,7,.4),(2,3,.34),(2.5,5,.35),(3,0,.6)]]
    themes=[
        ('music_hub',108,[(48,52,55),(45,48,52),(41,45,48),(43,47,50)],a,'hub'),
        ('music_stage',132,[(50,54,57),(47,50,54),(43,47,50),(45,49,52)],b,'stage'),
        ('music_city',112,[(50,53,57),(55,58,62),(48,52,55),(53,57,60)],c,'city'),
        ('music_court',120,[(45,48,52),(41,45,48),(43,47,50),(40,44,47)],e,'court'),
        ('music_chase',146,[(48,51,55),(44,48,51),(46,50,53),(43,47,50)],b,'chase'),
    ]
    for name,bpm,chords,motif,style in themes:
        path=args.out/(name+'.ogg');manifest[path.name]=render_music(name,bpm,chords,motif,style,path)
        print('rendered',path.name,flush=True)
    # SFX: (start seconds,duration,start Hz,end Hz,amplitude,timbre)
    specs={
      'jump':(.29,[(0,.23,260,850,.7,'spring'),(.025,.19,520,1160,.21,'tone')]),
      'pickup':(.23,[(0,.11,780,1080,.48,'metal'),(.075,.15,1310,1560,.46,'tone')]),
      'golden':(.58,[(0,.19,660,660,.36,'metal'),(.10,.19,880,880,.36,'metal'),(.2,.35,1320,1320,.4,'tone')]),
      'boing':(.36,[(0,.34,480,150,.7,'spring'),(0,.07,130,70,.35,'punch')]),
      'bonk':(.31,[(0,.13,215,72,.74,'punch'),(.015,.16,390,118,.35,'metal'),(0,.07,100,100,.15,'noise')]),
      'victory':(1.36,[(0,.26,523,523,.4,'metal'),(.18,.24,659,659,.38,'tone'),(.36,.26,784,784,.36,'tone'),(.54,.68,1047,1047,.42,'metal'),(.54,.65,523,523,.25,'tone')]),
      'dash':(.42,[(0,.29,120,740,.45,'spring'),(0,.31,1,1,.36,'noise'),(.17,.22,620,220,.28,'tone')]),
      'hit':(.25,[(0,.12,135,62,.75,'punch'),(0,.045,1,1,.35,'noise'),(.035,.16,590,320,.22,'metal')]),
      'heavy':(.43,[(0,.22,100,42,.85,'punch'),(0,.09,1,1,.5,'noise'),(.08,.26,400,110,.32,'metal')]),
      'whiff':(.18,[(0,.17,1,1,.54,'noise'),(.012,.13,400,160,.2,'tone')]),
      'assist':(.49,[(0,.25,320,930,.45,'spring'),(.15,.25,740,1040,.42,'metal')]),
      'duo':(.82,[(0,.36,100,45,.64,'punch'),(.02,.22,1,1,.42,'noise'),(.19,.30,390,840,.32,'spring'),(.38,.38,1047,1320,.38,'metal')]),
      'pass':(.28,[(0,.19,420,160,.5,'spring'),(.04,.18,95,70,.30,'punch')]),
      'shoot':(.34,[(0,.23,210,670,.52,'spring'),(.05,.25,1,1,.23,'noise')]),
      'swish':(.53,[(0,.24,1,1,.24,'noise'),(.14,.21,660,990,.47,'metal'),(.28,.22,990,1320,.37,'tone')]),
      'steal':(.24,[(0,.19,180,620,.55,'spring'),(.02,.13,140,100,.26,'punch')]),
      'switch':(.26,[(0,.105,440,620,.45,'tone'),(.10,.15,660,870,.35,'tone')]),
      'deny':(.20,[(0,.18,220,145,.53,'tone')]),
      'land':(.19,[(0,.17,98,56,.68,'punch'),(0,.08,1,1,.18,'noise')]),
    }
    for name,(d,parts) in specs.items():
        path=args.out/('sfx_'+name+'.wav');manifest[path.name]=effect(name,d,parts,path)
    for name,meta in manifest.items():meta['sha256']=hashlib.sha256((args.out/name).read_bytes()).hexdigest();meta['bytes']=(args.out/name).stat().st_size
    print(json.dumps(manifest,indent=2))
if __name__=='__main__':main()
