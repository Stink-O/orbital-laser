//! The Unloading's void: a player whose chunk is switched off under them falls with it, and the void catches them. Their
//! fall is slowed to a stop, then they are drawn up out of the hole, carried over the land that is left to the last
//! chunk, and put down on it: wherever they stood, they end up on the last chunk. It happens again if they walk off it
//! onto a chunk that then goes. One standing on far land (seen to go, never taken out: the last chunk is the one aimed
//! at, however far) is taken from it the same way once it has gone from the picture.
//!
//! It carries them through the fork's `world.carry-player`, as the Tsunami's surge does (surge.rs): each tick their move
//! in place of their own (the game's collision move, no gravity, no drag), never faster than a few blocks a tick. Only
//! with the terrain on (else nothing goes out from under them) and the KNOCKBACK switch on; a flying player is left
//! alone, and sneak held half a second breaks free (the game decides), after which they fall as the hole lets them.
#![cfg_attr(not(test), allow(dead_code))]
use crate::carry::CarryTick;
use crate::strike::UlGeo;

/// The most it carries them a tick: up, and across (the game's own clamp is 4 an axis).
const UP: f64 = 2.4;
const ACROSS: f64 = 2.8;
/// Ticks in a chunk that has gone, falling or down in its hole, before the void has them (some four blocks down).
const FALLING: u32 = 8;
/// How long their fall is slowed over, seconds.
const CATCH: f64 = 0.8;
/// How high over the higher of where it caught them and the last chunk's top it carries them across.
const OVER: f64 = 26.0;
/// How far over the last chunk's top they are let go.
const DROP: f64 = 1.0;
/// Broken free, how long they must stand on land that is still there before it can have them again (ticks).
const REARM: u32 = 20;
/// How far under the last chunk's top someone in a chunk that has gone counts as in the hole, falling or not (one who
/// came down a cave to its floor, or was let go).
const SUNK: f64 = 3.0;
/// The way across barred (land in it higher than they are carried): after this many ticks of getting nowhere it is
/// raised, this much a tick, up to MOST_RAISED over where it began.
const BARRED: u32 = 4;
const RAISE: f64 = 2.5;
const MOST_RAISED: f64 = 120.0;
/// The last stretch (blocks from the last chunk's middle) over which they come down onto it, and the rise's last
/// stretch (blocks under the height they cross at) over which they begin to move across.
const DESCENT: f64 = 48.0;
const TURN: f64 = 12.0;
/// The most its move changes from one tick to the next, on any axis (blocks a tick): no jerk.
const SLEW: f64 = 0.22;
/// How fast their view is brought round as they come in (degrees a tick at most).
const FACE: f64 = 3.0;
/// It gives up (lets go where they are) this long after it began to carry them, seconds, and this much longer a block
/// of the way.
const GIVE_UP: f64 = 16.0;
const GIVE_UP_A_BLOCK: f64 = 0.03;

enum State {
    Idle,
    /// Caught: falling at `v` blocks a tick as it took them at `t0`.
    Catch { t0: f64, v: f64 },
    /// Drawn up to `h` and across to `to`, given up at `by` (where on the last chunk they are put down, and the ground there); `vel` the move it asked for a tick ago and `went` where they were then; `barred` the ticks it has made no headway across; `h0` the height it first meant to cross at.
    Lift { by: f64, h: f64, h0: f64, vel: [f64; 3], went: [f64; 2], barred: u32, to: [f64; 3] },
}

pub struct Void {
    geo: UlGeo,
    state: State,
    fall: u32,
    last_y: f64,
    asked: [bool; 2],
    free: bool,
    steady: u32,
    /// How many times it has taken them, and when it last put them down (for the tests).
    pub taken: u32,
    pub put_down: Option<f64>,
}

fn ease(x: f64) -> f64 {
    let x = x.clamp(0.0, 1.0);
    x * x * x * (x * (6.0 * x - 15.0) + 10.0)
}

