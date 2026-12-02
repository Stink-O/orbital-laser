// The Unloading's falling land: the chunks and far tiles that have let go, dropping into the void, and the land rising
// back as the world reloads. Joined into the pass at unloading.wgsl's `[ul stages]` line; it reads only that file's
// `[ul shared]` head and its own table (mod_data from UL_LAND, strike/ul_land.rs), and is reached only through
// `ulf_fall`.
//
// Every tile that goes (a chunk near the last one; a square of 2, 4 or 8 chunks further out) is a prism on its own
// footprint from the world's bottom to its top. `s` seconds after it lets go it has dropped `ul_drop(s)` and tipped
// about its own middle, its top outward into the room the land before it left (`ulf_tile`); at s = 0 it stands exactly
// where it stood, in the missing texture the pass has just shown it in, which it sheds a block at a time as it starts
// to move (`ULF_SKIN`). The chunks that go one by one (the real ones, which the mod deletes, and the far land's single
// chunks round them) carry their own columns, read from the world as the strike starts: each column's top, its
// ground under a tree's crown or a pond, and what both are made of. The far squares are never read and never deleted,
// so their tops are taken from the game's own picture: a point on a falling tile's top, put back where it stood, is
// looked up there. A tile's sides are the bare side of a chunk: grass, soil, stone, deepslate under 0, bedrock at the
// foot, a block at a time (`ulf_strata`).
//
// The ray finds its tiles by walking the grid a slab at a time along its longer axis (`ulf_fall`), a level of tiles at
// a time, only through the ring of land that can be falling or rising now (`ulf_band`); when each tile goes and comes
// back is read from the table's directories (strike/unloading.rs's `ul_when`, worked out once as the strike fires).
//
// The table (absolute words; keep in step with strike/ul_land.rs, `ul_land_in_step`):
//   16 ULF_MAGIC once it is in; 17 the land's middling top colour (0xBBGGRR, 0xFF in the top byte once known)
//   ULF_MAT   64 materials, four words each: its colours (strike/sh_land.rs's mat_words), then its top's and its
//             side's texture in the game's block sprites (0 none; else 1, cut out << 1, the layer << 2)
//   ULF_D0    the chunks within ULF_R0 of the last, a row of 33 a z, three words each: when it goes and when it is
//             back (f32 bits; the first 0xFFFFFFFF: not a tile of this level), and where its columns are (0 not in yet:
//             a plain prism; 1 a far chunk, from the picture; else the index of its ULF_CHUNK words)
//   ULF_DN    the tiles of levels 1 to 3, 32 by 32 each (-16 to 15 either way), two words each (goes, back)
//   ULF_COLS  the chunks' columns as they come in: a chunk's first word its highest top (+64) in 9 bits, its second its
//             grass and foliage tints (5-6-5 each), then 256 columns (x then z): top (+64) in 9 bits, how far under
//             it its ground is in 5, the top's material and the ground's in 6 each, how thick a crown of leaves is in
//             3, a trunk under it in 1, which wood in 2.
const UL_LAND: u32 = 16u;
const ULF_MAGIC: u32 = 0x554C4631u;
const ULF_MAT: u32 = 32u;
const ULF_D0: u32 = 288u;
const ULF_R0: i32 = 16;
const ULF_DN: u32 = 3568u;
const ULF_QN: i32 = 16;
const ULF_COLS: u32 = 9728u;
const ULF_CHUNK: u32 = 258u;
// How far past its own footprint a tipped tile may reach (the walk looks that far to each side), how long the land
// takes to rise back into place, how long a tile keeps the missing texture after it lets go, and the world's bottom.
const ULF_REACH: f32 = 16.0;
const ULF_RISE: f32 = 1.0;
const ULF_SKIN: f32 = 0.32;
const ULF_YLO: f32 = -64.0;

fn ulf_ready() -> bool {
    return arrayLength(&mod_data) > ULF_COLS && mod_data[UL_LAND] == ULF_MAGIC;
}
// The far land's schedule turned round (`ul_far`): how far out (chunks) the tiles are that go at `x`, and that are
// back at `x`; and the real chunks' (`ul_when`).
fn ulf_far_out(x: f32) -> f32 {
    if (x >= UL_FAR0) {
        return UL_RC * exp(saturate((UL_T0 - x) / (UL_T0 - UL_FAR0)) * log(UL_DF / UL_RC));
    }
    return UL_DF + 100.0 * (UL_FAR0 - x) / (UL_FAR0 - UL_SWEEP0);
}
fn ulf_far_back(x: f32) -> f32 {
    // (the far land begins at the real zone's rim: nothing nearer than that is far land)
    return max(ul_back_d(x - UL_BACK_LAND), UL_RC - 1.0);
}
fn ulf_real_out(x: f32) -> f32 {
    return UL_RC * pow(saturate(1.0 - (x - UL_T0) / (UL_T1 - UL_T0)), UL_P);
}
// How far out (chunks, a tile's middle from the last chunk's) the tiles of level `lvl` can be falling or rising at
// `t`: from x to y; none if y < x. Each tile's own lateness is allowed for.
fn ulf_band(lvl: i32, t: f32, real_back: bool) -> vec2<f32> {
    var lo = 1.0e9;
    var hi = -1.0;
    if (t > UL_SWEEP0 - 0.3 && t < UL_T0 + 0.6 + UL_FALL) {
        lo = ulf_far_out(t + 0.3);
        hi = ulf_far_out(t - UL_FALL - 0.3);
    }
    if (t > ul_back(UL_RC - 1.0) + UL_BACK_LAND - ULF_RISE - 0.3 && t < UL_RELOAD + UL_RELOAD_LEN + 0.5) {
        lo = min(lo, ulf_far_back(t - 0.2));
        hi = max(hi, ulf_far_back(t + ULF_RISE + 0.2));
    }
    if (lvl == 0) {
        if (t > UL_T0 - 0.7 && t < UL_T1 + UL_FALL) {
            var a = 0.0;
            if (t + 0.7 < UL_T1 - 2.8) {
                a = ulf_real_out(t + 0.7) - 1.0;
            }
            lo = min(lo, a);
            hi = max(hi, ulf_real_out(t - UL_FALL - 4.7) + 1.0);
        }
        if (real_back && t > UL_RELOAD + UL_BACK0 - ULF_RISE - 0.1 && t < ul_back(UL_RC + 1.0) + UL_BACK_LAND + 0.1) {
            lo = 0.0;
            hi = max(hi, UL_RC + 1.0);
        }
        hi = min(hi, 17.0);
    } else {
        // (the level's own ring: its tiles' middles from 14, 26 and 50 chunks out, to where the next level's begin)
        let side = f32(1 << u32(lvl));
        lo = max(lo, select(select(50.0, 26.0, lvl == 2), 14.0, lvl == 1));
        hi = min(hi, select(select(1.0e9, 50.0, lvl == 2), 26.0, lvl == 1) + side);
    }
    return vec2<f32>(lo, hi);
}

