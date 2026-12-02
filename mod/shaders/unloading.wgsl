// Orbital Laser's post pass for the Unloading (laser 24). The mod builds it from shaders/strike.wgsl up to its fs_main
// less the other lasers' own functions, then this file, and sets it for an unloading strike only. Validate with
// tools/check-shader.sh.
//
// The world stops being a world. First it is scanned (0 to UL_SCAN): a front leaves the middle of the target's chunk
// and runs out over the land, block by block, slowly and then faster and faster, the land behind it drawn for a moment
// as data (its block grid, its heights, a tag a chunk) and every chunk's border left lit; it reaches the horizon at
// UL_SCAN, and what it found is then taken apart: the chunks switch off in grid squares from the horizon inward, each
// losing its textures first (flat block colours, then the missing texture's checker), the sky goes the same way in
// tiles overhead, and behind both is the void (unloading_void.wgsl: the chunk grid carried on for ever, other worlds,
// and a sign hanging in it, "Unloading terrain" and a bar draining). One chunk is left: the target's. Then the world
// loads back (from UL_RELOAD, over UL_RELOAD_LEN): the fall played backwards, as a wave from the middle outward
// (`ul_back`). A plate of the sky does nothing until the wave is all but on it; then it comes up out of the depths it
// fell into, past the land's height and up to its place, tumbling the other way, in about a second, fast at first,
// and stops hard in its seat, the tile flashing as it locks. The four over the middle come first and lock before the
// next set off; then ring after ring outward, quickening to the horizon, the land under each rising into its place
// just behind its sky. Once the last of it has seated the scan is answered (the finale, from UL_FIN): the horizon
// lights, the sign shows once more through the sky ("Terrain loaded"), and one wave comes back in from the horizon
// over the land and the sky, a wall of the lattice between its two fronts, slowing as it comes, pouring down the
// sides of the hole, closing on the aimed block into a post of light; what it has passed is left dim and cold, the
// land and the sky over it, standing by. And from that post, at once, the world is switched on (the boot, from
// UL_SWP): a front runs back out over the land to the horizon in two seconds, slowly and then faster and faster, a
// curtain of light standing on it from the land to the sky's plane, white-hot at its foot where it hugs the land's
// every rise and fall (over the hole it hangs where the land was, and its light pours down the hole's sides a layer
// at a time and out over its floor). What it reaches is, for a moment, a drawing of itself in light: every chunk its
// blocks' outlines in the sign's own green, the sky's tiles dark behind their outlines, and on every chunk a pillar
// of light from the land to the sky (over the hole, from its floor), hundreds of them standing at once in a ring
// that runs outward. Then each chunk's textures slam back at their full brightness, its pillar lets go of the land
// and is drawn up into the sky, and behind the ring is the plain world for good.
//
// Everything is worked out from the depth: a pixel's point in the world says which chunk it is in, and `ul_when` when
// that chunk goes and comes back, the same schedule strike/unloading.rs takes the real chunks out by (terrain on: the
// chunks within UL_RC of the target are really deleted as the pass switches them off, so their neighbours' sides stand
// bare and what stood on them falls; those never come back). Keep the UL_* constants and ul_h, ul_tile and ul_when in
// step with strike/unloading.rs (`ul_pass_in_step`).
//
// The table (mod_data from word 0, strike/unloading.rs's ul_table): word 0 UL_MAGIC once it is in; 1 the dirt block's
// layer in the game's block sprites (0xFFFFFFFF none); 2: 1 when the terrain is on (the real chunks are really
// deleted and stay gone); 3-15 the anchor, the mod's every tick (unloading_void.wgsl's ULA_*: where the player is,
// eased, for the sky's plates to keep clear of); from UL_LAND (16) the falling land's own table
// (strike/ul_land.rs, read by unloading_fall.wgsl).
@group(0) @binding(8) var block_sprites: texture_2d_array<f32>;
@group(0) @binding(9) var block_sampler: sampler;

const UL_MAGIC: u32 = 0x554E4C44u;
// The clock: the scan out from the target (to UL_SCAN, when it reaches the horizon and sets the unloading off), the
// sweep in from past the horizon, the far land (seen only: UL_DF chunks out to UL_RC), the real chunks
// (UL_RC in to the last), the last chunk alone, the world loading back.
const UL_SCAN: f32 = 3.2;
const UL_SWEEP0: f32 = 3.5;
const UL_FAR0: f32 = 4.1;
const UL_T0: f32 = 9.2;
const UL_T1: f32 = 27.2;
const UL_RELOAD: f32 = 32.2;
const UL_RELOAD_LEN: f32 = 4.55;
const UL_LEN: f32 = 46.3;
// How the world comes back: a wave from the middle outward (`ul_back`: when what is so many chunks out is back in its
// place). The sky's tiles over the middle (those within UL_BACK_MID chunks: the four over the last chunk's corner)
// are back first, from UL_BACK0 after UL_RELOAD; nothing further out for UL_BACK_GAP more (it only sets off as those
// lock); then ring after ring outward over UL_BACK_RUN, a clear step apart near the middle and quickening all the
// way, half of that time gone by UL_BACK_D chunks out and the furthest by the reload's end: seen from under it, it
// crosses the sky at an even pace from overhead to the horizon. The land under each is back UL_BACK_LAND after its
// sky (the fall played backwards: the land went first).
const UL_BACK0: f32 = 0.95;
const UL_BACK_MID: f32 = 2.3;
const UL_BACK_GAP: f32 = 0.45;
const UL_BACK_D: f32 = 22.0;
const UL_BACK_LAND: f32 = 0.12;
const UL_BACK_RUN: f32 = UL_RELOAD_LEN - 0.1 - UL_BACK0 - UL_BACK_GAP;
// The finale: the horizon lights from UL_FIN (as the last far land seats), the wave leaves it (UL_FIN_R blocks out) at
// UL_FIN_GO and is at the aimed block UL_FIN_RUN later (UL_FIN_SEAT): UL_FIN_A * (exp(UL_FIN_K * (1 - u)) - 1) blocks
// out, u running 0 to 1 (UL_FIN_A is UL_FIN_R / (exp(UL_FIN_K) - 1)): the scan turned round, fast far off and slowing
// all the way in. What lies under the target's ground (the hole's sides and floor) it runs down at UL_FIN_DOWN blocks
// a second. Nothing of it is left by UL_FIN_OUT.
const UL_FIN: f32 = 36.75;
const UL_FIN_GO: f32 = 37.05;
const UL_FIN_RUN: f32 = 2.6;
const UL_FIN_R: f32 = 1200.0;
const UL_FIN_K: f32 = 4.0;
const UL_FIN_A: f32 = 22.3889;
const UL_FIN_DOWN: f32 = 240.0;
const UL_FIN_SEAT: f32 = UL_FIN_GO + UL_FIN_RUN;
const UL_FIN_OUT: f32 = UL_FIN_SEAT + 1.3;
// The boot, the last thing: the world switched on. Its front leaves the aimed block at UL_SWP, as the wave seats, and
// is UL_SWP_A * (exp(UL_SWP_K * s) - 1) blocks out s seconds later (112 blocks a second at first: 81 blocks at 0.5 s,
// 244 at 1, 573 at 1.5, 1,236 at 2), nothing waiting longer than UL_SWP_RUN for it; what lies under the target's ground
// round the middle (the hole) it pours down at UL_SWP_DOWN blocks a second, a layer of four blocks at a time down a
// side, and never longer than UL_SWP_POUR. On the front stands a curtain of light from the land to the sky's plane.
// A chunk the front has reached is a drawing of itself in light (its blocks' outlines, its border) and a pillar of
// light stands on it up to the sky; UL_SWP_HOLD later (and up to 0.25 more, each its own) its textures are back, and
// its pillar lets go of the land and is gone up into the sky UL_SWP_LIFT after that. All of it is in UL_OK_COL: the
// sign's bar's green, the colour of what is sound (the scan's is blue, the borders' yellow, the missing texture's
// magenta). Nothing is left of any of it by UL_SWP_END.
const UL_SWP: f32 = UL_FIN_SEAT + 0.1;
const UL_SWP_A: f32 = 80.0;
const UL_SWP_K: f32 = 1.4;
const UL_SWP_RUN: f32 = 2.05;
const UL_SWP_DOWN: f32 = 260.0;
const UL_SWP_POUR: f32 = 0.6;
const UL_SWP_HOLD: f32 = 0.4;
const UL_SWP_LIFT: f32 = 0.55;
const UL_SWP_END: f32 = UL_SWP_RUN + UL_SWP_HOLD + UL_SWP_LIFT + 0.3;
// (nothing of it is drawn further out than UL_SWP_FAR: it thins away from 900 blocks; and how far what the finale's
// wave has passed is dimmed until the boot switches it on)
const UL_SWP_FAR: f32 = 1280.0;
const UL_STANDBY: f32 = 0.8;
const UL_OK_COL: vec3<f32> = vec3<f32>(0.46, 1.0, 0.64);
// Chunks: the real zone's radius, the horizon's, how ragged the real zone's rim is, the front's easing.
const UL_RC: f32 = 11.0;
const UL_DF: f32 = 70.0;
const UL_RAG: f32 = 1.8;
const UL_P: f32 = 1.3;
// A chunk's last moments: its border lines, its textures gone flat, the missing texture, then nothing.
const UL_PRE_LINES: f32 = 1.4;
const UL_PRE_FLAT: f32 = 0.9;
const UL_PRE_CHECK: f32 = 0.45;
// The scan: its front leaves the aimed block (`ul_aim`) at UL_SCAN_T0 (a charge at the target until then) and is
// UL_SCAN_A * (exp(UL_SCAN_K * u) - 1) blocks out, u running 0 to 1 from UL_SCAN_T0 to UL_SCAN: some 14 blocks a
// second at first, UL_SCAN_R out at UL_SCAN (UL_SCAN_A is UL_SCAN_R / (exp(UL_SCAN_K) - 1)), and from there on
// UL_SCAN_FAST blocks a second, so everything in sight is scanned before the first of it goes at UL_SWEEP0.
const UL_SCAN_T0: f32 = 0.3;
const UL_SCAN_R: f32 = 1200.0;
const UL_SCAN_K: f32 = 5.0;
const UL_SCAN_A: f32 = 8.1404;
const UL_SCAN_FAST: f32 = 6400.0;
// The scan's own colour (the void's lattice, brighter) and the chunk borders'.
const UL_SCAN_COL: vec3<f32> = vec3<f32>(0.56, 0.80, 1.0);
const UL_GRID_COL: vec3<f32> = vec3<f32>(1.0, 0.92, 0.2);
// The sky's tiles lie on a plane this high over the target's ground.
const UL_SKY_H: f32 = 240.0;
// The game's cloud layer (its clouds are in the depth): what lies in it goes with the sky's tiles, not with the land's chunks.
const UL_CLOUD_Y: f32 = 194.0;