impl Void {
    pub fn new(geo: UlGeo, feet: [f64; 3]) -> Void {
        Void { geo, state: State::Idle, fall: 0, last_y: feet[1], asked: [false; 2], free: false, steady: 0, taken: 0, put_down: None }
    }
    /// Whether it is over: the world loading back and no one in its hands.
    pub fn over(&self, t: f64) -> bool {
        matches!(self.state, State::Idle) && t > self.geo.until()
    }
    pub fn lifted(&self) -> bool {
        !matches!(self.state, State::Idle)
    }
    /// What to let them go with (`world.push-player` while carried): a small fall, which keeps the game from putting a
    /// creative player back into flight as the carry stops.
    pub fn set_down(&self) -> Option<[f32; 3]> {
        self.lifted().then_some([0.0, -0.08, 0.0])
    }
    /// One tick, the strike `t` seconds in, the player's feet at `feet`; `held`: the game's last answer (about the carry
    /// asked two ticks ago; false: they broke free); `flying`: whether the game has them flying; `yaw` their view's, and
    /// `turn` whether it may be turned (`/orbital carryview`): as they come in over the last chunk it is brought round
    /// to look out from it, over what is left, the way they came.
    pub fn tick(&mut self, t: f64, feet: [f64; 3], held: bool, flying: bool, yaw: f64, turn: bool) -> CarryTick {
        let mut out = CarryTick::default();
        let asked = self.asked[1];
        self.asked = [false, self.asked[0]];
        let dy = feet[1] - self.last_y;
        self.last_y = feet[1];
        if self.lifted() && asked && !held {
            // (broken free: sneak held; let go at once)
            self.state = State::Idle;
            self.free = true;
            self.fall = 0;
            self.steady = 0;
            return out;
        }
        if let State::Idle = self.state {
            // (in a chunk that has gone and falling, or already down in the hole it left; or on far land that has gone
            // from the picture, which is still under them)
            let far = self.geo.far_gone(feet[0], feet[2], t);
            let gone = self.geo.gone(feet[0], feet[2], t) || far;
            let falling = !flying && gone && (far || dy < -0.25 || feet[1] < self.geo.top() - SUNK);
            self.fall = if falling { self.fall + 1 } else { 0 };
            // (one who broke free is left alone until they stand on land that is still there)
            self.steady = if gone || flying { 0 } else { self.steady + 1 };
            if self.free && self.steady >= REARM {
                self.free = false;
            }
            if self.fall < FALLING || self.free || t >= self.geo.until() {
                return out;
            }
            self.state = State::Catch { t0: t, v: dy.clamp(-UP, 0.0) };
            self.taken += 1;
            self.fall = 0;
            // (a soft landing wherever it lets them go; the creative and spectators need none)
            out.cmds.push("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 30 4 true".into());
            out.sounds.push(("orbital:unloading.caught".into(), 0.9, 1.0));
        }
        let want = match &mut self.state {
            State::Idle => return out,
            State::Catch { t0, v } => {
                let tau = t - *t0;
                if tau >= CATCH {
                    let to = self.geo.put_down([feet[0], feet[2]]);
                    let h = feet[1].max(to[1] + DROP) + OVER;
                    let by = t + GIVE_UP + GIVE_UP_A_BLOCK * (to[0] - feet[0]).hypot(to[2] - feet[2]);
                    self.state = State::Lift { by, h, h0: h, vel: [0.0; 3], went: [feet[0], feet[2]], barred: 0, to };
                    [0.0, 0.0, 0.0]
                } else {
                    [0.0, *v * (1.0 - ease(tau / CATCH)), 0.0]
                }
            }
            State::Lift { by, h, h0, vel, went, barred, to, .. } => {
                let (lx, lz, ty) = (to[0], to[2], to[1] + DROP);
                let (dx, dz) = (lx - feet[0], lz - feet[2]);
                let rem = dx.hypot(dz);
                if (rem < 0.7 && feet[1] - ty < 1.2) || t > *by {
                    // (put down over the last chunk; or it could not get them there: let go where they are)
                    out.throw = Some([0.0, -0.08, 0.0]);
                    self.state = State::Idle;
                    self.put_down = Some(t);
                    self.steady = 0;
                    return out;
                }
                // (barred: it asked for a move across and they made less than a third of it; the height they cross at
                // is raised until the way is clear)
                let asked_h = vel[0].hypot(vel[2]);
                let made = (feet[0] - went[0]).hypot(feet[2] - went[1]);
                *barred = if asked_h > 0.5 && made < 0.33 * asked_h { *barred + 1 } else { 0 };
                if *barred >= BARRED && *h < *h0 + MOST_RAISED {
                    *h += RAISE;
                }
                // the height to be at for where they are: the crossing height, coming down over the last stretch
                let level = ty + (*h - ty) * ease(rem / DESCENT);
                let up = ((level - feet[1]) * 0.1).clamp(-UP, UP);
                // across: none until near the crossing height (so the hole's side is cleared first), then easing in,
                // and easing out onto the last chunk
                let go = if rem > DESCENT { ease(1.0 - (*h - feet[1] - 1.0) / TURN) } else { 1.0 };
                let across = (rem * 0.075 + 0.1).min(ACROSS).min(rem) * go;
                let k = if rem > 1e-6 { across / rem } else { 0.0 };
                // (its move eased from the last: never a jerk)
                for (v, want) in vel.iter_mut().zip([dx * k, up, dz * k]) {
                    *v += (want - *v).clamp(-SLEW, SLEW);
                }
                *went = [feet[0], feet[2]];
                if turn && go > 0.5 && rem > 0.05 {
                    // (yaw 0 looks along +z, 90 along -x; out from the last chunk is back along the way they come)
                    let want_yaw = dx.atan2(-dz).to_degrees();
                    let diff = (want_yaw - yaw + 540.0).rem_euclid(360.0) - 180.0;
                    out.turn = (diff * 0.07).clamp(-FACE, FACE) as f32;
                }
                *vel
            }
        };
        out.carry = Some([want[0] as f32, want[1] as f32, want[2] as f32]);
        self.asked[0] = true;
        out
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::strike::Target;

    fn geo() -> UlGeo {
        UlGeo::new(&Target { block: [8, 64, 8], point: [8.5, 65.0, 8.5] }, 37.0)
    }
    /// A strike played for a player who starts at `feet`: the game's own fall where nothing carries them (near enough),
    /// the carry's moves applied through `bar` (what the land lets through of a move from one place to another).
    fn play(v: &mut Void, g: &UlGeo, mut feet: [f64; 3], bar: &dyn Fn([f64; 3], [f64; 3]) -> [f64; 3], held: &mut dyn FnMut(&Void, f64) -> bool) -> ([f64; 3], f64, u32, f64, f64) {
        let (mut vy, mut max_step, mut carried, mut lowest, mut jerk) = (0.0f64, 0.0f64, 0u32, feet[1], 0.0f64);
        let mut last: Option<[f32; 3]> = None;
        let mut yaw = 180.0f64;
        for i in 0..(34.0 / 0.05) as u32 {
            let t = f64::from(i) * 0.05;
            if v.over(t) {
                break;
            }
            let h = held(v, t);
            let o = v.tick(t, feet, h, false, yaw, true);
            yaw += f64::from(o.turn);
            if let Some(c) = o.carry {
                carried += 1;
                vy = 0.0;
                let mut to = feet;
                for k in 0..3 {
                    max_step = max_step.max(f64::from(c[k]).abs());
                    to[k] += f64::from(c[k]);
                }
                if let Some(l) = last {
                    jerk = jerk.max((0..3).map(|k| f64::from(c[k] - l[k]).abs()).fold(0.0, f64::max));
                }
                last = Some(c);
                feet = bar(feet, to);
            } else {
                last = None;
                if g.gone(feet[0], feet[2], t) && feet[1] > -63.0 {
                    vy = (vy - 0.08) * 0.98;
                    feet[1] = (feet[1] + vy).max(-63.0);
                } else {
                    vy = 0.0;
                }
            }
            lowest = lowest.min(feet[1]);
        }
        (feet, max_step, carried, lowest, jerk)
    }
    fn open(_: [f64; 3], to: [f64; 3]) -> [f64; 3] {
        to
    }
    /// A player standing 80 blocks from the last chunk falls when their chunk goes, is caught, carried over and put down
    /// on the last chunk, never moved faster than the game takes, and never jerked.
    #[test]
    fn the_void_catches_a_fallen_player_and_puts_them_on_the_last_chunk() {
        let g = geo();
        let mut v = Void::new(g.clone(), [88.5, 65.0, 8.5]);
        let (feet, max_step, carried, lowest, jerk) = play(&mut v, &g, [88.5, 65.0, 8.5], &open, &mut |_, _| true);
        let [lx, _, lz] = g.put_down([88.5, 8.5]);
        assert!((lx - g.last()[0] - 5.5).abs() < 2.6 && (lz - g.last()[1]).abs() < 2.6, "put down at the brink on their side: {lx} {lz}");
        assert_eq!(v.taken, 1, "taken once");
        assert!(v.put_down.is_some(), "put down");
        assert!((feet[0] - lx).hypot(feet[2] - lz) < 1.5, "over the last chunk: {feet:?}");
        assert!((feet[1] - (g.top() + DROP)).abs() < 2.0, "just over its top: {}", feet[1]);
        assert!(max_step <= ACROSS + 1e-6, "never faster than {ACROSS} a tick: {max_step}");
        assert!(jerk <= SLEW.max(0.3) + 1e-6, "no jerk: its move changes by {jerk} a tick at most");
        assert!(lowest > 65.0 - 30.0, "caught within a few blocks of the fall's start: {lowest}");
        assert!(carried > 40, "carried for a while: {carried}");
    }
    /// Land standing in the way (a wall up to y 145 across it, as the game's collision would stop them): the height
    /// they cross at is raised until they clear it, and they still end on the last chunk.
    #[test]
    fn a_wall_in_the_way_is_climbed() {
        let g = geo();
        let mut v = Void::new(g.clone(), [88.5, 65.0, 8.5]);
        let wall = |from: [f64; 3], mut to: [f64; 3]| {
            if to[1] < 145.0 && to[0] < 54.0 && from[0] >= 54.0 {
                to[0] = 54.0;
            }
            to
        };
        let (feet, ..) = play(&mut v, &g, [88.5, 65.0, 8.5], &wall, &mut |_, _| true);
        let [lx, _, lz] = g.put_down([88.5, 8.5]);
        assert!(v.put_down.is_some() && (feet[0] - lx).hypot(feet[2] - lz) < 1.5, "over the last chunk: {feet:?}");
        assert!((feet[1] - (g.top() + DROP)).abs() < 2.0, "just over its top: {}", feet[1]);
    }
    /// One standing on far land, 600 blocks from the last chunk (the land under them is seen to go and never taken
    /// out): the void takes them where they stand once it has gone from the picture, and carries them all the way.
    #[test]
    fn one_standing_on_far_land_is_fetched() {
        let g = geo();
        let from = [608.5, 70.0, 8.5];
        let mut v = Void::new(g.clone(), from);
        let (feet, max_step, _, lowest, jerk) = play(&mut v, &g, from, &open, &mut |_, _| true);
        let [lx, _, lz] = g.put_down([from[0], from[2]]);
        assert_eq!(v.taken, 1, "taken once");
        assert!(v.put_down.is_some_and(|t| t < g.until()) && (feet[0] - lx).hypot(feet[2] - lz) < 1.5, "over the last chunk: {feet:?}");
        assert!(max_step <= ACROSS + 1e-6 && jerk <= SLEW.max(0.3) + 1e-6, "{max_step} {jerk}");
        assert!(lowest > g.top(), "never dropped into anything: the land is still under them: {lowest}");
    }
    /// One already down in the hole, standing on its floor (they came down a cave as its chunk went), is taken too.
    #[test]
    fn one_on_the_holes_floor_is_taken() {
        let g = geo();
        let mut v = Void::new(g.clone(), [88.5, -63.0, 8.5]);
        let (feet, ..) = play(&mut v, &g, [88.5, -63.0, 8.5], &open, &mut |_, _| true);
        let [lx, _, lz] = g.put_down([88.5, 8.5]);
        assert!(v.taken == 1 && (feet[0] - lx).hypot(feet[2] - lz) < 1.5, "taken up to the last chunk: {feet:?}");
    }
    /// A flying player is left alone, and so is one standing on land that is still there.
    #[test]
    fn the_void_leaves_the_flying_and_the_standing_alone() {
        let g = geo();
        let feet = [88.5, 65.0, 8.5];
        let mut v = Void::new(g.clone(), feet);
        for i in 0..(30.0 / 0.05) as u32 {
            let t = f64::from(i) * 0.05;
            let o = v.tick(t, [feet[0], feet[1] - 0.4 * f64::from(i % 3), feet[2]], true, true, 0.0, true);
            assert!(o.carry.is_none());
        }
        let mut w = Void::new(g, feet);
        for i in 0..(30.0 / 0.05) as u32 {
            assert!(w.tick(f64::from(i) * 0.05, feet, true, false, 0.0, true).carry.is_none());
        }
        assert_eq!(v.taken + w.taken, 0);
    }
    /// Sneak held (the game answers that the carry did not hold) lets them go, and it does not take them again as they
    /// fall on or lie at the bottom.
    #[test]
    fn breaking_free_lets_go() {
        let g = geo();
        let mut v = Void::new(g.clone(), [88.5, 65.0, 8.5]);
        let mut said = 0;
        let (feet, ..) = play(&mut v, &g, [88.5, 65.0, 8.5], &open, &mut |v, _| {
            // (the game's answer, for a few ticks once it has them: the carry did not hold)
            let held = !(v.lifted() && said < 4);
            said += u32::from(!held);
            held
        });
        assert!(said > 0);
        assert_eq!(v.taken, 1, "not taken again as they fall on");
        assert!(feet[1] < 0.0, "they fell: {}", feet[1]);
    }
}