// What the game's picture holds where a point `p` (from the camera) of the land as it stood would be drawn: the point
// seen there (from the camera), where on the picture, and `k`: 1 something stands there, 0 it is off the picture, -1
// only the sky is there.
struct UlfSeen {
    p: vec3<f32>,
    uv: vec2<f32>,
    k: f32,
}
fn ulf_seen(p: vec3<f32>) -> UlfSeen {
    var o: UlfSeen;
    o.k = 0.0;
    let c = frame.projection * frame.view * vec4<f32>(p, 1.0);
    if (c.w <= 0.05) {
        return o;
    }
    o.uv = vec2<f32>(c.x / c.w * 0.5 + 0.5, 0.5 - c.y / c.w * 0.5);
    if (any(o.uv < vec2<f32>(0.0)) || any(o.uv > vec2<f32>(1.0))) {
        return o;
    }
    let d = depth_at(o.uv);
    if (is_sky(d)) {
        o.k = -1.0;
        return o;
    }
    o.p = world_offset(o.uv, d);
    o.k = 1.0;
    return o;
}
// Whether a point `g` the picture shows (`k`: `ulf_seen`'s) is land of the tile round `ctr`, within `pad` of it.
fn ulf_own(g: vec3<f32>, k: f32, ctr: vec2<f32>, S: f32, pad: f32) -> bool {
    return k > 0.5 && all(abs(g.xz - ctr) <= vec2<f32>(0.5 * S + pad)) && abs(g.y - UL_CLOUD_Y) >= 6.0;
}
// How high the land of a far tile (its middle `ctr`, `S` a side, from the last chunk's low corner) stands, by the game's
// picture alone (its columns are never read). It is one column's own height (the middle's; failing it, one of four
// fixed ones round it), so it is the same from wherever it is looked at: a tile whose height changed as the eye moved
// was seen to change shape. A point of the column is hidden (land is drawn in front of it) or seen through (the sky
// or further land shows where it would be drawn, or land right at it); the column's top is where the one turns into
// the other, bisected between the world's bottom and its top until it is known to within what `hidden` itself can
// tell (a block or two: the depth is a pixel's, and a pixel is wide far off). Four looks, as it was first written,
// left it known to 25 blocks: a tile seen at a low angle then stood at its own height in one frame and at the
// target's in the next. The first look is at the target's height; where a look shows land the next is just over that
// land's height, or just under it if the point was seen through with that land right behind it, so on land that is
// nearly level three or four looks settle it. The height found is taken only where the tile's own land is seen
// there, about as high: just behind the lowest point seen through, or just in front of the highest one hidden (a
// column behind a ridge has neither), and is that land's own height. A column off to a side of the picture, behind
// the eye or wholly over its top is not read (where it leaves the picture is not where its land is). No column to be
// read: the land at the picture's edge nearest where the tile stood, or the sight line over what hides it if that is
// lower. A column with only the sky on it, top to bottom: under -1e8, the tile was never drawn.
fn ulf_far_top(ctr: vec2<f32>, S: f32, ro: vec3<f32>) -> f32 {
    let zero = i32(frame.resolution.x < 0.0);
    let gy = ul_mid().y;
    var fall = gy;
    var tried = 0;
    var known = false;
    for (var ci = 0; ci < 6 + zero; ci = ci + 1) {
        if (tried >= 1) {
            break;
        }
        let on = f32(i32(ci > 0));
        var c = ctr + 0.3 * S * on * vec2<f32>(select(-1.0, 1.0, (ci & 1) == 1), select(-1.0, 1.0, ci > 2));
        if (ci == 5) {
            // (all five off the picture, a tile at the picture's edge: the column of it nearest the line the eye looks along)
            let fw = (frame.inverse_view * vec4<f32>(0.0, 0.0, -1.0, 0.0)).xz;
            let f = fw / max(length(fw), 1.0e-4);
            c = clamp(ro.xz + f * max(dot(ctr - ro.xz, f), 0.0), ctr - 0.5 * S + 0.5, ctr + 0.5 * S - 0.5);
        }
        var lo = ULF_YLO;
        var hi = 330.0;
        var bad = false;
        var hidden = false;
        // (what the lowest point seen through showed behind it, and what hid the highest point hidden: the land, and
        // `ulf_seen`'s word on it)
        var land_hi = vec3<f32>(0.0);
        var k_hi = 0.0;
        var land_lo = vec3<f32>(0.0);
        var k_lo = 0.0;
        // (how far under a surface a point must be to count as hidden, in height: `tol` along the line of sight)
        var slop = 0.0;
        var guide = 4;
        var pointed = false;
        var h = gy;
        for (var i = 0; i < 10 + zero; i = i + 1) {
            let q = ulf_seen(vec3<f32>(c.x, h, c.y) - ro);
            let dp = length(vec3<f32>(c.x, h, c.y) - ro);
            let tol = 1.5 + 0.004 * dp;
            var hid = false;
            if (q.k > 0.5) {
                hid = length(q.p) < dp - tol && abs(q.p.y + ro.y - UL_CLOUD_Y) >= 6.0;
            } else if (q.k == 0.0) {
                // (off the picture: under its foot the point is under what is seen, over its top over it; to a side,
                // or behind the eye: not this column)
                if (q.uv.y > 1.0) {
                    hid = true;
                } else if (q.uv.y >= 0.0) {
                    bad = true;
                    break;
                }
            }
            let g = q.p + ro;
            slop = tol * abs(ro.y - h) / max(dp, 1.0);
            if (hid) {
                lo = h;
                hidden = true;
                land_lo = g;
                k_lo = q.k;
            } else {
                hi = h;
                land_hi = g;
                k_hi = q.k;
            }
            if (hi - lo < 1.1 + slop || (!hid && h < ULF_YLO + 1.0)) {
                break;
            }
            // (where to look next: half way, or where the look just made points. Land seen, behind the point or in
            // front of it: just over that land's height; or, the point seen through with land behind it as high as
            // itself, or with the sky behind it after such a pointer, just under it. The sky behind the first: the
            // world's bottom, and the sky there too is a column never drawn)
            let was = h;
            h = 0.5 * (lo + hi);
            if (i == 0 && q.k < -0.5) {
                h = ULF_YLO + 0.5;
            } else if (guide > 0) {
                var want = was - slop - 1.0;
                if (q.k > 0.5 && abs(g.y - UL_CLOUD_Y) >= 6.0) {
                    want = g.y + 0.5;
                    if (!hid && abs(g.y - was) < 2.5) {
                        want = min(g.y, was) - slop - 1.0;
                    }
                } else if (hid || !pointed) {
                    want = lo;
                }
                if (want > lo && want < hi) {
                    h = want;
                    guide = guide - 1;
                    pointed = true;
                } else {
                    pointed = false;
                }
            }
        }
        if (bad) {
            continue;
        }
        if (!hidden) {
            if (k_hi != 0.0) {
                return -1.0e9;
            }
            // (all of it over the picture's top: not known)
            continue;
        }
        // (one column on the picture is read; if what hides it is not the tile's own, the others are hidden too)
        tried = tried + 1;
        if (hi - lo < 1.1 + slop) {
            if (ulf_own(land_hi, k_hi, ctr, S, 8.0) && abs(land_hi.y - hi) < 3.0) {
                return clamp(land_hi.y, lo, hi + 1.0);
            }
            if (ulf_own(land_lo, k_lo, ctr, S, 8.0) && abs(land_lo.y - lo) < 3.0 + slop) {
                // (the sky or other land behind its top: the tile's own land just in front of the point under it)
                return clamp(land_lo.y, lo, hi + 1.0);
            }
        }
        // (seen through from there up, on the picture: the sight line over what hides it. A point over the picture's
        // top says nothing: where the column leaves the picture is not where its land is)
        if (k_hi != 0.0) {
            fall = min(fall, hi);
            known = true;
        }
    }
    if (!known) {
        // (none of its columns on the picture, a tile that stood over its top or off to a side and has fallen into it:
        // as high as the land at the picture's edge nearest where it stood, which is the nearest land to it that is seen)
        let cl = frame.projection * frame.view * vec4<f32>(vec3<f32>(ctr.x, gy, ctr.y) - ro, 1.0);
        if (cl.w > 0.05) {
            let uv = clamp(vec2<f32>(cl.x / cl.w * 0.5 + 0.5, 0.5 - cl.y / cl.w * 0.5), vec2<f32>(0.002), vec2<f32>(0.998));
            let d = depth_at(uv);
            if (!is_sky(d)) {
                let y = world_offset(uv, d).y + ro.y;
                if (abs(y - UL_CLOUD_Y) >= 6.0) {
                    fall = y;
                }
            }
        }
    }
    return fall;
}
// A colour of the table's (0xBBGGRR), as the game's picture holds colours.
fn ulf_rgb(w: u32) -> vec3<f32> {
    return vec3<f32>(vec3<u32>(w, w >> 8u, w >> 16u) & vec3<u32>(255u)) / 255.0;
}
fn ulf_565(c: u32) -> vec3<f32> {
    return vec3<f32>(f32((c >> 11u) & 31u) / 31.0, f32((c >> 5u) & 63u) / 63.0, f32(c & 31u) / 31.0);
}
// What the game tints material `m`'s face by (a grassy block's top by the chunk's grass tint, leaves by its foliage
// tint: `tints`, 5-6-5 each, 0 the plain ones).
fn ulf_tint(m: u32, top: bool, tints: u32) -> vec3<f32> {
    let a = mod_data[ULF_MAT + 4u * m];
    let tint = (a >> 27u) & 3u;
    if (tint == 1u && (top || ((a >> 24u) & 7u) != 4u)) {
        if ((tints & 0xFFFFu) == 0u) {
            return vec3<f32>(0.569, 0.741, 0.349);
        }
        return ulf_565(tints & 0xFFFFu);
    }
    if (tint == 2u) {
        if ((tints >> 16u) == 0u) {
            return vec3<f32>(0.467, 0.671, 0.184);
        }
        return ulf_565(tints >> 16u);
    }
    return vec3<f32>(1.0);
}
// The tint the game gives material `m`'s texture whatever the biome: spruce leaves' (34) and birch leaves' (35), whose
// textures are grey (their middling colours have it in already: sh_land.rs's MATS).
fn ulf_fixed(m: u32) -> vec3<f32> {
    if (m == 34u) {
        return vec3<f32>(0.380, 0.600, 0.380);
    }
    if (m == 35u) {
        return vec3<f32>(0.502, 0.655, 0.333);
    }
    return vec3<f32>(1.0);
}
// Material `m`'s middling colour on a block's top (`top`) or its side (leaves: one colour all round).
fn ulf_mat(m: u32, top: bool, tints: u32) -> vec3<f32> {
    let a = mod_data[ULF_MAT + 4u * m];
    var w = a;
    if (!top && ((a >> 24u) & 7u) != 1u) {
        w = mod_data[ULF_MAT + 4u * m + 1u];
    }
    return ulf_rgb(w) * ulf_tint(m, top, tints);
}
// Material `m`'s face at `st` on it: the game's own texture close to (`lod`: the mip level its texels are seen at),
// its middling colour far off and where the game gave none. w: how much of it is the middling colour.
fn ulf_face(m: u32, top: bool, tints: u32, st: vec2<f32>, lod: f32) -> vec4<f32> {
    let avg = ulf_mat(m, top, tints);
    let w = mod_data[ULF_MAT + 4u * m + select(3u, 2u, top)];
    if (w == 0u || lod > 3.5) {
        return vec4<f32>(avg, 1.0);
    }
    let lv = clamp(lod, 0.0, f32(textureNumLevels(block_sprites) - 1));
    let t = textureSampleLevel(block_sprites, block_sampler, st, i32(w >> 2u), lv);
    var c = t.rgb * ulf_tint(m, top, tints) * ulf_fixed(m);
    // (a cut-out texture's clear texels, leaves': what is behind them, dark)
    if ((w & 2u) != 0u && t.a < 0.5) {
        c = avg * 0.38;
    }
    let k = smoothstep(2.4, 3.5, lod);
    return vec4<f32>(mix(c, avg, k), k);
}
// The bare side of the land at block `b` (the world's; `bs` blocks a side far off): `dep` blocks under its column's
// ground, whose top block is material `m`; `st` where on the block's face, `lod` as `ulf_face`'s.
fn ulf_strata(b: vec3<f32>, dep: f32, m: u32, tints: u32, st: vec2<f32>, lod: f32, bs: f32) -> vec3<f32> {
    let h = fh31(b);
    let h2 = fh31(b.zxy + 91.0);
    let kind = (mod_data[ULF_MAT + 4u * m] >> 24u) & 7u;
    // (12 stone; 2 earth, 14 andesite, 15 diorite, 16 granite, 17 tuff, 18 deepslate, 20 gravel, 44 bedrock, 49 and
    // 50 sandstone: strike/sh_land.rs's MATS)
    var sm = 12u;
    var mul = vec3<f32>(1.0);
    var top = false;
    if (b.y < -63.5 + 4.0 * h2 * h2) {
        // (bedrock: the bottom layer, and fewer of it each layer up)
        sm = 44u;
    } else if (dep < bs - 0.5) {
        // (its top block: far off, where a block stands for several, a grass block's side is the grass over it)
        sm = m;
        if (kind == 4u && bs > 1.5) {
            top = true;
            mul = vec3<f32>(0.92);
        }
    } else if (dep < 3.5 + 1.5 * fh21(b.xz)) {
        // (the soil under it: earth under grass and snow, its own stuff under sand, gravel and stone)
        sm = m;
        if (kind == 4u || m == 2u || m == 3u || m == 5u || m == 10u || m == 27u || kind == 3u) {
            sm = 2u;
        }
    } else {
        // (the rock: stone with beds and pockets of other stone, deepslate from a ragged line a little over 0, tuff in it)
        let n = fvnoise3(b * vec3<f32>(0.09, 0.17, 0.09) + 13.0);
        let n2 = fvnoise3(b * 0.045 + 57.0);
        if (b.y < 8.0 * h2 - 0.5) {
            sm = select(18u, 17u, n > 0.7);
        } else if ((m == 21u || m == 22u) && dep < 8.0) {
            sm = select(50u, 49u, m == 21u);
        } else if (n > 0.69) {
            sm = select(select(16u, 15u, n2 > 0.5), 14u, n2 > 0.62);
            if (n2 < 0.36) {
                sm = select(20u, 2u, n2 < 0.27);
            }
        }
        // (ores: a block here and there, darker or warmer)
        if (bs < 1.5 && h < 0.035) {
            mul = select(vec3<f32>(1.12, 0.98, 0.84), vec3<f32>(0.62), h < 0.02);
        }
        // (caves cut through: dark mouths, lava lying in the deepest)
        if (dep > 7.0 && fvnoise3(b * vec3<f32>(0.06, 0.11, 0.06) + 211.0) > 0.78) {
            if (b.y < -54.0 && bs < 3.0) {
                return vec3<f32>(1.0, 0.45, 0.1) * (0.85 + 0.3 * h);
            }
            mul = mul * 0.3;
        }
    }
    let f = ulf_face(sm, top, tints, st, lod);
    var c = f.rgb * mul;
    // (without its texture, a grass block's side is earth with the grass hanging over it)
    if (!top && kind == 4u && sm == m && dep < 0.5 && st.y < 0.2 + 0.14 * h2) {
        c = mix(c, ulf_mat(m, true, tints) * 0.92, f.w);
    }
    return c * (1.0 + 2.0 * f.w * (f32(mod_data[ULF_MAT + 4u * sm + 1u] >> 24u) / 255.0) * (h - 0.5) / sqrt(bs));
}