// ==== [ul shared] ====================================================================================================
// What unloading_void.wgsl (the void behind the world, the sky's falling plates) and unloading_fall.wgsl (the land
// that has let go and is falling) read: everything from here to `[ul stages]`. They are joined in at that line
// (mod/build.rs), and each is reached only through its own functions: `ulv_void`, `ulv_plates`, `ulf_fall`.

// Something in front of what the pixel shows: its colour, how far along the ray it is (blocks), and how much of it
// shows (0: nothing met; 1: solid; between: fading away). A miss is `UlHit(vec3(0), 1.0e9, 0.0)`.
struct UlHit {
    col: vec3<f32>,
    d: f32,
    a: f32,
}
// How a chunk (or a plate of the sky) falls once it has let go, `s` seconds ago: it gives for UL_GIVE, then drops under
// UL_G blocks a second squared; it is drawn for UL_FALL seconds, by when it is far down in the abyss. The same in
// strike/unloading.rs (`ul_drop`).
const UL_GIVE: f32 = 0.15;
const UL_G: f32 = 17.0;
const UL_FALL: f32 = 5.6;
fn ul_drop(s: f32) -> f32 {
    let u = max(s - UL_GIVE, 0.0);
    return 0.5 * UL_G * u * u;
}
// The camera in the world, the last chunk's index, and the middle of the last chunk on the target's ground.
// Where the camera is from the last chunk's low corner (y as it is in the world). The difference is taken first and
// the camera's rest added after, so it is exact however far from the world's origin the strike is; the camera's place
// in the world as one f32 is not (half a block's steps five million blocks out: everything of the pass anchored to the
// world then jumped as the camera moved).
fn ul_lcam() -> vec3<f32> {
    let cc = ul_cc();
    return (frame.camera_position.xyz - vec3<f32>(f32(cc.x) * 16.0, 0.0, f32(cc.y) * 16.0)) + camera_rest();
}
fn ul_cc() -> vec2<i32> {
    return vec2<i32>(floor(anchor_xz() / 16.0));
}
fn ul_mid() -> vec3<f32> {
    let c = vec2<f32>(ul_cc()) * 16.0 + 8.0;
    return vec3<f32>(c.x, block_y() + 1.0, c.y);
}
// The middle of the block aimed at, from the last chunk's low corner: where the scan leaves from and the finale's
// wave closes on.
fn ul_aim() -> vec2<f32> {
    return floor(anchor_xz() - vec2<f32>(ul_cc()) * 16.0) + 0.5;
}
fn ul_ready() -> bool {
    return arrayLength(&mod_data) > 1u && mod_data[0] == UL_MAGIC;
}
// A number in 0..1 for tile (i, j) of the strike's seed (strike/unloading.rs's ul_h).
fn ul_h(i: i32, j: i32, salt: u32) -> f32 {
    let s = u32(max(seed_v(), 0.0) + 0.5);
    let x = pcg(bitcast<u32>(i) ^ pcg(bitcast<u32>(j) ^ pcg(s ^ (salt * 0x9E3779B9u))));
    return f32(x >> 8u) / 16777216.0;
}
// The tile chunk `c` (from the target's) goes in: far off the chunks go in bigger squares, 2, 4 and 8 chunks a side.
struct UlTile {
    lvl: i32,
    q: vec2<i32>,
    d: f32,
}
fn ul_tile(c: vec2<i32>, least: i32) -> UlTile {
    var o: UlTile;
    for (var l = 3; l >= 1; l = l - 1) {
        let q = vec2<i32>(c.x >> u32(l), c.y >> u32(l));
        let side = f32(1 << u32(l));
        let d = length((vec2<f32>(q) + 0.5) * side - 0.5);
        let least_d = select(select(50.0, 26.0, l == 2), 14.0, l == 1);
        if (d >= least_d || l == least) {
            o.lvl = l;
            o.q = q;
            o.d = d;
            return o;
        }
    }
    o.lvl = 0;
    o.q = c;
    o.d = length(vec2<f32>(c));
    return o;
}
// When a chunk goes (`out`) and when it is back (`back`), strike seconds.
struct UlWhen {
    out: f32,
    back: f32,
}
// When what is `d` chunks out is back (the sky's tile there; its own lateness aside), and the same turned round: how
// far out it is all back at `tt` (0: none of it yet; 1e6: all of it).
fn ul_back(d: f32) -> f32 {
    return UL_RELOAD + UL_BACK0 + select(0.0, UL_BACK_GAP, d > UL_BACK_MID) + UL_BACK_RUN * d / (d + UL_BACK_D);
}
fn ul_back_d(tt: f32) -> f32 {
    return ul_wave_d(tt - UL_RELOAD - UL_BACK0, UL_BACK_RUN);
}
// (a front of that shape turned round: how far out it is `x` seconds after it left the middle, `run` its seconds from
// the middle to the furthest; it waits at UL_BACK_MID for UL_BACK_GAP)
fn ul_wave_d(x_in: f32, run: f32) -> f32 {
    let x0 = run * UL_BACK_MID / (UL_BACK_MID + UL_BACK_D);
    var x = x_in;
    if (x > x0) {
        x = max(x - UL_BACK_GAP, x0);
    }
    if (x <= 0.0) {
        return 0.0;
    }
    let u = x / run;
    return UL_BACK_D * u / max(1.0 - u, 1.0e-6);
}
fn ul_far(dd: f32, h: f32) -> UlWhen {
    var w: UlWhen;
    let u = log(max(dd, UL_RC) / UL_RC) / log(UL_DF / UL_RC);
    if (u <= 1.0) {
        w.out = UL_T0 - (UL_T0 - UL_FAR0) * u + 0.5 * (h - 0.5) * (1.0 - 0.5 * u);
    } else {
        let k = saturate((dd - UL_DF) / 100.0);
        w.out = UL_FAR0 - (UL_FAR0 - UL_SWEEP0) * k + 0.15 * (h - 0.5);
    }
    w.back = ul_back(dd) + UL_BACK_LAND + 0.15 * (h - 0.5);
    return w;
}
fn ul_when(c: vec2<i32>) -> UlWhen {
    var w: UlWhen;
    if (c.x == 0 && c.y == 0) {
        w.out = 1.0e9;
        w.back = 0.0;
        return w;
    }
    let tl = ul_tile(c, 0);
    let h = ul_h(tl.q.x, tl.q.y, u32(tl.lvl) * 16u + 2u);
    var dd = tl.d;
    if (tl.lvl == 0) {
        dd = dd + UL_RAG * (ul_h(c.x, c.y, 1u) - 0.5);
    }
    if (tl.lvl > 0 || dd > UL_RC) {
        return ul_far(dd, h);
    }
    // (the eight round the last: one at a time, in an order of the seed's)
    if (max(abs(c.x), abs(c.y)) == 1) {
        let a = atan2(f32(c.y), f32(c.x));
        let k = (i32(round(a / 0.7853982)) + 8) % 8;
        let rank = (k * 3 + i32(u32(max(seed_v(), 0.0) + 0.5) % 8u)) % 8;
        w.out = UL_T1 - 2.4 + 0.3 * f32(rank);
    } else {
        let u = 1.0 - pow(max(dd, 0.0) / UL_RC, 1.0 / UL_P);
        var t = UL_T0 + (UL_T1 - UL_T0) * u + 1.2 * (h - 0.5);
        if (ul_h(c.x, c.y, 3u) < 0.05) {
            t = t + 1.5 + 2.5 * ul_h(c.x, c.y, 4u);
        }
        w.out = clamp(t, UL_T0 - 0.6, UL_T1 - 2.8);
    }
    w.back = ul_back(max(dd, 0.0)) + UL_BACK_LAND;
    return w;
}
// Whether chunk `c` is one of the real ones (those `ul_when` takes one by one, within UL_RC of the last and ragged at
// the rim: with the terrain on, the hole).
fn ul_real(c: vec2<i32>) -> bool {
    let l = length(vec2<f32>(c));
    if (l > UL_RC + UL_RAG || (c.x == 0 && c.y == 0)) {
        return false;
    }
    return l + UL_RAG * (ul_h(c.x, c.y, 1u) - 0.5) <= UL_RC;
}
// The sky's tile over chunk `c`: the same front, a little behind the land's, every tile gone by UL_T1.
fn ul_sky_when(c: vec2<i32>) -> UlWhen {
    return ul_sky_tile_when(ul_tile(c, 1));
}
// (the same, of the tile itself: `ul_tile(c, 1)`)
fn ul_sky_tile_when(tl: UlTile) -> UlWhen {
    let h = ul_h(tl.q.x, tl.q.y, u32(tl.lvl) * 16u + 7u);
    var w: UlWhen;
    if (tl.d > UL_RC) {
        w = ul_far(tl.d, h);
        w.out = w.out + 0.35;
    } else {
        let u = 1.0 - pow(tl.d / UL_RC, 1.0 / UL_P);
        w.out = min(UL_T0 + 0.35 + (UL_T1 - 0.9 - UL_T0) * u + 0.8 * (h - 0.5), UL_T1 - 0.4);
    }
    w.back = ul_sky_back(tl.d, h);
    return w;
}
// When the sky's tile `d` chunks out is back in its place as the world loads back (`h` its own number, 0 to 1): the
// sky is put back from the middle outward, a wave that quickens as it goes and has reached the furthest of it by
// the reload's end (`ul_back`). Each tile's plate sets off about a second before, and not until then:
// unloading_void.wgsl.
fn ul_sky_back(d: f32, h: f32) -> f32 {
    return ul_back(d) + 0.12 * (h - 0.5);
}
// How far out (blocks from the middle of the last chunk) the scan's front is at strike second `t` (under 0: it has not
// left), and when it passes a point `r` blocks out.
fn ul_scan_r(t: f32) -> f32 {
    let u = (t - UL_SCAN_T0) / (UL_SCAN - UL_SCAN_T0);
    if (u <= 0.0) {
        return -1.0;
    }
    return UL_SCAN_A * (exp(UL_SCAN_K * min(u, 1.0)) - 1.0) + max(t - UL_SCAN, 0.0) * UL_SCAN_FAST;
}
fn ul_scan_at(r: f32) -> f32 {
    let tp = UL_SCAN_T0 + (UL_SCAN - UL_SCAN_T0) * log(1.0 + min(r, UL_SCAN_R) / UL_SCAN_A) / UL_SCAN_K;
    return min(tp + max(r - UL_SCAN_R, 0.0) / UL_SCAN_FAST, UL_SWEEP0 - 0.05);
}
// The finale's wave: how far out (blocks from the aimed block) its front is at strike second `t`, when it passes a
// point `r` blocks out, and how fast it is going there (blocks a second).
fn ul_fin_r(t: f32) -> f32 {
    let u = (t - UL_FIN_GO) / UL_FIN_RUN;
    if (u <= 0.0) {
        return UL_FIN_R + (UL_FIN_GO - t) * UL_SCAN_FAST;
    }
    return UL_FIN_A * (exp(UL_FIN_K * (1.0 - min(u, 1.0))) - 1.0);
}
fn ul_fin_at(r: f32) -> f32 {
    let tp = UL_FIN_GO + UL_FIN_RUN * (1.0 - log(1.0 + min(r, UL_FIN_R) / UL_FIN_A) / UL_FIN_K);
    return max(tp - max(r - UL_FIN_R, 0.0) / UL_SCAN_FAST, UL_FIN + 0.02);
}
fn ul_fin_v(r: f32) -> f32 {
    return select(UL_SCAN_FAST, (UL_FIN_K / UL_FIN_RUN) * (r + UL_FIN_A), r < UL_FIN_R);
}
// The boot: how long after UL_SWP its front passes a point `r` blocks out, and how fast it is going there.
fn ul_swp_at(r: f32) -> f32 {
    return min(log(1.0 + r / UL_SWP_A) / UL_SWP_K, UL_SWP_RUN);
}
fn ul_swp_v(r: f32) -> f32 {
    return UL_SWP_K * (r + UL_SWP_A);
}
// How far out the boot's front is `s` seconds after UL_SWP (`ul_swp_at` turned round).
fn ul_swp_r(s: f32) -> f32 {
    return UL_SWP_A * (exp(UL_SWP_K * max(s, 0.0)) - 1.0);
}
// What a chunk is at strike second `t`: 0 as the game draws it, 1 its border lines, 2 its textures flat, 3 the missing
// texture, 4 gone.
fn ul_stage(w: UlWhen, t: f32) -> i32 {
    if (t >= w.back) {
        let r = t - w.back;
        return select(select(0, 2, r < 0.2), 3, r < 0.1);
    }
    let s = t - w.out;
    return select(select(select(select(0, 1, s >= -UL_PRE_LINES), 2, s >= -UL_PRE_FLAT), 3, s >= -UL_PRE_CHECK), 4, s >= 0.0);
}

