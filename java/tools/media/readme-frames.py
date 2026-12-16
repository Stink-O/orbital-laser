# Six borders for the README clips, as SVG with a hole for the clip. svg(style, accent, name, cls) -> (svg, w, h, hole)
import json, math
F={'A':'01110 10001 10001 11111 10001 10001 10001','B':'11110 10001 10001 11110 10001 10001 11110','C':'01111 10000 10000 10000 10000 10000 01111','D':'11110 10001 10001 10001 10001 10001 11110','E':'11111 10000 10000 11110 10000 10000 11111','G':'01111 10000 10000 10011 10001 10001 01111','H':'10001 10001 10001 11111 10001 10001 10001','I':'111 010 010 010 010 010 111','K':'10001 10010 10100 11000 10100 10010 10001','L':'10000 10000 10000 10000 10000 10000 11111','M':'10001 11011 10101 10101 10001 10001 10001','N':'10001 11001 10101 10011 10001 10001 10001','O':'01110 10001 10001 10001 10001 10001 01110','P':'11110 10001 10001 11110 10000 10000 10000','R':'11110 10001 10001 11110 10100 10010 10001','S':'01111 10000 10000 01110 00001 00001 11110','T':'11111 00100 00100 00100 00100 00100 00100','U':'10001 10001 10001 10001 10001 10001 01110','Y':'10001 10001 01010 00100 00100 00100 00100',' ':'000 000 000 000 000 000 000'}
def r(x,y,w,h,c,o=1): return f'<rect x="{x:g}" y="{y:g}" width="{w:g}" height="{h:g}" fill="{c}"'+(f' opacity="{o}"' if o!=1 else '')+'/>'
def text(s,x,y,p,c):
    out=''
    for ch in s:
        rows=F[ch].split()
        for j,row in enumerate(rows):
            for i,b in enumerate(row):
                if b=='1': out+=r(x+i*p,y+j*p,p,p,c)
        x+=(len(rows[0])+1)*p
    return out,x-p
def hull(W,H,hx,hy,hw,hh,rad,fill): # a plate with a hole
    return f'<path fill-rule="evenodd" fill="{fill}" d="M{rad} 0H{W-rad}Q{W} 0 {W} {rad}V{H-rad}Q{W} {H} {W-rad} {H}H{rad}Q0 {H} 0 {H-rad}V{rad}Q0 0 {rad} 0ZM{hx} {hy}V{hy+hh}H{hx+hw}V{hy}Z"/>'
def edge(W,H,rad,c): return f'<rect x=".5" y=".5" width="{W-1}" height="{H-1}" rx="{rad}" fill="none" stroke="{c}"/>'
def corners(W,H,o,L,t,c):
    s=''
    for fx in(0,1):
        for fy in(0,1):
            s+=r(W-o-L if fx else o, H-o-t if fy else o, L,t,c)+r(W-o-t if fx else o, H-o-L if fy else o, t,L,c)
    return s
