"""The three records and the sounds of the train, for both editions. All of it is made here out of plain waves and noise.
Run: python tools/gen_tunes.py     (needs ffmpeg)"""
import subprocess, tempfile, wave
import numpy as np
from gen_beasts import ASSETS, RP, merge
from gen_invent import LONG
RATE = 32000
rnd = np.random.default_rng(12)

def save(name, x, folder, quality=2):
    x = np.tanh(x/np.abs(x).max()*1.3)
    with tempfile.TemporaryDirectory() as t:
        w = wave.open(t + '/a.wav', 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes((x*26000).astype('<i2').tobytes()); w.close()
        out = ASSETS/f'sounds/{name}.ogg'; subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', t + '/a.wav', '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', str(quality), str(out)], check=True, stdin=subprocess.DEVNULL)
    to = RP/f'sounds/{folder}/{name}.ogg'; to.parent.mkdir(parents=True, exist_ok=True); to.write_bytes(out.read_bytes())

hz = lambda n: 440*2**((n - 69)/12)
def time(s): return np.arange(int(s*RATE))/RATE
def soft(x, n): return np.convolve(x, np.ones(n)/n, 'same')
def ends(x, a=.005, b=.02):
    n, m = int(a*RATE), int(b*RATE); x = x.copy(); x[:n] *= np.linspace(0, 1, n); x[-m:] *= np.linspace(1, 0, m); return x
# What plays: each gives a note of so many seconds
def wood(n, s=.5): t = time(s); f = hz(n); return ends((np.sin(2*np.pi*f*t) + .35*np.sin(2*np.pi*f*3.9*t)*np.exp(-t*30))*np.exp(-t*9))
def pluck(n, s=1.2):
    k = int(RATE/hz(n)); d = rnd.uniform(-1, 1, k); out = np.empty(int(s*RATE))
    for i in range(0, len(out), k): out[i:i + k] = d[:len(out) - i]; d = .497*(d + np.roll(d, 1))
    return ends(out)
def flute(n, s): t = time(s); f = hz(n); v = 1 + .006*np.sin(2*np.pi*5*t)*np.minimum(1, t*3); return ends((np.sin(2*np.pi*f*t*v) + .25*np.sin(4*np.pi*f*t*v) + .05*soft(rnd.standard_normal(len(t)), 4)), .05, .08)
def reed(n, s): t = time(s); f = hz(n); return ends(sum(np.sin(2*np.pi*f*k*t + .03*k*np.sin(2*np.pi*5.5*t))/k for k in range(1, 7)), .02, .05)
def bass(n, s=.4): t = time(s); f = hz(n); return ends((np.sin(2*np.pi*f*t) + .4*np.sin(4*np.pi*f*t))*np.exp(-t*4))
def keys(n, s=.6): t = time(s); f = hz(n); return ends(np.sin(2*np.pi*f*t + 1.2*np.exp(-t*6)*np.sin(2*np.pi*f*2*t))*np.exp(-t*3.5))
def drum(f=70, s=.4): t = time(s); return ends(np.sin(2*np.pi*(f*t + f*.05*(1 - np.exp(-t*30))))*np.exp(-t*10))
def hit(s=.15, n=3): t = time(s); return ends(soft(rnd.standard_normal(len(t)), n)*np.exp(-t*28), .001)
def brush(s=.2): t = time(s); return ends(rnd.standard_normal(len(t))*np.exp(-t*16), .004)

class Tape:
    def __init__(self, seconds, beat): self.x, self.beat = np.zeros(int((seconds + 2)*RATE)), beat; self.n = int(seconds*RATE)
    def put(self, at, x, loud=1):
        i = int(at*self.beat*RATE); x = x[:max(0, len(self.x) - i)]; self.x[i:i + len(x)] += x*loud
    def done(self, echo=.18):
        x = self.x
        for d, a in ((.11, echo), (.23, echo*.6), (.37, echo*.35)): k = int(d*RATE); y = np.zeros_like(x); y[k:] = self.x[:-k]; x = x + y*a
        # What still sounds at the end goes on at the beginning, for the next round.
        out = x[:self.n].copy(); out[:len(x) - self.n] += x[self.n:]; return out

def cave_stomp():
    beat = .5; t = Tape(LONG['record_cave_stomp'], beat); bars = int(LONG['record_cave_stomp']/beat/4)
    tune = [57, None, 60, 62, 64, None, 62, 60, 57, None, 55, 57, 60, None, None, None]; other = [64, None, 67, 69, 67, 64, 62, None, 60, 62, 64, 60, 57, None, None, None]
    for b in range(bars):
        o = b*4; full = b >= 2
        for k, loud in ((0, 1), (1.5, .7), (2, 1), (3, .5), (3.5, .7)): t.put(o + k, drum(62 if k in (0, 2) else 92), loud)
        for k in range(8): t.put(o + k/2, hit(.06, 2), .12 if k % 2 else .2)
        if full:
            for k in (1, 3): t.put(o + k, hit(.12, 8), .8)
            line = (tune if (b//4) % 2 == 0 else other)[(b % 2)*8:(b % 2)*8 + 8]
            for k, n in enumerate(line):
                if n: t.put(o + k/2, wood(n + 12), .55); t.put(o + k/2, wood(n), .4)
        if b % 8 >= 4 and b % 2 == 0 and full:
            for k, n, s in ((0, 81, 1.4), (3, 79, .7), (4, 76, 1.8)): t.put(o + k, flute(n, s), .16)
        t.put(o, bass([33, 33, 36, 31][b//2 % 4], 1.6), .5)
    return t.done()

def iron_road():
    beat = .375; t = Tape(LONG['record_iron_road'], beat); bars = int(LONG['record_iron_road']/beat/4)
    chords = [(43, (59, 62, 67)), (43, (59, 62, 67)), (48, (60, 64, 67)), (43, (59, 62, 67)), (40, (59, 64, 67)), (48, (60, 64, 67)), (50, (62, 66, 69)), (43, (59, 62, 67))]
    tune = [(71, 1), (74, 1), (79, 1), (78, .5), (76, .5), (74, 2), (71, 1), (74, 1), (76, 1), (76, 1), (79, 1), (76, 1), (74, 3), (None, 1), (71, 1), (71, .5), (74, .5), (76, 1), (74, 1), (72, 1), (76, 1), (79, 1), (76, 1), (78, 1), (76, .5), (74, .5), (69, 1), (72, 1), (71, 3), (None, 1)]
    for b in range(bars):
        o = b*4; root, notes = chords[b % 8]
        t.put(o, pluck(root), .8); t.put(o + 2, pluck(root + (7 if root != 50 else -5)), .7)
        for k in (.5, 1, 1.5, 2.5, 3, 3.5): t.put(o + k, pluck(notes[int(k*2) % 3], .7), .4)
        # The wheels over the joints
        for k in (0, .25, 2, 2.25): t.put(o + k, hit(.07, 5), .35)
        for k in range(4): t.put(o + k + .5, brush(.12), .07)
    for turn in range(1, bars//8):
        at = turn*32; play = flute if turn % 2 else lambda n, s: reed(n - 12, s)*.6
        for n, long in tune:
            if n: t.put(at, play(n, long*beat*.95), .24)
            at += long
    return t.done()

def neon_night():
    beat = .5; t = Tape(LONG['record_neon_night'], beat); bars = int(LONG['record_neon_night']/beat/4); third = 2/3
    chords = [(38, (60, 65, 69, 72)), (43, (59, 65, 69, 71)), (36, (59, 64, 67, 71)), (45, (60, 64, 67, 73))]
    licks = [[(0, 76, .6), (third, 74, .3), (1, 72, .6), (2, 69, 1.4)], [(0, 71, .6), (1, 74, .3), (1 + third, 77, .8), (3, 76, .6)], [(0, 79, 1), (1 + third, 76, .3), (2, 74, .6), (3, 71, .7)], [(0, 73, .6), (third, 76, .3), (1, 79, .6), (2, 81, 1.5)]]
    for b in range(bars):
        o = b*4; root, notes = chords[b % 4]
        for k, n in enumerate((root, root + 4 if b % 4 else root + 3, root + 7, chords[(b + 1) % 4][0] + 1)): t.put(o + k, bass(n, .45), .75)
        for k in range(4): t.put(o + k, brush(), .16 if k % 2 else .1)
        for k in (1, 3): t.put(o + k + third, brush(.1), .12)
        for k in (third, 2 + third) if b % 2 else (1, 2 + third, 3 + third): [t.put(o + k, keys(n, .5), .15) for n in notes]
        if b >= 4:
            play = (lambda n, s: reed(n - 12, s)*.5) if (b//4) % 2 else (lambda n, s: keys(n, s + .3))
            for k, n, s in licks[(b + b//4) % 4]: t.put(o + k, play(n, s), .36)
    return t.done(.25)

def whistle():
    t = time(1.9); up = np.clip(t/.12, 0, 1)*np.clip((1.9 - t)/.35, 0, 1); bend = 1 - .05*np.exp(-t*12) - .04*np.clip(t - 1.5, 0, 1)
    phase = np.cumsum(bend)/RATE
    return up*(sum(np.sin(2*np.pi*f*phase*(1 + 0*t)) + .3*np.sin(4*np.pi*f*phase) for f in (311, 370, 466, 554)) + .5*soft(rnd.standard_normal(len(t)), 3))
def chuff(): t = time(.34); return ends(soft(rnd.standard_normal(len(t)), 10)*np.exp(-t*11) + .15*np.sin(2*np.pi*58*t)*np.exp(-t*14), .012)

if __name__ == '__main__':
    for n, make in (('cave_stomp', cave_stomp), ('iron_road', iron_road), ('neon_night', neon_night)): save('record_' + n, make(), 'invent')
    save('train_whistle', whistle(), 'aircraft'); save('train_chuff', chuff(), 'aircraft')
    merge(ASSETS/'sounds.json', lambda d: d.update({n: {'subtitle': f'subtitles.living_seasons.{n}', 'sounds': [f'living_seasons:{n}']} for n in ('train_whistle', 'train_chuff')}))
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({'subtitles.living_seasons.train_whistle': 'Train whistles', 'subtitles.living_seasons.train_chuff': 'Train puffs'}))
    merge(RP/'sounds/sound_definitions.json', lambda d: d['sound_definitions'].update({f'ls.{n}': {'category': 'neutral', 'min_distance': 12, 'max_distance': far, 'sounds': [f'sounds/aircraft/{n}']} for n, far in (('train_whistle', 96), ('train_chuff', 40))}))