// ---- the sign's text (unloading_void.wgsl draws it, hanging in the void) --------------------------------------------
// The pixel font: a glyph's rows 0-3 and 4-7 (five bits a row, the left the highest) and its width.
const UL_GLYPHS: array<vec3<u32>, 14> = array<vec3<u32>, 14>(vec3<u32>(575025u, 14897u, 5u), vec3<u32>(541200u, 32272u, 5u), vec3<u32>(841728u, 17969u, 5u), vec3<u32>(541200u, 8720u, 2u), vec3<u32>(571392u, 14897u, 5u), vec3<u32>(47104u, 15919u, 5u), vec3<u32>(635937u, 15921u, 5u), vec3<u32>(540688u, 16912u, 1u), vec3<u32>(572416u, 984561u, 5u), vec3<u32>(291080u, 4360u, 3u), vec3<u32>(571392u, 14879u, 5u), vec3<u32>(841728u, 16912u, 5u), vec3<u32>(0u, 0u, 3u), vec3<u32>(135327u, 4228u, 5u));
// "Unloading terrain" (86 wide)
const UL_TXT_OUT: array<u32, 17> = array<u32, 17>(0u, 2u, 3u, 4u, 5u, 6u, 7u, 2u, 8u, 12u, 9u, 10u, 11u, 11u, 5u, 7u, 2u);
// "Loading terrain" (77 wide)
const UL_TXT_IN: array<u32, 15> = array<u32, 15>(1u, 4u, 5u, 6u, 7u, 2u, 8u, 12u, 9u, 10u, 11u, 11u, 5u, 7u, 2u);
// "Terrain loaded" (74 wide)
const UL_TXT_END: array<u32, 14> = array<u32, 14>(13u, 10u, 11u, 11u, 5u, 7u, 2u, 12u, 3u, 4u, 5u, 6u, 10u, 6u);
// Whether the text has a pixel at `g` (font pixels from its top left): `which` 0 as the world goes, 1 as it loads
// back, 2 once it is back.
fn ul_text(g: vec2<i32>, which: i32) -> bool {
    if (g.y < 0 || g.y > 7 || g.x < 0 || g.x > 90) {
        return false;
    }
    var x = 0;
    let n = select(select(17u, 15u, which == 1), 14u, which == 2);
    for (var i = 0u; i < n; i = i + 1u) {
        var k = 0u;
        if (which == 2) {
            k = UL_TXT_END[i];
        } else if (which == 1) {
            k = UL_TXT_IN[i];
        } else {
            k = UL_TXT_OUT[i];
        }
        let gl = UL_GLYPHS[k];
        let wd = i32(gl.z);
        if (g.x >= x && g.x < x + wd) {
            let rows = select(gl.y, gl.x, g.y < 4);
            let bit = u32(5 * (g.y % 4) + (4 - (g.x - x)));
            return ((rows >> bit) & 1u) == 1u;
        }
        x = x + wd + 1;
    }
    return false;
}
// The missing texture, in cells of `cell` blocks over the two axes of `p` across the face (its normal `n`).
fn ul_missing(p: vec3<f32>, n: vec3<f32>, cell: f32) -> vec3<f32> {
    let a = abs(n);
    var q = p.xz;
    if (a.x > a.y && a.x > a.z) {
        q = p.zy;
    } else if (a.z > a.y) {
        q = p.xy;
    }
    let k = vec2<i32>(floor(q / cell));
    return select(vec3<f32>(0.0), vec3<f32>(0.97, 0.0, 0.86), ((k.x + k.y) & 1) == 0);
}
// The land seen through a hole: through the clear texels of a cut-out block (leaves) a pixel shows what is behind it, a
// block or more further off, one pixel this and the next that; what is drawn by where each pixel's own land lies is
// then a noise that boils as the eye moves. A pixel (`uv`, its depth `depth`, its land `dist` blocks off) that lies
// further off than the pixels on both sides of it, one or two away, across or up and down, is one seen through such a
// hole: how far off the face in front of it lies there (half way between those two), as a part of how far off its
// own land does. 1: no hole.
fn ul_hole(uv: vec2<f32>, depth: f32, dist: f32) -> f32 {
    let l0 = linear_depth(depth);
    var lf = l0;
    for (var k = 1; k <= 2; k = k + 1) {
        for (var ax = 0; ax < 2; ax = ax + 1) {
            let off = select(vec2<f32>(0.0, f32(k)), vec2<f32>(f32(k), 0.0), ax == 0) * frame.resolution.zw;
            let da = depth_at(uv + off);
            let db = depth_at(uv - off);
            if (lf == l0 && !is_sky(da) && !is_sky(db)) {
                let la = linear_depth(da);
                let lb = linear_depth(db);
                if (l0 - max(la, lb) > 0.3 + 0.004 * dist) {
                    lf = 0.5 * (la + lb);
                }
            }
        }
    }
    return lf / l0;
}
// The face of a whole block a point `p` (blocks, from the last chunk's low corner; `dist` blocks from the eye) lies on:
// the axis along which it is at a whole number, as every face of a whole block is; `n` if it is at none (a plant, a
// slab, snow lying). The point must be a pixel's own (the depth at its middle), which is exact; one put together
// from another place on the picture and the nearest pixel's depth is off its face by a part of a block.
fn ul_face_of(p: vec3<f32>, dist: f32, n: vec3<f32>) -> vec3<f32> {
    let whole = abs(fract(p + 0.5) - 0.5);
    let least = min(whole.x, min(whole.y, whole.z));
    if (least >= 0.004 + 0.00003 * dist) {
        return n;
    }
    return vec3<f32>(f32(whole.x <= least), f32(whole.x > least && whole.y <= least), f32(whole.x > least && whole.y > least));
}