// One tile (`cell` of level `lvl`, `S` blocks a side, from the last chunk's low corner) `s` seconds into its fall
// (`rising`: that far from being back in place, the fall played backwards), met by the ray `ro` + `rd` (from that
// corner) nearer than `tmax`. `data`: where its columns are (0 none: a plain prism; 1: a far tile, its top from the
// game's picture). `pix`: how many blocks a pixel is across, a block off.
fn ulf_tile(cell: vec2<i32>, lvl: i32, S: f32, s: f32, rising: bool, data: u32, ro: vec3<f32>, rd: vec3<f32>, tmax: f32, pix: f32) -> UlHit {
    let miss = UlHit(vec3<f32>(0.0), 1.0e9, 0.0);
    let zero = i32(frame.resolution.x < 0.0);
    let lo = vec2<f32>(cell) * S;
    let ctr = lo + 0.5 * S;
    let gy = ul_mid().y;
    let has = data >= ULF_COLS;
    let far = data == 1u;
    var top = gy;
    var tints = 0u;
    // (a far tile's top: the land on the picture its colour is taken from, and where on the picture: the last look
    // that found the tile's own land; x under 0: none did)
    var seen_p = vec3<f32>(0.0);
    var at = vec2<f32>(-1.0);
    // (the box a hair over its highest top, so a ray coming in by the top is over every column)
    var slack = 0.02;
    if (has) {
        top = f32(mod_data[data] & 511u) - 64.0;
        tints = mod_data[data + 1u];
    } else if (far) {
        // (how high it stood, by the picture; none of it there: it was never drawn)
        top = ulf_far_top(ctr, S, ro);
        if (top < -1.0e8) {
            return miss;
        }
        // (its box as high as the world: whatever stands on it is inside)
        slack = 330.0 - top;
    }
    // how it has moved: down, and tipped about its middle, its top outward (each its own way and rate), from rest
    // (a far tile turns about a point set by the target's height, not by its own as read off the picture: how it
    // moves never depends on that reading)
    let mtop = select(top, gy, far);
    let half = 0.5 * (mtop - ULF_YLO);
    let pv = vec3<f32>(ctr.x, mtop - half, ctr.y);
    let salt = u32(lvl) * 16u;
    let h1 = ul_h(cell.x, cell.y, salt + 9u);
    let h2 = ul_h(cell.x, cell.y, salt + 10u);
    let h3 = ul_h(cell.x, cell.y, salt + 11u);
    var phi = (h2 - 0.5) * 2.4;
    if (h3 < 0.15) {
        phi = h2 * 6.2832;
    }
    let n0 = normalize(ctr - 8.0 + vec2<f32>(1.0e-3, 0.0));
    let nn = vec2<f32>(n0.x * cos(phi) - n0.y * sin(phi), n0.x * sin(phi) + n0.y * cos(phi));
    let ax = vec3<f32>(nn.y, 0.0, -nn.x);
    let th_end = min(0.12 + 0.14 * h1, (ULF_REACH - 2.0) / max(max(half, top - pv.y), 8.0));
    let tk = 0.7;
    let th = th_end * (s - tk * (1.0 - exp(-s / tk))) / (UL_FALL - tk * (1.0 - exp(-UL_FALL / tk)));
    let drop = ul_drop(s);
    // (the ray in the tile's own frame, as it stood)
    let cs = cos(th);
    let sn = sin(th);
    let o1 = ro + vec3<f32>(0.0, drop, 0.0) - pv;
    let ol = pv + o1 * cs - cross(ax, o1) * sn + ax * dot(ax, o1) * (1.0 - cs);
    var dl = rd * cs - cross(ax, rd) * sn + ax * dot(ax, rd) * (1.0 - cs);
    dl = vec3<f32>(select(dl.x, 1.0e-6, abs(dl.x) < 1.0e-6), select(dl.y, 1.0e-6, abs(dl.y) < 1.0e-6), select(dl.z, 1.0e-6, abs(dl.z) < 1.0e-6));
    let inv = 1.0 / dl;
    let t0 = (vec3<f32>(lo.x, ULF_YLO, lo.y) - ol) * inv;
    let t1 = (vec3<f32>(lo.x + S, top + slack, lo.y + S) - ol) * inv;
    let tn = min(t0, t1);
    let tf = max(t0, t1);
    let te = max(max(tn.x, tn.y), tn.z);
    let tx = min(min(tf.x, tf.y), tf.z);
    if (tx <= max(te, 0.0) || te >= tmax) {
        return miss;
    }
    // (the face it comes in by: 0 a side across x, 2 across z, 1 the top, 3 the foot)
    var face = 1;
    if (tn.x >= tn.y && tn.x >= tn.z) {
        face = 0;
    } else if (tn.z >= tn.y) {
        face = 2;
    } else if (dl.y > 0.0) {
        face = 3;
    }
    var tc = max(te, 0.0);
    // what it meets: `part` 0 the ground's side, 1 the ground's top, 2 the side of what stands on it, 3 its top, 4
    // the underside of a crown; `yg` the ground's top there; `mt`, `mg` the two materials
    var part = 0;
    var yg = top;
    var yt = top;
    var mt = 1u;
    var mg = 1u;
    var wood = 0u;
    var crown = 0.0;
    var trunk = false;
    var lit = vec3<f32>(-1.0);
    if (has) {
        let pe = ol + dl * tc;
        var cx = clamp(i32(floor(pe.x - lo.x)), 0, 15);
        var cz = clamp(i32(floor(pe.z - lo.y)), 0, 15);
        let sx = select(-1, 1, dl.x > 0.0);
        let sz = select(-1, 1, dl.z > 0.0);
        var tmx = (lo.x + f32(cx + select(0, 1, dl.x > 0.0)) - ol.x) * inv.x;
        var tmz = (lo.y + f32(cz + select(0, 1, dl.z > 0.0)) - ol.z) * inv.z;
        var yin = pe.y;
        var found = false;
        for (var it = 0; it < 34 + zero; it = it + 1) {
            let w = mod_data[data + 2u + u32(cz * 16 + cx)];
            yt = f32(w & 511u) - 64.0;
            yg = yt - f32((w >> 9u) & 31u);
            crown = f32((w >> 26u) & 7u);
            trunk = ((w >> 29u) & 1u) == 1u;
            let yb = select(yg, yt - crown, crown > 0.0 && !trunk);
            let tout = min(min(tmx, tmz), tx);
            let yout = ol.y + dl.y * tout;
            if (yin <= yg || (yt > yg && yin <= yt && yin >= yb)) {
                part = select(2, 0, yin <= yg);
                found = true;
            } else if (yin > yt) {
                if (yout < yt) {
                    tc = (yt - ol.y) * inv.y;
                    part = select(3, 1, yt <= yg);
                    face = 1;
                    found = true;
                }
            } else if (yout <= yg) {
                tc = (yg - ol.y) * inv.y;
                part = 1;
                face = 1;
                found = true;
            } else if (yout >= yb) {
                tc = (yb - ol.y) * inv.y;
                part = 4;
                face = 3;
                found = true;
            }
            if (found) {
                mt = (w >> 14u) & 63u;
                mg = (w >> 20u) & 63u;
                wood = w >> 30u;
                break;
            }
            if (tout >= tx) {
                break;
            }
            if (tmx < tmz) {
                cx = cx + sx;
                tc = tmx;
                tmx = tmx + abs(inv.x);
                face = 0;
            } else {
                cz = cz + sz;
                tc = tmz;
                tmz = tmz + abs(inv.z);
                face = 2;
            }
            if (cx < 0 || cx > 15 || cz < 0 || cz > 15) {
                break;
            }
            yin = ol.y + dl.y * tc;
        }
        // (the eye inside it, as the player's is who falls with their own chunk: seen through)
        if (!found || tc <= 0.0) {
            return miss;
        }
    } else {
        // its top by the picture (a far tile: the land seen where a point of its top stood, twice over, is how high it
        // is there), or flat
        var h = top;
        if (far) {
            for (var i = 0; i < 3 + zero; i = i + 1) {
                var tp = tc;
                if (dl.y < -1.0e-4) {
                    tp = clamp((h - ol.y) * inv.y, tc, tx);
                }
                let pp = ol + dl * tp;
                let q = ulf_seen(vec3<f32>(pp.x, h, pp.z) - ro);
                let g = q.p + ro;
                if (q.k < 0.5 || any(abs(g.xz - ctr) > vec2<f32>(0.5 * S + 1.5)) || abs(g.y - UL_CLOUD_Y) < 6.0) {
                    break;
                }
                at = q.uv;
                seen_p = g;
                if (i < 2) {
                    h = min(g.y, top + slack);
                }
            }
        }
        let pe = ol + dl * tc;
        var side = pe.y <= h + 0.01;
        // (how far along the ray it meets land that does not lie under it: under 0, none such)
        var rise = -1.0;
        if (far && side && te > 0.0 && (face == 0 || face == 2)) {
            // (a far tile's bare side stands only where the picture has land: a point of it that is seen through on the
            // picture, where it stood (the sky, or land further off, shows there), is in the air at the tile's edge, and
            // what was found higher than it stands further in, a tree or a rise. No wall is drawn up to that; the ray
            // goes on to the land under it: as high as what is seen behind that point if that is the tile's own)
            let qe = ulf_seen(pe - ro);
            let de = length(pe - ro);
            let ge = qe.p + ro;
            if (qe.k < -0.5 || (qe.k > 0.5 && (length(qe.p) >= de - (1.5 + 0.004 * de) || abs(ge.y - UL_CLOUD_Y) < 6.0))) {
                side = false;
                var under = top < pe.y - 0.02;
                h = min(top, pe.y - 0.02);
                if (ulf_own(ge, qe.k, ctr, S, 1.5)) {
                    h = min(ge.y, pe.y - 0.02);
                    at = qe.uv;
                    seen_p = ge;
                    under = true;
                    // (that land no lower than the point: a slope rising behind the tile's edge, seen from below. The
                    // ray meets it where it passes nearest it)
                    if (ge.y > pe.y - 0.02) {
                        rise = dot(ge - ol, dl);
                    }
                }
                if (dl.y < -1.0e-4 && rise < 0.0) {
                    let pp = ol + dl * clamp((h - ol.y) * inv.y, tc, tx);
                    let q = ulf_seen(vec3<f32>(pp.x, h, pp.z) - ro);
                    let g = q.p + ro;
                    if (ulf_own(g, q.k, ctr, S, 1.5)) {
                        at = q.uv;
                        seen_p = g;
                        h = min(g.y, pe.y - 0.02);
                        under = true;
                    }
                }
                // (nothing of the tile's own found under it, and the tile's height is no lower: no telling where its
                // land is under this ray, and nothing is drawn for one right here at its edge)
                if (!under) {
                    return miss;
                }
            }
        }
        yg = h;
        yt = h;
        // (a far tile's land that stands higher than its box, met from above: its top there, not a cut through it)
        let lid = far && side && face == 1 && at.x >= 0.0;
        if (side && !lid) {
            if (te <= 0.0) {
                return miss;
            }
            part = 0;
        } else if (lid || (rise > tc && rise <= tx) || (dl.y < -1.0e-4 && (h - ol.y) * inv.y <= tx)) {
            if (lid) {
                if (te <= 0.0) {
                    return miss;
                }
            } else if (rise > tc && rise <= tx) {
                tc = rise;
            } else {
                tc = (h - ol.y) * inv.y;
            }
            part = 1;
            face = 1;
            if (at.x >= 0.0) {
                lit = textureSampleLevel(scene_color, nearest_sampler, at, 0.0).rgb;
            }
        } else {
            return miss;
        }
    }
    if (tc >= tmax) {
        return miss;
    }
    // ---- its colour there ----
    let p = ol + dl * tc;
    let dist = tc;
    // (a little into the block it lies on, as the pass names a pixel's block: from the last chunk's low corner, a
    // multiple of 16 blocks, so every block and every cell of blocks is where it is in the world, and exact however
    // far out the world is; the world's own numbers have no fractions left five million blocks out)
    let pin = p + dl * (0.02 + dist * 0.0004);
    // (blocks stand for more of themselves far off, so nothing shimmers: `cell` blocks a side)
    let bs = exp2(clamp(ceil(log2(max(pix * dist * 1.6, 1.0))), 0.0, 6.0));
    let b = floor(pin / bs) * bs;
    let hb = fh31(b + 7.0);
    var c = vec3<f32>(0.0);
    let fall_back = mod_data[UL_LAND + 1u];
    // (where on its block's face: across it, and down it)
    var st = fract(pin.xz);
    if (face == 0) {
        st = vec2<f32>(fract(pin.z), 1.0 - fract(pin.y));
    } else if (face == 2) {
        st = vec2<f32>(fract(pin.x), 1.0 - fract(pin.y));
    }
    let lod = log2(max(16.0 * pix * dist, 1.0e-3));
    // (how much of it is a middling colour, not the game's texture: that much it varies by the block, and has a grain)
    var plain = 1.0;
    var vary = 0.15;
    if (lit.x >= 0.0) {
        c = lit;
        plain = 0.0;
    } else if (part == 0) {
        c = ulf_strata(b, yg - 1.0 - b.y, mg, tints, st, lod, bs);
        vary = 0.0;
    } else if (!has) {
        c = select(vec3<f32>(0.33, 0.43, 0.2), ulf_rgb(fall_back), (fall_back >> 24u) != 0u);
    } else {
        // (a top: the ground's, or what stands on it; or that thing's side: a crown's leaves, the trunk under them
        // in its own wood, water, snow)
        var m = select(mt, mg, part == 1);
        if ((part == 2 || part == 4) && trunk && p.y < yt - crown) {
            m = select(select(select(32u, 30u, wood == 2u), 29u, wood == 1u), 28u, wood == 0u);
        }
        let f = ulf_face(m, part == 1 || part == 3, tints, st, lod);
        c = f.rgb;
        plain = f.w;
        vary = f32(mod_data[ULF_MAT + 4u * m + 1u] >> 24u) / 255.0;
    }
    c = c * (1.0 + 2.0 * vary * plain * (hb - 0.5) / sqrt(bs));
    // (a block's own grain, close to)
    let grain = saturate(1.6 - pix * dist * 20.0) * plain;
    if (grain > 0.0) {
        c = c * (1.0 + 0.13 * grain * (fh31(floor(pin * 16.0)) - 0.5));
    }
    var nrm = vec3<f32>(0.0, 1.0, 0.0);
    if (lit.x < 0.0) {
        // (lit as the game lights a block's faces, by the day)
        let shade = select(select(select(0.5, 0.8, face == 2), 0.6, face == 0), 1.0, face == 1);
        let day = smoothstep(-0.12, 0.2, frame.sun.y);
        c = c * shade * mix(vec3<f32>(0.2, 0.21, 0.34), vec3<f32>(1.0), day);
    }
    if (face == 0) {
        nrm = vec3<f32>(1.0, 0.0, 0.0);
    } else if (face == 2) {
        nrm = vec3<f32>(0.0, 0.0, 1.0);
    }
    // (the look the pass gave it before it let go: the missing texture and its border's line, shed a block at a time
    // as it starts to move; put back on as it rises into place)
    let k = 1.0 - smoothstep(0.0, select(ULF_SKIN, 1.1, rising), s);
    if (k > 0.0) {
        let mc = 0.5 * exp2(ceil(log2(max(dist / 56.0, 1.0))));
        // (on a far tile's top the missing texture lies as it lay on that land before it let go: at the land the
        // picture showed (the face in front of it, where that was seen through a hole in leaves: `ul_hole`), on the
        // face of it the point lies on)
        var spin = pin;
        var snrm = nrm;
        if (lit.x >= 0.0) {
            // (that land as the pixel there has it: the depth at the pixel's own middle)
            let mid_uv = (floor(at * frame.resolution.xy) + 0.5) * frame.resolution.zw;
            let mid_d = depth_at(mid_uv);
            var gd = seen_p - ro;
            if (!is_sky(mid_d)) {
                gd = world_offset(mid_uv, mid_d);
            }
            var g_far = length(gd);
            let fk = ul_hole(mid_uv, mid_d, g_far);
            if (fk < 1.0 && all(abs(ro.xz + gd.xz * fk - ctr) <= vec2<f32>(0.5 * S + 1.5))) {
                gd = gd * fk;
                g_far = g_far * fk;
            }
            spin = ro + gd + gd / max(g_far, 1.0e-3) * (0.02 + g_far * 0.0004);
            snrm = ul_face_of(ro + gd, g_far, nrm);
        }
        if (fh31(floor(spin / max(2.0 * mc, 1.0)) + 3.0) < k * 1.001) {
            c = ul_missing(spin, snrm, mc) * clamp(luminance(c) * 2.2, 0.45, 1.25);
        }
        let f = fract(pin.xz / 16.0) * 16.0;
        var e = min(min(f.x, 16.0 - f.x), min(f.y, 16.0 - f.y));
        if (face == 0) {
            e = min(f.y, 16.0 - f.y);
        } else if (face == 2) {
            e = min(f.x, 16.0 - f.x);
        }
        if (e < max(0.1, dist * 0.0022)) {
            c = mix(c, vec3<f32>(1.0, 0.92, 0.2), 0.9 * k);
        }
    }
    // (into the abyss: out of the light as it sinks under the brink, darker the further down, its foot first, and
    // gone only at the last, so the eye can follow it down)
    let e = drop * (1.0 + 0.3 * saturate((top - p.y) / 128.0));
    c = c * mix(1.0, 0.82, smoothstep(1.0, 14.0, drop)) * mix(1.0, 0.36, smoothstep(10.0, 185.0, e));
    return UlHit(c, tc, 1.0 - smoothstep(125.0, 208.0, e));
}