INK,LINE,TICK='#0c0e13','#3e4450','#6e7684'
def svg(st,a,name,cls):
    W=850
    if st=='corners':
        H,h=486,(12,12,826,462); s=hull(W,H,*h,8,INK)+edge(W,H,8,LINE)+corners(W,H,5,46,2.5,a)
        for i in range(-12,13):
            l=5 if i%4==0 else 3; c=a if i==0 else TICK
            s+=r(W/2+i*9-.5,4,1,l,c)+r(W/2+i*9-.5,H-4-l,1,l,c)
    elif st=='line':
        H,h=482,(4,4,842,474); s=hull(W,H,*h,6,INK)+f'<rect x="1.25" y="1.25" width="{W-2.5}" height="{H-2.5}" rx="5" fill="none" stroke="{a}" stroke-width="2"/>'
    elif st=='dial':
        H,h=494,(18,18,814,458); s=hull(W,H,*h,10,INK)+edge(W,H,10,LINE)
        s+=f'<rect x="17" y="17" width="816" height="460" fill="none" stroke="{a}" stroke-width="1.5"/>'
        n=0
        for i in range(-44,45):
            l,c=(7,'#c9ced8') if i%11==0 else (4,TICK)
            if i==0: l,c=9,a
            x=W/2+i*9; s+=r(x-.5,14-l,1,l,c)+r(x-.5,H-14,1,l,c)
        for i in range(-24,25):
            l,c=(7,'#c9ced8') if i%6==0 else (4,TICK)
            if i==0: l,c=9,a
            y=H/2+i*9; s+=r(14-l,y-.5,l,1,c)+r(W-14,y-.5,l,1,c)
    elif st=='override':
        H,h=494,(18,18,814,458); p=3
        s=r(0,0,W,18,'#7d828c')+r(0,H-18,W,18,'#7d828c')+r(0,0,18,H,'#7d828c')+r(W-18,0,18,H,'#7d828c')
        s+=r(0,0,W,p,'#a9aeb8')+r(0,0,p,H,'#a9aeb8')+r(0,H-p,W,p,'#4b505a')+r(W-p,0,p,H,'#4b505a')
        s+=r(12,12,826,6,'#1a1f29')+r(12,H-18,826,6,'#1a1f29')+r(12,12,6,H-24,'#1a1f29')+r(W-18,12,6,H-24,'#1a1f29')
        import random; R=random.Random(7)
        for i in range(34):
            x=70+R.randrange(0,236)*3; w=R.choice((9,12,18,24)); c=R.choice(('#8b909a','#70757f','#969ba5'))
            if x+w<W-70: s+=r(x,p if i%2 else H-12,w,9 if i%2 else 9-p,c)
        for i in range(18):
            y=70+R.randrange(0,110)*3; c=R.choice(('#8b909a','#70757f','#969ba5'))
            s+=r(p if i%2 else W-12,y,9 if i%2 else 9-p,R.choice((9,12,18)),c)
        O,OL,OD='#e07a12','#ff9a2e','#a3540a'; L=54
        for fx in(0,1):
            for fy in(0,1):
                for (x,y,w,hh) in((0,0,L,18),(0,0,18,L)):
                    X=W-w-x if fx else x; Y=H-hh-y if fy else y; s+=r(X,Y,w,hh,O)
                X=W-L if fx else 0; Y=0 if not fy else H-L
                s+=r(X,0 if not fy else H-18,L,p,OL)+r(X,15 if not fy else H-p,L,p,OD)
                s+=r(0 if not fx else W-18,Y,p,L,OL)+r(15 if not fx else W-p,Y,p,L,OD)
        s+=r(W/2-42,0,84,18,'#12161e')+r(W/2-36,6,72,6,a)+r(W/2-42,H-18,84,18,'#12161e')+r(W/2-36,H-12,72,6,a)
        s+=r(18,18,814,1.5,'#05070a')+r(18,H-19.5,814,1.5,'#05070a')
    elif st=='slot':
        H,h=490,(16,16,818,458); s=hull(W,H,*h,0,'#000000')
        s+=hull(W-8,H-8,0,0,0,0,0,'none')
        for i,(c1,c2) in enumerate((('#c9d6cf','#8fa096'),('#eef5f0','#b3c2b9'))):
            o=4+i*4; s+=r(o,o,W-2*o,4,c1)+r(o,o,4,H-2*o,c1)+r(o,H-o-4,W-2*o,4,c2)+r(W-o-4,o,4,H-2*o,c2)
        s+=r(12,12,826,4,a)+r(12,H-16,826,4,a)+r(12,12,4,H-24,a)+r(W-16,12,4,H-24,a)
    elif st=='plate':
        H,h=520,(8,8,834,466); s=hull(W,H,*h,8,INK)+edge(W,H,8,LINE)+r(8,474,834,2,a)
        t,x=text(name,22,489,2.6,a); s+=t+r(x+14,488,1,20,LINE)
        t,_=text(cls,x+28,492,1.8,'#9aa2b0'); s+=t
        t,x2=text('ORBITAL LASER',0,0,1.8,'#9aa2b0'); t,_=text('ORBITAL LASER',W-22-x2,492,1.8,'#9aa2b0'); s+=t
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" shape-rendering="{"crispEdges" if st in("slot","override") else "auto"}">{s}</svg>',W,H,h
CLIPS=dict(blackhole=('#B070FF','BLACK HOLE','BEAMS'),payload=('#FF8A2E','PAYLOAD','BOMBS'),skybreaks=('#8CC8FF','THE SKY BREAKS','ORBIT'),unloading=('#F000DC','UNLOADING','EARTH'))
STYLES=('corners','line','dial','override','slot','plate')
if __name__=='__main__':
    out={c:{s:dict(zip(('svg','w','h','hole'),svg(s,*v))) for s in STYLES} for c,v in CLIPS.items()}
    open('frames.js','w').write('const FRAMES='+json.dumps(out)+';')
    for s in STYLES: open(f'{s}.svg','w').write(out['payload'][s]['svg'])