// ==== [ul stages] ====================================================================================================
// How much of a pixel a line covers: the pixel's middle `e` blocks from the line's, the line `hw` blocks to each side,
// the pixel `fw` blocks across.
fn ul_cov(e: f32, hw: f32, fw: f32) -> f32 {
    return saturate((hw - e) / fw + 0.5);
}
// The finale's wall: between the wave's front on the land and its front on the sky stands a round wall of the lattice
// (a post where it crosses a chunk's border, a rule every sixteen blocks up), faint far out and gathering as it closes;
// over the hole it hangs, thinning downward. As it closes on the aimed block it is a column, then a post of light from
// the ground to the sky's plane, which goes out from its foot upward. `lcam` the camera and `aim` the aimed block from
// the last chunk's low corner; how much of the pixel it lights.
fn ul_fin_wall(lcam: vec3<f32>, aim: vec2<f32>, dir: vec3<f32>, reach: f32, pa: f32, t: f32) -> f32 {
    let te = t - UL_FIN_SEAT;
    if (t < UL_FIN_GO - 0.25 || te > 0.7) {
        return 0.0;
    }
    let rr = ul_fin_r(t);
    let gy = block_y() + 1.0;
    let o = lcam.xz - aim;
    let m2 = max(dot(dir.xz, dir.xz), 1.0e-6);
    let b = dot(o, dir.xz);
    let s0 = -b / m2;
    let e2 = max(dot(o, o) - b * b / m2, 0.0);
    // (never thinner than a pixel and a half: thinner than that it is as bright as it is wide)
    let fw0 = max(s0, 1.0) * pa;
    let rw = max(rr, max(0.3, 1.1 * fw0));
    let disc = rw * rw - e2;
    let gather = clamp(0.1 * pow(150.0 / max(rr, 1.0), 0.6), 0.1, 0.55) * smoothstep(UL_FIN_GO - 0.25, UL_FIN_GO + 0.1, t);
    var a = 0.0;
    // (the light it gathers shows round it as it closes: a soft glow about the post, widest and brightest as it seats)
    if (rr < 60.0 && s0 > 0.0 && s0 < reach) {
        let y = (lcam.y + dir.y * s0 - gy) / UL_SKY_H;
        if (y > -0.05 && y < 1.0) {
            let wide = 3.5 + 0.02 * s0 + 0.5 * rr;
            let k = (1.0 - smoothstep(12.0, 60.0, rr)) * (1.0 - smoothstep(0.1, 0.55, te - 0.25 * saturate(y)));
            a = (0.45 + 0.25 * exp(-abs(te) / 0.15)) * k * exp(-sqrt(e2) / wide) * smoothstep(-0.05, 0.02, y) * (1.0 - smoothstep(0.75, 1.0, y));
        }
    }
    if (disc <= 0.0) {
        return a;
    }
    let h = sqrt(disc / m2);
    for (var k = 0; k < 2; k = k + 1) {
        let s = s0 + select(h, -h, k == 0);
        if (s <= 0.05 || s >= reach) {
            continue;
        }
        let p = lcam + dir * s;
        let up = (p.y - gy) / UL_SKY_H;
        let under = 1.0 - smoothstep(0.0, 56.0, gy - p.y);
        if (up > 1.0 || under <= 0.0) {
            continue;
        }
        // (once it has closed, the post goes out from its foot upward, as the boot leaves it)
        let post = 1.0 - smoothstep(0.0, 0.3, te - 0.1 - 0.25 * saturate(up));
        let fw = s * pa;
        let n = (o + dir.xz * s) / rw;
        let limb = 1.0 / max(abs(dot(dir.xz, n)), 0.3);
        let fwl = fw * limb;
        let gx = abs(p.x - 16.0 * round(p.x / 16.0)) / max(abs(n.y), 0.05);
        let gz = abs(p.z - 16.0 * round(p.z / 16.0)) / max(abs(n.x), 0.05);
        let posts = ul_cov(min(gx, gz), max(0.3, 0.8 * fwl), fwl) * (1.0 - smoothstep(3.0, 8.0, fwl));
        let gv = abs(p.y - 16.0 * round(p.y / 16.0));
        let rules = ul_cov(gv, max(0.25, 0.8 * fw), fw) * (1.0 - smoothstep(3.0, 8.0, fw));
        // (its lines stand out of it while it is wide; as it gathers it is all light)
        let pat = mix(0.34 + 0.66 * max(posts, 0.7 * rules), 1.0, 0.6 * smoothstep(0.2, 0.55, gather));
        a = a + (1.0 - a) * saturate(gather * min(limb, 2.2) * pat) * under * post;
    }
    return a;
}
// The boot's curtain: where its front is, a wall of light stands from the land to the sky's plane, all the way round:
// brightest at its foot, where it hugs the land's every rise and fall (a band `ul_wall_h` high, higher the further
// out: how high over the land a point of it is, is read off the picture, stepping down from the point to where the
// land's own depth is met), thinning upward and gathering again where it meets the sky; a post in it where it crosses
// a chunk's border and a rule every sixteen blocks up, as the void's lattice has. `lcam` the camera and `aim` the
// aimed block from the last chunk's low corner; x how much of the pixel it lights, y how white.
fn ul_wall_h(rr: f32) -> f32 {
    return 5.0 + 0.03 * rr;
}
fn ul_swp_wall(lcam: vec3<f32>, aim: vec2<f32>, dir: vec3<f32>, reach: f32, pa: f32, sw: f32) -> vec2<f32> {
    if (sw <= 0.0 || sw >= UL_SWP_RUN) {
        return vec2<f32>(0.0);
    }
    let rr = ul_swp_r(sw);
    let hh = ul_wall_h(rr);
    let o = lcam.xz - aim;
    let m2 = max(dot(dir.xz, dir.xz), 1.0e-6);
    let b = dot(o, dir.xz);
    let disc = rr * rr - max(dot(o, o) - b * b / m2, 0.0);
    if (disc <= 0.0) {
        return vec2<f32>(0.0);
    }
    let h = sqrt(disc / m2);
    let gy = block_y() + 1.0;
    let holes = mod_data[2] == 1u;
    // (it is there from the first frame, bolder the further out it has run (it is smaller in the picture then), and
    // thins away as it runs out past where the land is drawn)
    let there = smoothstep(0.0, 0.04, sw) * (1.0 - smoothstep(900.0, UL_SWP_FAR, rr)) * (0.55 + 0.45 * smoothstep(60.0, 500.0, rr));
    var a = 0.0;
    var wh = 0.0;
    let zero = i32(frame.resolution.x < 0.0);
    for (var k = 0; k < 2 + zero; k = k + 1) {
        let s = -b / m2 + select(h, -h, k == 0);
        if (s <= 0.3 || s >= reach) {
            continue;
        }
        let p = dir * s;
        let pw = lcam + p;
        let hb = pw.y - gy;
        if (hb < -60.0 || hb > UL_SKY_H) {
            continue;
        }
        let fw = s * pa;
        let n = (o + dir.xz * s) / rr;
        let limb = min(1.0 / max(abs(dot(dir.xz, n)), 0.3), 2.2);
        // (a post where it crosses a chunk's border, a rule every sixteen blocks up)
        let gx = abs(pw.x - 16.0 * round(pw.x / 16.0)) / max(abs(n.y), 0.05);
        let gz = abs(pw.z - 16.0 * round(pw.z / 16.0)) / max(abs(n.x), 0.05);
        let fwl = fw * limb;
        let post = ul_cov(min(gx, gz), max(0.22, 0.8 * fwl), fwl) * (1.0 - smoothstep(2.5, 7.0, fwl));
        let gv = abs(pw.y - 16.0 * round(pw.y / 16.0));
        let rules = ul_cov(gv, max(0.2, 0.8 * fw), fw) * (1.0 - smoothstep(2.5, 7.0, fw));
        // how far down from the point the land is: in fifths of the foot's height, then twice halved. Over the hole
        // (the terrain on: the real chunks are gone) it stands in the air where the land was, at the target's ground
        var lo = 0.0;
        var hi = -1.0;
        var steps = 5 + zero;
        var body = 1.0;
        if (holes && ul_real(vec2<i32>(floor(pw.xz / 16.0)))) {
            steps = 0;
            lo = hb;
            hi = select(-1.0, lo, lo >= 0.0 && lo < hh);
            if (lo < 0.0) {
                // (and under it there a veil of its light hangs down into the hole, thinning, its posts with it)
                let g = saturate(0.3 * limb * exp(lo / 14.0) + 0.5 * post * exp(lo / 22.0)) * there * smoothstep(-60.0, -44.0, lo);
                a = a + (1.0 - a) * g;
                body = 0.0;
            }
        }
        for (var j = 1; j <= steps; j = j + 1) {
            let aj = hh * f32(j) * 0.2;
            let clip = frame.projection * frame.view * vec4<f32>(p.x, p.y - aj, p.z, 1.0);
            let uv = vec2<f32>(clip.x / clip.w * 0.5 + 0.5, 0.5 - clip.y / clip.w * 0.5);
            if (clip.w <= 0.0 || any(uv < vec2<f32>(0.0)) || any(uv > vec2<f32>(1.0))) {
                break;
            }
            if (linear_depth(depth_at(uv)) <= clip.w + 0.25 + 0.002 * clip.w) {
                hi = aj;
                break;
            }
            lo = aj;
        }
        // (the curtain itself: its light thick near the land and thinning upward, gathering again under the sky; its
        // posts and rules standing out of it)
        let prof = 0.17 + 0.6 * exp(-max(hb, 0.0) / 36.0) + 0.45 * exp(-(UL_SKY_H - hb) / 9.0);
        var g = saturate(limb * prof * (0.42 + 0.58 * max(post, 0.8 * rules))) * body;
        if (hi >= 0.0) {
            for (var j = 0; j < min(steps, 2 + zero); j = j + 1) {
                let aj = 0.5 * (lo + hi);
                let clip = frame.projection * frame.view * vec4<f32>(p.x, p.y - aj, p.z, 1.0);
                let uv = clamp(vec2<f32>(clip.x / clip.w * 0.5 + 0.5, 0.5 - clip.y / clip.w * 0.5), vec2<f32>(0.0), vec2<f32>(1.0));
                if (linear_depth(depth_at(uv)) <= clip.w + 0.25 + 0.002 * clip.w) {
                    hi = aj;
                } else {
                    lo = aj;
                }
            }
            // (its foot: white-hot on the land, a line along its top)
            let over = 0.5 * (lo + hi) / hh;
            let cap = ul_cov(abs(over - 0.94) * hh, max(0.06 * hh, 0.9 * fw), fw);
            let foot = exp(-over / 0.35);
            g = max(g, saturate(max(max(0.5 * limb * (0.3 + foot), 0.85 * cap), 0.7 * post * (1.0 - 0.6 * over))));
            wh = max(wh, max(cap, foot * foot));
        }
        a = a + (1.0 - a) * g * there;
    }
    return vec2<f32>(a, wh);
}
// The boot's pillars: on every chunk the front has reached a pillar of light stands from the land to the sky's plane.
// It shoots up as the front gets there, stands UL_SWP_HOLD, then lets go of the land and is drawn up into the sky,
// gone UL_SWP_LIFT later: at any moment they are a ring of hundreds round the middle, a forest whose floor lifts
// away behind it. One at the middle of every chunk near the eye; further off only every second chunk's is drawn,
// then every fourth's and every eighth's (counted from the last chunk), heavier, so that they always stand some
// pixels apart (UL_SWP_SEEN grid lines of each kind, one kind fading into the next); kind by kind the ray's line
// over the ground is walked a grid line at a time across the ring, and at each the one nearest pillar is tried.
// With them the column on the aimed block itself, the first and the thickest. What is under the land they stand on
// hides them: only a point nearer than `reach` shows. x how much of the pixel they light, y how white.
const UL_SWP_SEEN: f32 = 18.0;
fn ul_swp_pillars(lcam: vec3<f32>, aim: vec2<f32>, dir: vec3<f32>, reach: f32, pa: f32, sw: f32) -> vec2<f32> {
    let m = length(dir.xz);
    if (sw <= 0.0 || sw >= UL_SWP_END || m < 0.02) {
        return vec2<f32>(0.0);
    }
    let gy = block_y() + 1.0;
    let life = UL_SWP_HOLD + UL_SWP_LIFT;
    let m2 = m * m;
    let o = lcam.xz - aim;
    let b = dot(o, dir.xz);
    var acc = 0.0;
    var core = 0.0;
    // the column on the aimed block: it swells with the seat's flash and goes out from its foot upward
    let sc = -b / m2;
    if (sc > 0.0 && sc < reach && sw < 1.1) {
        let e = length(o + dir.xz * sc);
        let hgt = lcam.y + dir.y * sc - gy;
        let lift = saturate((sw - 0.4) / 0.65);
        let bot = UL_SKY_H * lift * lift;
        if (hgt > -1.0 && hgt < UL_SKY_H && e < 60.0) {
            let w = max(sc * pa, 0.02);
            let cov = saturate((1.0 + 2.4 * exp(-sw / 0.12) - e) / w + 0.5);
            let halo = 0.6 * exp(-e / (4.0 + 12.0 * exp(-sw / 0.2)));
            let env = select(1.0, smoothstep(bot, bot + 24.0, hgt), sw > 0.4) * (0.45 + 0.55 * exp(-sw / 0.3)) * smoothstep(1.0, 8.0, sc * m);
            acc = (1.6 * cov + halo) * env;
            core = cov * env;
        }
    }
    // the ring they stand in: out to the front, in to where the first of them have gone; and the ray's stretch across
    // it, between the heights they reach
    let r1 = min(ul_swp_r(sw), UL_SWP_FAR) + 8.0;
    let r0 = ul_swp_r(sw - life) - 8.0;
    let c = dot(o, o);
    let disc = b * b - m2 * (c - r1 * r1);
    var ta = 0.05;
    var tb = -1.0;
    if (disc > 0.0) {
        let sq = sqrt(disc);
        ta = max((-b - sq) / m2, 0.05);
        tb = min((-b + sq) / m2, reach);
    }
    if (abs(dir.y) > 1.0e-5) {
        let ya = (ULF_YLO - lcam.y) / dir.y;
        let yb = (gy + UL_SKY_H - lcam.y) / dir.y;
        ta = max(ta, min(ya, yb));
        tb = min(tb, max(ya, yb));
    }
    var h0 = 1.0;
    var h1 = 0.0;
    if (r0 > 0.0) {
        let dh = b * b - m2 * (c - r0 * r0);
        if (dh > 0.0) {
            h0 = (-b - sqrt(dh)) / m2;
            h1 = (-b + sqrt(dh)) / m2;
        }
    }
    let swap = abs(dir.z) > abs(dir.x);
    var d = dir.xz;
    var ol = lcam.xz - vec2<f32>(8.0);
    if (swap) {
        d = d.yx;
        ol = ol.yx;
    }
    let inv = 1.0 / d.x;
    let sa = sign(d.x);
    let across = abs(d.x) / m;
    let holes = mod_data[2] == 1u;
    let zero = i32(frame.resolution.x < 0.0);
    // (the counts read as the pass runs, so the levels stay a loop)
    let levels = select(4 + zero, 0, ta >= tb);
    let kmax = i32(UL_SWP_SEEN) + zero;
    for (var l = 0; l < levels; l = l + 1) {
        let side = 16.0 * f32(1 << u32(l));
        let whole = side * UL_SWP_SEEN;
        // (a kind is drawn from where the finer one begins to fade, 0.35 of its own reach, to its reach)
        let near = select(0.35 * whole, 0.0, l == 0);
        let far = min(tb, whole);
        let lo = max(ta, near);
        if (lo >= far) {
            continue;
        }
        let hw = 0.2 * pow(1.6, f32(l));
        let gain = pow(0.9, f32(l));
        var at = (floor((ol.x + d.x * lo) / side) + step(0.0, sa)) * side;
        for (var k = 0; k < kmax; k = k + 1) {
            var tk = (at - ol.x) * inv;
            if (tk > h0 && tk < h1) {
                // (over the middle, where they have gone: on to its far side)
                at = (floor((ol.x + d.x * h1) / side) + step(0.0, sa)) * side;
                tk = (at - ol.x) * inv;
            }
            if (tk > far) {
                break;
            }
            let a = at;
            at = at + sa * side;
            let bq = ol.y + d.y * tk;
            let bc = round(bq / side) * side;
            let e = abs(bq - bc) * across;
            let w = tk * pa;
            let wide = 2.2 * hw + w;
            if (e > 2.6 * wide) {
                continue;
            }
            var cp = vec2<f32>(a, bc);
            if (swap) {
                cp = cp.yx;
            }
            let r = length(cp + vec2<f32>(8.0) - aim);
            let age = sw - ul_swp_at(r);
            if (age <= 0.0 || age >= life || r < 12.0 || r > UL_SWP_FAR) {
                continue;
            }
            // (where its foot stands, from the target's ground: over the hole (the terrain on: the real chunks are
            // gone), on the hole's floor)
            var base = -70.0;
            if (holes && r < 16.0 * (UL_RC + UL_RAG) && ul_real(vec2<i32>(round(cp / 16.0)))) {
                base = ULF_YLO + 1.0 - gy;
            }
            let hgt = lcam.y + dir.y * tk - gy;
            let lift = saturate((age - UL_SWP_HOLD) / UL_SWP_LIFT);
            let bot = mix(base, UL_SKY_H, lift * lift);
            if (hgt > mix(base, UL_SKY_H, saturate(age / 0.07)) || hgt < bot) {
                continue;
            }
            // (one kind fading into the next, and none at arm's length; brightest at its foot, under the sky and
            // as it comes up; its foot soft once it has let go)
            var lod = (1.0 - smoothstep(0.7 * whole, whole, tk)) * smoothstep(2.0, 14.0, tk * m) * (1.0 - smoothstep(900.0, UL_SWP_FAR, r)) * gain;
            if (l > 0) {
                lod = lod * smoothstep(0.35 * whole, 0.5 * whole, tk);
            }
            let cov = saturate((max(hw, 0.75 * w) - e) / w + 0.5) * min(hw / (0.75 * w), 1.0);
            let halo = 0.2 * exp(-e / wide);
            let shape = 0.42 + 0.85 * exp(-max(hgt - max(bot, 0.0), 0.0) / 26.0) + 0.55 * saturate(1.0 - (UL_SKY_H - hgt) / 14.0);
            let env = (1.0 + 2.0 * exp(-age / 0.07)) * select(1.0, smoothstep(bot, bot + 16.0, hgt), age > UL_SWP_HOLD);
            acc = acc + (cov + halo) * shape * env * lod;
            core = core + cov * shape * env * lod;
        }
    }
    return vec2<f32>(0.85 * (1.0 - exp(-1.1 * acc)), saturate(core / max(acc, 1.0e-3)));
}
@fragment fn fs_main(in: StageIn) -> @location(0) vec4<f32> {
    let uv = in.uv;
    let depth = depth_at(uv);
    let col = textureSampleLevel(scene_color, nearest_sampler, uv, 0.0);
    let sky = is_sky(depth);
    let rel = world_offset(uv, select(depth, 0.5, sky));
    // (the face under the pixel and how far the pixel reaches across it, from its neighbours: taken here, where every
    // pixel takes them)
    let dpx = dpdx(rel);
    let dpy = dpdy(rel);
    let nrm = normalize(cross(dpx, dpy) + vec3<f32>(0.0, 1.0e-6, 0.0));
    let t = now();
    if (!ul_ready() || t <= 0.0 || t >= UL_LEN) {
        return col;
    }
    let cc = ul_cc();
    // (the land's points are taken from the last chunk's low corner, the difference first, so they are exact far from
    // the world's origin: `lcam` the camera from it, its height the world's)
    let lcam = (frame.camera_position.xyz - vec3<f32>(f32(cc.x) * 16.0, 0.0, f32(cc.y) * 16.0)) + camera_rest();
    let dist = length(rel);
    let dir = rel / max(dist, 1.0e-4);
    let pa = ulv_pa();
    // what stands under the pixel: its colour `o`, how far off it is (`reach`), or nothing (`gone`: the void shows)
    var o = col.rgb;
    var gone = false;
    var reach = dist;
    // (the scan's front, and how hard it flares as it nears the horizon; in the finale the wave's, coming back in:
    // `fin_k` takes everything of the finale out together at its end)
    let aim = ul_aim();
    let fin = t >= UL_FIN;
    let fin_k = select(1.0, 1.0 - smoothstep(UL_FIN_SEAT + 0.7, UL_FIN_OUT, t), fin);
    let scanning = t < UL_SCAN + 2.9 || (fin && t < UL_FIN_OUT);
    var rt = ul_scan_r(t);
    var flare = smoothstep(300.0, UL_SCAN_R, rt) * (1.0 - smoothstep(UL_SCAN + 0.15, UL_SCAN + 0.6, t));
    if (fin) {
        rt = ul_fin_r(t);
        flare = smoothstep(300.0, UL_FIN_R, rt);
    }

    // the sky's tile this pixel looks through, on its plane (level and low rays: past the horizon, the first to go)
    var sky_stage = 4;
    var sky_p = vec2<f32>(0.0);
    var sky_age = -1.0;
    var sky_seat = -1.0;
    var level_k = 0.0;
    let up = block_y() + UL_SKY_H - lcam.y;
    let on_plane = dir.y * up > 0.0 && abs(dir.y) > 0.012;
    if (t < UL_SWEEP0) {
        sky_stage = 0;
    }
    if (on_plane) {
        sky_p = lcam.xz + dir.xz * (up / dir.y);
        let sky_w = ul_sky_when(vec2<i32>(floor(sky_p / 16.0)));
        sky_stage = ul_stage(sky_w, t);
        sky_seat = t - sky_w.back;
        // (nothing of it goes wrong before the scan has passed it)
        if (fin) {
            sky_age = t - ul_fin_at(length(sky_p - aim));
        } else {
            sky_age = t - ul_scan_at(length(sky_p - aim));
            if (sky_age < 0.0 && sky_stage < 4) {
                sky_stage = 0;
            }
        }
    } else if (t >= UL_RELOAD + UL_RELOAD_LEN - 0.45) {
        // (level rays never meet the plane: the furthest sky, back with the last of the ripple, over a moment)
        sky_stage = 0;
        level_k = 1.0 - smoothstep(UL_RELOAD + UL_RELOAD_LEN - 0.45, UL_RELOAD + UL_RELOAD_LEN - 0.02, t);
    }
    // the boot: how long ago it left (under 0: not yet), and whether anything of it is still to be seen
    let sw = t - UL_SWP;
    let sweeping = sw > 0.0 && sw < UL_SWP_END;
    let ok_hi = mix(UL_OK_COL, vec3<f32>(1.0), 0.72);
    let sky_px = sky || abs(lcam.y + rel.y - UL_CLOUD_Y) < 6.0;
    if (fin && sw < UL_SWP_RUN + 0.5) {
        // (the finale's standby: what the wave coming in has passed is left dim and cold, the land and the sky over
        // it, from the horizon inward, until the boot going out switches it on; the furthest of it as the boot's
        // front runs out of sight)
        var rs = 1.0e6;
        if (!sky_px) {
            rs = length(lcam.xz + rel.xz - aim);
        } else if (on_plane) {
            rs = length(sky_p - aim);
        }
        let k = smoothstep(0.0, 0.45, t - ul_fin_at(rs)) * (1.0 - smoothstep(-0.03, 0.06 + 0.34 * smoothstep(700.0, UL_SWP_FAR, rs), sw - ul_swp_at(rs)));
        o = mix(o, vec3<f32>(0.50, 0.58, 0.74) * (0.62 * luminance(o)), UL_STANDBY * k);
    }

    if (sky_px) {
        reach = 1.0e9;
        if (sky_stage == 4) {
            gone = true;
        } else {
            let foot = up / dir.y * pa / abs(dir.y);
            if (sky_stage >= 2) {
                // (the sky's own missing texture, in squares of four blocks up there)
                // (filtered to its even mix where its squares are under a pixel: unloading_void.wgsl's ulv_checker, the
                // same the plates wear as they let go)
                // (seated again, it is the missing texture for a moment and then the sky: the plate wore it as it came in)
                var k = 0.88;
                if (sky_seat >= 0.0) {
                    k = 0.88 * (1.0 - smoothstep(0.0, 0.07, sky_seat));
                }
                o = mix(col.rgb, ulv_checker(sky_p, foot), k);
            }
            if (sky_seat >= 0.0 && sky_seat < 0.4 && t < UL_FIN) {
                // (and it locks: the tile flashes pale as it stops, its outline lit a moment longer; far off, a line
                // of light running out across the sky behind the missing texture's)
                let tl = ul_tile(vec2<i32>(floor(sky_p / 16.0)), 1);
                let side = f32(16 << u32(tl.lvl));
                let f = sky_p - floor(sky_p / side) * side;
                let ed = min(f, vec2<f32>(side) - f);
                let grid = ul_cov(min(ed.x, ed.y), max(0.3, 0.9 * foot), foot) * (1.0 - smoothstep(side / 8.0, side / 3.0, foot));
                o = mix(o, vec3<f32>(0.92, 0.98, 1.0), max(0.6 * exp(-sky_seat / 0.06), 0.85 * grid * (1.0 - smoothstep(0.06, 0.4, sky_seat))));
            }
            if (scanning && on_plane && sky_age < 2.2) {
                // (the scan crosses the sky too, on its plane: the front's line, and behind it the sky's own tiles
                // shown for a moment, the squares it will come down in)
                // (how far behind the front the point is: the scan's runs out, the finale's wave comes in)
                let d = select(rt - length(sky_p - aim), length(sky_p - aim) - rt, fin);
                let lw = max(0.7, (1.6 + 2.4 * flare) * foot);
                var a = ul_cov(abs(d - 0.5 * lw), 0.5 * lw, foot) * (0.75 + 0.25 * flare) * (1.0 - smoothstep(UL_SCAN + 0.05, UL_SWEEP0 - 0.05, t));
                if (fin) {
                    a = ul_cov(abs(d - 0.5 * lw), 0.5 * lw, foot);
                }
                if (sky_age >= 0.0) {
                    let tl = ul_tile(vec2<i32>(floor(sky_p / 16.0)), 1);
                    let side = f32(16 << u32(tl.lvl));
                    let f = sky_p - floor(sky_p / side) * side;
                    let ed = min(f, vec2<f32>(side) - f);
                    let grid = ul_cov(min(ed.x, ed.y), max(0.2, 0.8 * foot), foot) * (1.0 - smoothstep(side / 8.0, side / 3.0, foot));
                    var gk = 0.42;
                    if (fin) {
                        // (the answer is plainer than the question: behind the wave every tile of the sky is the void's
                        // own dark for a moment, a shade of its own, and comes back as the sky)
                        let sh = 0.55 + 0.9 * ul_h(tl.q.x, tl.q.y, 40u + u32(tl.lvl));
                        o = mix(o, vec3<f32>(0.020, 0.046, 0.115) * sh, 0.78 * smoothstep(0.0, 0.04, sky_age) * exp(-sky_age / 0.5) * fin_k);
                        gk = 0.8;
                    }
                    a = max(a, grid * gk * exp(-sky_age / 0.45) * (1.0 - smoothstep(1.1, 2.2, sky_age)));
                    o = o + UL_SCAN_COL * 0.16 * exp(-sky_age / 0.25) * fin_k * (vec3<f32>(1.0) - o);
                }
                o = mix(o, vec3<f32>(0.90, 0.97, 1.0), a * fin_k);
            }
            if (sweeping && on_plane) {
                // (the boot overhead: its front crosses the sky's plane over where it is on the land, the sky behind
                // it a sheet of light for a moment, and each tile of the sky it passes shows its outline)
                let rs = length(sky_p - aim);
                if (rs < UL_SWP_FAR) {
                    let tl = ul_tile(vec2<i32>(floor(sky_p / 16.0)), 1);
                    let side = f32(16 << u32(tl.lvl));
                    let av = sw - ul_swp_at(length((vec2<f32>(tl.q) + 0.5) * side - aim));
                    let f = sky_p - floor(sky_p / side) * side;
                    let ed = min(f, vec2<f32>(side) - f);
                    let grid = ul_cov(min(ed.x, ed.y), max(0.3, 0.9 * foot), foot) * (1.0 - smoothstep(side / 8.0, side / 3.0, foot));
                    let fark = 1.0 - smoothstep(900.0, UL_SWP_FAR, rs);
                    let ag = sw - ul_swp_at(rs);
                    if (av > 0.0) {
                        // (a tile the front has reached is the void's dark behind its own outline, as the land
                        // under it is a drawing of itself; then the sky is back in it, with a flash)
                        let back = av - UL_SWP_HOLD - 0.25 * ul_h(tl.q.x, tl.q.y, 60u + u32(tl.lvl));
                        if (back < 0.0) {
                            let sh = 0.7 + 0.6 * ul_h(tl.q.x, tl.q.y, 40u + u32(tl.lvl));
                            o = mix(o, vec3<f32>(0.012, 0.05, 0.055) * sh, 0.86 * smoothstep(0.0, 0.03, av) * fark);
                            o = mix(o, mix(UL_OK_COL, vec3<f32>(1.0), 0.3), 0.75 * grid * fark);
                        } else if (back < 0.5) {
                            o = o + ok_hi * 0.45 * exp(-back / 0.07) * fark * (vec3<f32>(1.0) - o);
                            o = mix(o, UL_OK_COL, 0.6 * grid * (1.0 - smoothstep(0.0, 0.45, back)) * fark);
                        }
                    }
                    var front = 0.0;
                    var glow = 0.45 * exp(ag / 0.03);
                    if (ag >= 0.0) {
                        let lw = max(3.0, 2.4 * foot) * (1.0 + rs / 160.0);
                        front = ul_cov(abs(ag * ul_swp_v(rs) - 0.5 * lw), 0.5 * lw, foot);
                        glow = 0.6 * exp(-ag / 0.07) + 0.15 * exp(-ag / 0.3);
                    }
                    o = o + UL_OK_COL * glow * fark * (vec3<f32>(1.0) - o);
                    o = mix(o, ok_hi, 0.9 * front * fark);
                }
            }
        }
    } else {
        // the land: the chunk the pixel's point is in (a little into the block it lies on, so a face on a chunk's
        // border is its own chunk's)
        let lp = lcam + rel;
        let pin = lp + dir * (0.02 + dist * 0.0004);
        let c = vec2<i32>(floor(pin.xz / 16.0));
        let w = ul_when(c);
        var stage = ul_stage(w, t);
        // (how far a pixel reaches across the face along each of the world's axes; at an outline, where its neighbours
        // lie on something else, no further than a pixel seen edge on)
        let fmin = pa * dist;
        let f3 = clamp(abs(dpx) + abs(dpy), vec3<f32>(fmin), vec3<f32>(12.0 * fmin));
        // (the scan: how far the point is from the middle of the last chunk, block by block where a block is big
        // enough to tell, and how long ago the front passed it; nothing of a chunk goes wrong before that)
        let off = pin.xz - aim;
        let rc = length(off);
        let gr = off / max(rc, 1.0e-3);
        let fr = clamp(abs(dot(dpx.xz, gr)) + abs(dot(dpy.xz, gr)), fmin, 12.0 * fmin);
        let rq = mix(length(floor(pin.xz) + 0.5 - aim), rc, smoothstep(0.25, 0.6, fr));
        let an = abs(nrm);
        let xface = an.x > an.y && an.x > an.z;
        let zface = !xface && an.z > an.y;
        // (`age`: how long ago the front passed the point; `d`: how far behind the front it is, in blocks; `dg`: the
        // same for the glow ahead of the front; `fl`: a pixel's reach across the front; `vf`: the finale's wave's
        // speed over the face)
        var age = t - ul_scan_at(rq);
        var d = rt - rq;
        var dg = d;
        var fl = fr;
        var vf = 0.0;
        if (fin) {
            // (the wave comes in, and what lies under the target's ground it runs down: the hole's sides top to
            // bottom, its floor after the land round it)
            let dep = clamp(block_y() + 1.0 - lp.y, 0.0, 200.0);
            vf = ul_fin_v(rq);
            if ((xface || zface) && dep > 0.5) {
                let gh = select(gr.x, gr.y, xface) / vf;
                vf = inverseSqrt(1.0 / (UL_FIN_DOWN * UL_FIN_DOWN) + gh * gh);
                fl = clamp(f3.y, fmin, 12.0 * fmin);
            }
            age = t - ul_fin_at(rq) - dep / UL_FIN_DOWN;
            d = age * vf;
            dg = min(d, rq - rt);
        } else if (age < 0.0 && stage < 4) {
            stage = 0;
        }
        if (stage == 4) {
            // (gone: the void behind it, or the sky's tile if that still stands there)
            reach = 1.0e9;
            if (sky_stage < 4 && dir.y > 0.012) {
                o = mix(frame.fog_color.rgb, frame.sky_color.rgb, saturate(dir.y * 3.0));
            } else {
                gone = true;
            }
        } else {
            // (lines are drawn on a block's own faces only: at an outline, where the pixel's neighbours lie on
            // something else, the face found is askew and a line there would sparkle)
            let square = smoothstep(0.93, 0.985, max(an.x, max(an.y, an.z)));
            // (the point and the face the flat colour and the missing texture are drawn by: a pixel seen through a
            // hole in a cut-out block takes the place of the face in front of it (`ul_hole`), if that is in its own
            // chunk; and the face is the one the point itself lies on (`ul_face_of`), not the one found from its
            // neighbours, which is askew wherever they lie on something else)
            var fpin = pin;
            var flp = lp;
            var fnrm = nrm;
            if (stage == 2 || stage == 3) {
                let fk = ul_hole(uv, depth, dist);
                if (fk < 1.0) {
                    let p2 = lcam + rel * fk;
                    let pin2 = p2 + dir * (0.02 + dist * 0.0004);
                    if (all(vec2<i32>(floor(pin2.xz / 16.0)) == c)) {
                        flp = p2;
                        fpin = pin2;
                    }
                }
                // (the face found from the neighbours where it is one of a block's own; else, and in a hole, by the point)
                if (fk < 1.0 || square < 0.5) {
                    fnrm = ul_face_of(flp, dist, nrm);
                }
            }
            if (stage == 2) {
                // (its textures gone flat: every block's face in the one colour at its middle)
                let fa = abs(fnrm);
                var mid = floor(fpin) + 0.5;
                if (fa.x > fa.y && fa.x > fa.z) {
                    mid.x = flp.x;
                } else if (fa.z > fa.y) {
                    mid.z = flp.z;
                } else {
                    mid.y = flp.y;
                }
                let m = mid - lcam;
                let clip = frame.projection * frame.view * vec4<f32>(m, 1.0);
                let muv = vec2<f32>(clip.x / clip.w * 0.5 + 0.5, 0.5 - clip.y / clip.w * 0.5);
                if (clip.w > 0.0 && all(muv > vec2<f32>(0.0)) && all(muv < vec2<f32>(1.0))) {
                    let md = linear_depth(depth_at(muv));
                    if (abs(md - clip.w) < 0.6 + 0.01 * clip.w) {
                        o = textureSampleLevel(scene_color, nearest_sampler, muv, 0.0).rgb;
                    }
                }
            } else if (stage == 3) {
                // (the missing texture, lit as the land was; its cells bigger far off, so they never shimmer)
                let cell = 0.5 * exp2(ceil(log2(max(dist / 56.0, 1.0))));
                let shade = clamp(luminance(col.rgb) * 2.2, 0.45, 1.25);
                o = ul_missing(fpin, fnrm, cell) * shade;
            }
            let last = c.x == 0 && c.y == 0;
            let tl = ul_tile(c, 0);
            // (how long ago the boot reached the middle of the square the chunk goes in: under 0, not yet)
            let swp_av = sw - ul_swp_at(length((vec2<f32>(tl.q) + 0.5) * f32(16 << u32(tl.lvl)) - aim));

            // the scan (and in the finale the wave that answers it: the same look, coming in)
            let ahead = 1.5 + 0.03 * max(rt, 0.0);
            if (scanning && dg > -6.0 * ahead && age < 2.4) {
                var lines = 0.0;
                if (age >= 0.0) {
                    let fade = 1.0 - smoothstep(1.3, 2.4, age);
                    // (the two axes across the face, and a pixel's reach along each)
                    var q = lp.xz;
                    var fq = f3.xz;
                    if (xface) {
                        q = lp.zy;
                        fq = f3.zy;
                    } else if (zface) {
                        q = lp.xy;
                        fq = f3.xy;
                    }
                    if (stage < 2) {
                        // (behind the front the land is data for a moment: its own shading in the scan's colour, in
                        // bands four blocks high, a shade apart)
                        let band = floor((lp.y - 0.5 * nrm.y) * 0.25);
                        let shade = saturate(luminance(o) * 1.6) * select(0.82, 1.12, fract(band * 0.5) > 0.25);
                        let data = mix(vec3<f32>(0.015, 0.045, 0.12), vec3<f32>(0.30, 0.58, 0.98), shade);
                        o = mix(o, data, 0.72 * exp(-age / 0.42) * fade * fin_k);
                        // (a tag on each chunk's top, four blocks by four near one corner: its bits, read as the
                        // front passes and held a moment)
                        let fc = vec2<i32>(floor(pin.xz)) - c * 16 - vec2<i32>(2);
                        if (tl.lvl == 0 && !xface && !zface && square > 0.5 && all(fc >= vec2<i32>(0)) && all(fc < vec2<i32>(4))) {
                            let flick = u32(max(0.4 - age, 0.0) * 30.0);
                            let bits = pcg(bitcast<u32>(c.x) ^ pcg(bitcast<u32>(c.y) ^ pcg(flick + 0x7A6u)));
                            if (((bits >> u32(fc.x + 4 * fc.y)) & 1u) == 1u) {
                                let near = 1.0 - smoothstep(0.12, 0.35, max(fq.x, fq.y));
                                o = mix(o, vec3<f32>(0.74, 0.90, 1.0), 0.55 * near * smoothstep(0.0, 0.06, age) * (1.0 - smoothstep(0.8, 1.9, age)) * fin_k);
                            }
                        }
                    }
                    // (every block's outline on the face, where blocks are big enough to draw them)
                    let e2 = vec2<f32>(0.5) - abs(fract(q) - 0.5);
                    let hw = max(vec2<f32>(0.04), 0.75 * fq);
                    let grid = max(ul_cov(e2.x, hw.x, fq.x), ul_cov(e2.y, hw.y, fq.y)) * (1.0 - smoothstep(0.1, 0.28, max(fq.x, fq.y)));
                    lines = grid * 0.5 * exp(-age / 0.5) * fade;
                    // (and on its sides the height's contours, every fourth block)
                    if (xface || zface) {
                        let ey = abs(lp.y - 4.0 * round(lp.y * 0.25));
                        lines = max(lines, ul_cov(ey, max(0.07, 0.8 * f3.y), f3.y) * (1.0 - smoothstep(0.5, 1.3, f3.y)) * 0.8 * exp(-age / 0.8) * fade);
                    }
                }
                // (the front itself: a line of whole blocks, never under a pixel and a half; two fainter behind it,
                // where it was a moment ago; a glow on the land just ahead of it, and one dying off behind)
                let lw = max(1.0, (1.6 + 2.4 * flare) * fl);
                let l1 = max(1.0, 1.5 * fl);
                var front = ul_cov(abs(d - 0.5 * lw), 0.5 * lw, fl);
                var d1 = d - 0.16 * vf;
                var d2 = d - 0.42 * vf;
                if (!fin) {
                    d1 = ul_scan_r(t - 0.16) - rq;
                    d2 = ul_scan_r(t - 0.42) - rq;
                }
                front = max(front, 0.5 * ul_cov(abs(d1 - 0.5 * l1), 0.5 * l1, fl));
                front = max(front, 0.28 * ul_cov(abs(d2 - 0.5 * l1), 0.5 * l1, fl));
                // (before it leaves, that glow is the charge coming up at the target)
                var glow = exp(min(dg, 0.0) / ahead) * (0.32 + 0.4 * flare) * smoothstep(0.0, UL_SCAN_T0, t);
                if (age >= 0.0) {
                    glow = 0.42 * exp(-age / 0.2);
                }
                o = o + UL_SCAN_COL * glow * fin_k * (vec3<f32>(1.0) - o);
                o = mix(o, UL_SCAN_COL, lines * square * fin_k);
                o = mix(o, vec3<f32>(0.92, 0.98, 1.0), 0.86 * front * fin_k);
            }
            // (the charge at the target before the front leaves: the rings of blocks round the aimed block light one
            // after the other, from eight out in to it, faster and faster; the block flashes as the front leaves it)
            let ring = max(abs(floor(pin.x) + 0.5 - aim.x), abs(floor(pin.z) + 0.5 - aim.y));
            if (ring < 7.5 && t < UL_SCAN_T0 + 0.9) {
                let x = t / UL_SCAN_T0;
                let at = 8.0 * (1.0 - x * x);
                var a = 0.0;
                if (x < 1.0) {
                    a = (0.35 + 0.5 * x) * saturate(1.0 - abs(ring + 0.5 - at)) + 0.25 * saturate(1.0 - abs(ring + 0.5 - at - 3.0));
                }
                a = a + select(0.0, smoothstep(0.75, 1.0, x) * exp(-max(t - UL_SCAN_T0, 0.0) / 0.22), ring < 1.5);
                o = mix(o, vec3<f32>(0.92, 0.98, 1.0), saturate(a) * smoothstep(0.0, 0.1, t));
            }

            // (the finale's seat: as the wave closes on the aimed block it flashes, and the blocks round it with it)
            if (fin && ring < 24.5) {
                let te = t - UL_FIN_SEAT;
                let a = smoothstep(-0.3, 0.0, te) * exp(-max(te, 0.0) / 0.25) * exp(-ring * select(0.2, 0.5, te < 0.0)) * (1.0 - smoothstep(0.5, 1.0, te));
                o = mix(o, vec3<f32>(0.92, 0.98, 1.0), 0.9 * a);
            }

            // its border: a line along the edge of the square it goes in (far off the chunks go in bigger squares),
            // never under a pixel and a half wide; across a bare side only its corners: the side itself lies on the
            // border. It lights as the scan's front passes and stays lit, faintly, until the chunk's last moments
            // bring it up again
            let side = f32(16 << u32(tl.lvl));
            let f = pin.xz - floor(pin.xz / side) * side;
            let ed = min(f, vec2<f32>(side) - f);
            let lod = vec2<f32>(1.0) - smoothstep(vec2<f32>(side / 8.0), vec2<f32>(side / 3.0), f3.xz);
            let bx = ul_cov(ed.x, max(0.1, 0.8 * f3.x), f3.x) * lod.x;
            let bz = ul_cov(ed.y, max(0.1, 0.8 * f3.z), f3.z) * lod.y;
            var edge = max(bx, bz);
            if (xface) {
                edge = bz;
            } else if (zface) {
                edge = bx;
            }
            edge = edge * square;
            if (edge > 0.0) {
                var bs = 0.0;
                var white = 0.0;
                if (last) {
                    // (the last chunk's is the first to light, with the charge, and the last to go, as the world is back)
                    bs = (0.26 + 0.54 * exp(-max(t - UL_SCAN_T0, 0.0) / 0.5)) * smoothstep(0.0, UL_SCAN_T0, t) * (1.0 - smoothstep(UL_RELOAD + UL_BACK0 - 0.5, UL_RELOAD + UL_BACK0 + 0.7, t));
                } else if (t >= w.back) {
                    bs = 0.9 * (1.0 - smoothstep(0.1, 0.7, t - w.back));
                } else if (age >= 0.0) {
                    let lit = exp(-age / 0.35);
                    let stay = mix(0.2, 0.07, smoothstep(100.0, 700.0, rc));
                    bs = mix(stay, 0.9, max(lit, smoothstep(-UL_PRE_LINES - 0.4, -UL_PRE_LINES + 0.2, t - w.out)));
                    white = 0.75 * lit;
                }
                if (fin && age >= 0.0) {
                    // (the finale: it lights again as the wave passes; near the middle it stays lit, faintly, and the
                    // hole's own outline and the last chunk's border brightly, until the wave has closed on the aimed
                    // block and the boot, leaving it, has passed them: that takes them, and leaves nothing lit)
                    let lit = exp(-age / 0.3);
                    var hold = 0.24 * (1.0 - smoothstep(200.0, 330.0, rc));
                    if (tl.lvl == 0 && rc < 330.0) {
                        let own = ul_real(c);
                        let nx = ul_real(c + vec2<i32>(select(1, -1, f.x < 8.0), 0)) != own;
                        let nz = ul_real(c + vec2<i32>(0, select(1, -1, f.y < 8.0))) != own;
                        if (last || (nx && (zface || (!xface && bx >= bz))) || (nz && (xface || (!zface && bz > bx)))) {
                            hold = 0.88;
                        }
                    }
                    bs = max(bs, max(0.9 * lit, hold * (1.0 - smoothstep(-0.03, 0.02, swp_av))) * fin_k);
                    white = 0.75 * lit;
                }
                o = mix(o, mix(UL_GRID_COL, vec3<f32>(0.92, 0.98, 1.0), white), bs * edge);
            }
            if (sweeping && rq < UL_SWP_FAR) {
                // the boot: its front, a band of white light racing out over the land wherever the land lies, light
                // running ahead of it and dying behind; what is under the target's ground round the middle (the
                // hole's sides and floor) it pours down, a layer of four blocks at a time down a side. As it reaches
                // the middle of the square a chunk goes in, the chunk is a drawing of itself in light: its own
                // shading in the green, every block's outline, its heights along its sides, its border bright, and a
                // pool of light on it where its pillar stands; then its textures slam back, with a flash
                let dep = clamp(block_y() + 1.0 - lp.y, 0.0, 400.0);
                let wallf = xface || zface;
                let hole = 1.0 - smoothstep(210.0, 270.0, rq);
                var pour = dep;
                if (wallf) {
                    pour = 4.0 * floor(dep * 0.25 + 0.01);
                }
                pour = min(pour / mix(900.0, UL_SWP_DOWN, hole), UL_SWP_POUR);
                let poured = wallf && dep > 0.5 && hole > 0.5;
                let fark = 1.0 - smoothstep(900.0, UL_SWP_FAR, rq);
                let ag = sw - ul_swp_at(rq) - pour;
                let av = swp_av - pour;
                let back = av - UL_SWP_HOLD - 0.25 * ul_h(tl.q.x, tl.q.y, 50u + u32(tl.lvl));
                if (av >= 0.0 && back < 0.6) {
                    if (back < 0.0) {
                        var q = lp.xz;
                        var fq = f3.xz;
                        if (xface) {
                            q = lp.zy;
                            fq = f3.zy;
                        } else if (zface) {
                            q = lp.xy;
                            fq = f3.xy;
                        }
                        let e2 = vec2<f32>(0.5) - abs(fract(q) - 0.5);
                        let hw = max(vec2<f32>(0.05), 0.75 * fq);
                        var lines = max(ul_cov(e2.x, hw.x, fq.x), ul_cov(e2.y, hw.y, fq.y)) * (1.0 - smoothstep(0.1, 0.28, max(fq.x, fq.y)));
                        if (wallf) {
                            let ey = abs(lp.y - 4.0 * round(lp.y * 0.25));
                            lines = max(lines, ul_cov(ey, max(0.08, 0.8 * f3.y), f3.y) * (1.0 - smoothstep(0.5, 1.3, f3.y)));
                        }
                        let lum = saturate(luminance(col.rgb) * 1.8);
                        var holo = mix(vec3<f32>(0.010, 0.055, 0.045), vec3<f32>(0.30, 0.84, 0.54), lum * (0.35 + 0.65 * lum));
                        holo = mix(holo, ok_hi, max(0.6 * lines * square, 0.95 * edge));
                        if (!wallf) {
                            // (the pool of light under its pillar, at the chunk's middle)
                            let mid = floor(pin.xz / 16.0) * 16.0 + 8.0;
                            let ap = sw - ul_swp_at(length(mid - aim));
                            let pool = exp(-length(pin.xz - mid) / 3.2) * smoothstep(0.0, 0.03, ap) * (1.0 - smoothstep(UL_SWP_HOLD - 0.1, UL_SWP_HOLD + 0.12, ap));
                            holo = mix(holo, vec3<f32>(1.0), 0.85 * pool * (1.0 - smoothstep(0.4, 1.4, max(f3.x, f3.z))));
                        }
                        o = mix(o, holo, 0.92 * smoothstep(0.0, 0.03, av) * fark);
                    } else {
                        o = o + ok_hi * 0.5 * exp(-back / 0.07) * fark * (vec3<f32>(1.0) - o);
                        o = mix(o, UL_OK_COL, 0.8 * edge * (1.0 - smoothstep(0.0, 0.5, back)) * fark);
                    }
                }
                var front = 0.0;
                var glow = 0.5 * exp(ag / 0.03);
                if (ag >= 0.0) {
                    if (poured) {
                        // (down a side: the layer it has just reached, white)
                        front = exp(-ag / 0.04);
                    } else {
                        let lw = max(1.5, 2.5 * fr) * (1.0 + rq / 200.0);
                        front = ul_cov(abs(ag * ul_swp_v(rq) - 0.5 * lw), 0.5 * lw, fr);
                    }
                    glow = 0.6 * exp(-ag / 0.06) + 0.12 * exp(-ag / 0.3);
                }
                // (and the beat it leaves on: the land round the aimed block lit for an instant)
                glow = glow + 0.55 * exp(-rq / 26.0) * exp(-sw / 0.18);
                o = o + mix(UL_OK_COL, vec3<f32>(1.0), 0.35) * min(glow, 0.9) * fark * (vec3<f32>(1.0) - o);
                o = mix(o, ok_hi, 0.95 * front * fark);
            }
        }
    }
    // the void where nothing stands (and how far off its sign is, where the pixel shows a lit cell of it)
    var behind = 1.0e9;
    if (gone) {
        let v = ulv_void(dir, in.position.xy, t);
        o = v.rgb;
        behind = v.w;
    } else if (level_k > 0.0 && reach > 1.0e8) {
        o = mix(o, ulv_void(dir, in.position.xy, t).rgb, level_k);
    }
    // (the scan's marker: a thin post of light standing on the target through the charge, gone soon after the front has
    // left; and the glow along the horizon as the front gets there, dying as the first of the world lets go)
    if (t < 1.5) {
        let m2 = max(dot(dir.xz, dir.xz), 1.0e-6);
        let s = dot(aim - lcam.xz, dir.xz) / m2;
        if (s > 0.0 && s < reach) {
            let y = lcam.y + dir.y * s - block_y() - 1.0;
            let top = 60.0 * smoothstep(0.0, UL_SCAN_T0, t);
            if (y > 0.0 && y < top) {
                let fw = s * pa;
                let e = length(lcam.xz + dir.xz * s - aim) * sqrt(m2);
                let k = 1.0 - y / top;
                let a = ul_cov(e, max(0.14, 0.8 * fw), fw) * k * sqrt(k) * (1.0 - smoothstep(0.55, 1.5, t));
                o = mix(o, vec3<f32>(0.92, 0.98, 1.0), 0.9 * a);
            }
        }
    }
    var hz = 0.0;
    if (t > 2.6 && t < UL_SWEEP0 + 0.7) {
        // (it builds as the front runs out the last of the way, holds until the first of the world lets go at
        // UL_SWEEP0, the void opening in the middle of it, and dies on either side of that)
        let e = smoothstep(2.6, UL_SCAN, t);
        hz = e * e * e * exp(-max(t - UL_SWEEP0, 0.0) / 0.18) * (1.0 - smoothstep(UL_SWEEP0 + 0.2, UL_SWEEP0 + 0.7, t));
    } else if (fin && t < UL_FIN_GO + 0.8) {
        // (and again as the finale opens: it builds as the last far land seats and dies as the wave leaves it)
        let e = smoothstep(UL_FIN, UL_FIN_GO, t);
        hz = e * e * exp(-max(t - UL_FIN_GO, 0.0) / 0.22) * (1.0 - smoothstep(UL_FIN_GO + 0.3, UL_FIN_GO + 0.8, t));
    }
    if (hz > 0.0) {
        let k = hz;
        let y = dir.y / (0.007 + 0.006 * k);
        // (on what is far off only: the sky, the void, the land out there)
        let a = k * smoothstep(150.0, 700.0, reach) * (0.9 * exp(-y * y) + 0.3 * exp(-abs(dir.y) / 0.06));
        o = mix(o, vec3<f32>(0.95, 0.985, 1.0), saturate(a));
    }
    if (sweeping && sw > UL_SWP_RUN - 0.5) {
        // (and the horizon shows sound as the boot gets there: a thin line of the green along it, gone at once)
        let k = smoothstep(UL_SWP_RUN - 0.5, UL_SWP_RUN, sw) * (1.0 - smoothstep(UL_SWP_RUN + 0.1, UL_SWP_RUN + 0.9, sw));
        let y = dir.y / 0.008;
        o = mix(o, mix(UL_OK_COL, vec3<f32>(1.0), 0.5), saturate(0.75 * k * smoothstep(300.0, 1200.0, reach) * exp(-y * y)));
    }
    if (fin && t < UL_FIN_OUT) {
        // (the finale: the sign once more, through the sky that is back in front of it, and the wave's wall)
        if (!gone) {
            o = ulv_sign_over(o, dir, reach, in.position.xy, t);
        }
        let wall = ul_fin_wall(lcam, aim, dir, reach, pa, t);
        o = mix(o, vec3<f32>(0.92, 0.98, 1.0), wall);
    }
    if (sweeping) {
        let wall = ul_swp_wall(lcam, aim, dir, reach, pa, sw);
        o = mix(o, mix(UL_OK_COL, vec3<f32>(1.0), 0.25 + 0.6 * wall.y), wall.x);
        let pil = ul_swp_pillars(lcam, aim, dir, reach, pa, sw);
        o = mix(o, mix(UL_OK_COL, vec3<f32>(1.0), 0.12 + 0.85 * pil.y), pil.x);
    }
    // in front of whatever the pixel shows, the land that has let go and is falling and the sky's plates coming down
    let land = ulf_fall(dir, reach, select(dist, 1.0e9, sky), t);
    if (land.a > 0.0) {
        o = mix(o, land.col, land.a);
    }
    let plate = ulv_plates(dir, min(min(reach, land.d), behind), t);
    if (plate.a > 0.0) {
        o = mix(o, plate.col, plate.a);
    }
    return vec4<f32>(o, 1.0);
}