// The falling land the unit ray `rd` from the camera (`ul_lcam()`) meets nearer than `tmax` blocks, at strike second `t`.
// `seen`: how far along the ray the game's own picture has something (1e9: the sky).
// Called outside uniform control flow: sample with textureSampleLevel only.
fn ulf_fall(rd: vec3<f32>, tmax: f32, seen: f32, t: f32) -> UlHit {
    var hit = UlHit(vec3<f32>(0.0), 1.0e9, 0.0);
    if (!ulf_ready() || t < UL_SWEEP0 - 0.3 || t > UL_RELOAD + UL_RELOAD_LEN + 0.5) {
        return hit;
    }
    let zero = i32(frame.resolution.x < 0.0);
    let cc = ul_cc();
    // (from the last chunk's low corner: small numbers)
    let ro = ul_lcam();
    let real_back = mod_data[2] == 0u;
    let pix = 2.0 / (frame.projection[1][1] * frame.resolution.y);
    // the ray's stretch between the heights anything falling can be at
    let ylo = ULF_YLO - ul_drop(UL_FALL) - 24.0;
    let yhi = 330.0;
    var ya = 0.0;
    var yb = tmax;
    if (abs(rd.y) > 1.0e-5) {
        let a = (ylo - ro.y) / rd.y;
        let b = (yhi - ro.y) / rd.y;
        ya = max(min(a, b), 0.0);
        yb = min(max(a, b), tmax);
    } else if (ro.y < ylo || ro.y > yhi) {
        return hit;
    }
    if (ya >= yb) {
        return hit;
    }
    // (over the land: from the last chunk's middle; along the ray's longer axis `m` and across it `n`)
    let p0 = ro.xz - 8.0;
    let aa = dot(rd.xz, rd.xz);
    let bb = dot(p0, rd.xz);
    let c0 = dot(p0, p0);
    let mx = abs(rd.x) >= abs(rd.z);
    let rom = select(ro.z, ro.x, mx);
    let ron = select(ro.x, ro.z, mx);
    let rdn = select(rd.x, rd.z, mx);
    var rdm = select(rd.z, rd.x, mx);
    if (abs(rdm) < 1.0e-5) {
        rdm = select(-1.0e-5, 1.0e-5, rdm >= 0.0);
    }
    let sg = select(-1.0, 1.0, rdm > 0.0);
    let ixz = 1.0 / vec2<f32>(select(rd.x, 1.0e-6, abs(rd.x) < 1.0e-6), select(rd.z, 1.0e-6, abs(rd.z) < 1.0e-6));
    // (the nearest levels first: from inside the land the chunks, from far outside the big tiles)
    let inside = c0 < 480.0 * 480.0;
    var col = vec3<f32>(0.0);
    var trans = 1.0;
    for (var li = 0; li < 4 + zero; li = li + 1) {
        let lvl = select(3 - li, li, inside);
        let band = ulf_band(lvl, t, real_back);
        if (band.y < band.x) {
            continue;
        }
        let S = 16.0 * f32(1 << u32(lvl));
        let pad = 0.71 * S + ULF_REACH;
        let rhi = band.y * 16.0 + pad;
        let rlo = max(band.x * 16.0 - pad, 0.0);
        // (the ray's stretch within the ring: in to its outer edge, and the hole in its middle)
        var ta = ya;
        var tb = yb;
        var h0 = 1.0;
        var h1 = 0.0;
        if (aa > 1.0e-8) {
            let disc = bb * bb - aa * (c0 - rhi * rhi);
            if (disc <= 0.0) {
                continue;
            }
            let sq = sqrt(disc);
            ta = max(ta, (-bb - sq) / aa);
            tb = min(tb, (-bb + sq) / aa);
            let dh = bb * bb - aa * (c0 - rlo * rlo);
            if (dh > 0.0) {
                h0 = (-bb - sqrt(dh)) / aa;
                h1 = (-bb + sqrt(dh)) / aa;
            }
        } else if (c0 > rhi * rhi || c0 < rlo * rlo) {
            continue;
        }
        // (nothing of this level nearer than what a ray has already met, solid: the walk stops only at what lies
        // wholly behind that, never at the first slab or level with a hit: a tipped tile reaches over its neighbour's
        // ground, and a slab or a level further along the walk can hold the nearer of two)
        if (ta >= tb || (trans < 0.02 && ta >= hit.d)) {
            continue;
        }
        // slab by slab along the longer axis, each widened by a tipped tile's reach; in each the tiles the ray passes
        // within that reach of
        let ka = i32(floor((rom + rdm * ta - sg * ULF_REACH) / S));
        let kb = i32(floor((rom + rdm * tb + sg * ULF_REACH) / S));
        let n = min(abs(kb - ka) + 1, 48 + zero);
        for (var q = 0; q < n; q = q + 1) {
            let k = ka + q * i32(sg);
            let e0 = (f32(k) * S - ULF_REACH - rom) / rdm;
            let e1 = (f32(k + 1) * S + ULF_REACH - rom) / rdm;
            let s0 = max(min(e0, e1), ta);
            let s1 = min(max(e0, e1), tb);
            if (trans < 0.02 && s0 >= hit.d) {
                break;
            }
            if (s0 >= s1 || (s0 > h0 && s1 < h1)) {
                continue;
            }
            let n0 = ron + rdn * s0;
            let n1 = ron + rdn * s1;
            let ja = i32(floor((min(n0, n1) - ULF_REACH) / S));
            let jb = i32(floor((max(n0, n1) + ULF_REACH) / S));
            let m = min(jb - ja + 1, 7 + zero);
            for (var r = 0; r < m; r = r + 1) {
                let j = select(jb - r, ja + r, rdn >= 0.0);
                let cell = select(vec2<i32>(j, k), vec2<i32>(k, j), mx);
                let dc = length((vec2<f32>(cell) + 0.5) * S - 8.0) / 16.0;
                if (dc < band.x || dc > band.y) {
                    continue;
                }
                var o = 0u;
                if (lvl == 0) {
                    if (max(abs(cell.x), abs(cell.y)) > ULF_R0) {
                        continue;
                    }
                    o = ULF_D0 + u32((cell.y + ULF_R0) * (2 * ULF_R0 + 1) + cell.x + ULF_R0) * 3u;
                } else {
                    if (min(cell.x, cell.y) < -ULF_QN || max(cell.x, cell.y) >= ULF_QN) {
                        continue;
                    }
                    o = ULF_DN + u32(lvl - 1) * u32(8 * ULF_QN * ULF_QN) + u32((cell.y + ULF_QN) * 2 * ULF_QN + cell.x + ULF_QN) * 2u;
                }
                let wo = mod_data[o];
                if (wo == 0xFFFFFFFFu) {
                    continue;
                }
                // (the table's seconds are the mod's and the land under the pixel goes by the pass's own, `ul_when` worked
                // out again: the two can differ by a hair, and in a frame between them neither the land nor its tile
                // would be drawn. A tile is drawn that hair before it goes and after it is back, standing where it stood)
                var s = t - bitcast<f32>(wo);
                if (s < 0.0 && s > -0.002) {
                    s = 0.0;
                }
                var rising = false;
                if (s < 0.0 || s >= UL_FALL) {
                    var left = bitcast<f32>(mod_data[o + 1u]) - t;
                    if (left <= 0.0 && left > -0.002) {
                        left = 1.0e-6;
                    }
                    if (left <= 0.0 || left >= ULF_RISE) {
                        continue;
                    }
                    s = left * (UL_FALL / ULF_RISE);
                    rising = true;
                }
                // (the room it can be in now, by how long it has been falling: its footprint and the little it has
                // tipped past it, between the heights it has dropped to; most of a slab's tiles are passed by here)
                let rs = 1.5 + (ULF_REACH - 2.0) * s / UL_FALL;
                let a0 = (vec2<f32>(cell) * S - rs - ro.xz) * ixz;
                let a1 = (vec2<f32>(cell) * S + S + rs - ro.xz) * ixz;
                let en = max(max(min(a0.x, a1.x), min(a0.y, a1.y)), ta);
                let ex = min(min(max(a0.x, a1.x), max(a0.y, a1.y)), tb);
                let down = ul_drop(s);
                if (en >= ex || (trans < 0.02 && en >= hit.d) || max(ro.y + rd.y * en, ro.y + rd.y * ex) < ULF_YLO - down - rs || min(ro.y + rd.y * en, ro.y + rd.y * ex) > yhi - down) {
                    continue;
                }
                var data = 1u;
                if (lvl == 0) {
                    data = mod_data[o + 2u];
                }
                // (a tile drawn from the picture is never taken out of the world: the game still draws its land where it
                // stood. A ray whose own pixel shows something beyond the room the tile can be in went through that
                // room over the land as it stood, and goes over it still as it falls, lower: nothing of it to meet.
                // Most rays that cross a far tile's room cross it so, over its top, and none of those has its height
                // found off the picture)
                if (data == 1u && seen > ex + 2.0) {
                    continue;
                }
                let h = ulf_tile(cell, lvl, S, s, rising, data, ro, rd, select(tmax, min(tmax, hit.d), trans < 0.02), pix);
                if (h.a > 0.0) {
                    if (h.d < hit.d) {
                        col = h.col * h.a + col * (1.0 - h.a);
                        hit.d = h.d;
                    } else {
                        col = col + trans * h.a * h.col;
                    }
                    trans = trans * (1.0 - h.a);
                }
            }
        }
    }
    hit.a = 1.0 - trans;
    hit.col = col / max(hit.a, 1.0e-4);
    return hit;
}
