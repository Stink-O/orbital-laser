// The Unloading's void: what is behind the world once it has gone, and the sky's plates falling into it. Joined into
// the pass at unloading.wgsl's `[ul stages]` line; it reads only that file's `[ul shared]` head, and is reached only
// through `ulv_void` and `ulv_plates` (and `ulv_checker`, the sky's missing texture filtered by distance, which
// fs_main may use for the sky's tiles so they and the plates agree far off; and `ulv_sign_over`, the sign's last beat
// in the finale, laid over the sky that is back in front of it).
//
// The void is a place, fixed in the world: the game's chunk grid carried on for ever (a post at every chunk corner,
// coarser posts over finer ones further off, and the grid again on levels far below and above), and in it other
// loaded worlds, small discs of chunks in a ball of their sky's glow, some of them unloading too, and the lights of
// worlds too far to make out; and hanging in it round our world, four signs saying what is going on ("Unloading
// terrain" and a bar), built of the grid's own cells. Everything is found by walking grids along the ray, never by
// looping over what there is.
//
// In step with unloading.wgsl's `[ul shared]`: `ulv_ring` and `ulv_sky_ring` are `ul_when`'s and `ul_sky_when`'s
// schedules turned round (where the front is at a given second: they place the lattice's edge and bound the walk
// over the sky's tiles, with 0.45 s to spare for the tiles' own raggedness), and the plates' walk as the world loads
// back goes by `ul_back` and its inverse `ul_back_d` (and `ulv_rise_d`: which plates have set off). Change the
// schedule's shape there, change these.

// ---- shared by the void and the plates ------------------------------------------------------------------------------
fn ulv_seed() -> u32 {
    return u32(max(seed_v(), 0.0) + 0.5);
}
// The angle a pixel covers.
fn ulv_pa() -> f32 {
    return 2.0 * tan(0.5 * frame.view_params.w) * frame.resolution.w;
}
// The void's own dark, without anything in it: near black overhead, colder and faintly lit far below, a dim band a
// little under level where the levels below crowd together.
fn ulv_base(rd: vec3<f32>) -> vec3<f32> {
    var c = mix(vec3<f32>(0.026, 0.040, 0.082), vec3<f32>(0.007, 0.010, 0.023), pow(saturate(rd.y), 0.45));
    c = mix(c, vec3<f32>(0.024, 0.050, 0.100), smoothstep(0.0, 0.9, -rd.y));
    let b = rd.y + 0.025;
    return c + vec3<f32>(0.012, 0.024, 0.048) * exp(-b * b / 0.003);
}
// How far out (chunks from the last) the land's front is at strike second `tt`, without its raggedness: the inverse of
// `ul_when`. While the world loads back, how far out it has come back.
fn ulv_ring(tt: f32) -> f32 {
    if (tt >= UL_RELOAD) {
        return ul_back_d(tt - UL_BACK_LAND);
    }
    if (tt < UL_SWEEP0) {
        return 1.0e6;
    }
    if (tt < UL_FAR0) {
        return UL_DF + 100.0 * (UL_FAR0 - tt) / (UL_FAR0 - UL_SWEEP0);
    }
    if (tt < UL_T0) {
        return UL_RC * pow(UL_DF / UL_RC, (UL_T0 - tt) / (UL_T0 - UL_FAR0));
    }
    return UL_RC * pow(max(1.0 - (tt - UL_T0) / (UL_T1 - UL_T0), 0.0), UL_P);
}
// The same for the sky's tiles (`ul_sky_when`'s inverse).
fn ulv_sky_ring(tt: f32) -> f32 {
    let x = tt - 0.35;
    if (x < UL_T0) {
        return ulv_ring(x);
    }
    return UL_RC * pow(max(1.0 - (x - UL_T0) / (UL_T1 - 0.9 - UL_T0), 0.0), UL_P);
}

// ---- the lattice: the posts at the chunks' corners ------------------------------------------------------------------
// A post stands at every chunk corner, a heavier one at every fourth, sixteenth, 64th and 256th (of the world's own
// chunk numbers), each kind seen only so far that its posts are never closer than a few pixels. Level by level the
// ray's line over the ground is walked a grid line at a time: at each the one corner nearest it is tried.
const ULV_POSTS_K: f32 = 14.0;
const ULV_LINE: vec3<f32> = vec3<f32>(0.22, 0.42, 0.80);
// `o`: the camera from the last chunk's low corner (blocks, x and z), `cy` its height over the last chunk's ground;
// `rf` how far from the last chunk's middle the world still stands (blocks: no post stands inside it); `far`: nothing
// further than this shows. The light of the posts along the ray.
fn ulv_posts(o_in: vec2<f32>, cy: f32, rd: vec3<f32>, pa: f32, rf: f32, far: f32, t: f32) -> f32 {
    let m = length(rd.xz);
    if (m < 0.02) {
        return 0.0;
    }
    let swap = abs(rd.z) > abs(rd.x);
    var d = rd.xz;
    if (swap) {
        d = d.yx;
    }
    let inv = 1.0 / d.x;
    let sa = sign(d.x);
    let across = abs(d.x) / m;
    let cc = ul_cc();
    // (a post stands only where the world has gone: they come up in a band a little behind the front)
    let r0 = max(rf, 15.0);
    let r1 = r0 * 1.06 + 30.0;
    let kmax = i32(ULV_POSTS_K) + i32(frame.resolution.x < 0.0);
    var acc = 0.0;
    // (the count read as the pass runs, so the levels stay a loop: unrolled, five copies of the walk slow the whole pass)
    let levels = 5 + i32(frame.resolution.x < 0.0);
    for (var l = 0; l < levels; l = l + 1) {
        let n = 1 << u32(2 * l);
        let side = 16.0 * f32(n);
        let shift = 16.0 * vec2<f32>(cc & vec2<i32>(n - 1));
        var o = o_in + shift;
        if (swap) {
            o = o.yx;
        }
        let whole = side * ULV_POSTS_K;
        let reach = min(whole, far);
        let hw = 0.07 * exp2(f32(l));
        let gain = pow(0.8, f32(l));
        let a0 = (floor(o.x / side) + step(0.0, sa)) * side;
        for (var k = 0; k < kmax; k = k + 1) {
            let a = a0 + sa * f32(k) * side;
            let tk = max((a - o.x) * inv, 0.01);
            if (tk > reach) {
                break;
            }
            let b = o.y + d.y * tk;
            let bc = round(b / side) * side;
            // (how far the ray passes from the post, and a pixel's size there; its joints, every fourth of its
            // spacing up and down, are wider than it and never under three pixels)
            let e = abs(b - bc) * across;
            let w = tk * pa;
            let hn = max(3.2 * hw, 1.5 * w);
            if (e < hn + 0.5 * w) {
                let cov = saturate((max(hw, 0.75 * w) - e) / w + 0.5);
                let covn = saturate((hn - e) / w + 0.5);
                var cp = vec2<f32>(a, bc);
                if (swap) {
                    cp = cp.yx;
                }
                cp = cp - shift;
                let outw = cp - vec2<f32>(8.0);
                // (dimmer the further off of its kind's reach, thinner than a pixel dimmer still, and not at arm's length)
                let x = tk / whole;
                let nearest = 1.0 - x * x;
                let fade = nearest * nearest * gain * smoothstep(r0 * r0, r1 * r1, dot(outw, outw)) * smoothstep(2.0, 14.0, tk * m);
                // (a number of its own; two posts in five carry a pulse now and then, running down or up)
                let h0 = fract(dot(cp, vec2<f32>(0.04717986, 0.03561502)));
                let y = cy + rd.y * tk;
                let run = y / side * 0.045 + t * (0.2 - 0.6 * h0) + h0 * 7.0;
                let pulse = smoothstep(0.93, 1.0, 1.0 - abs(fract(run) - 0.5) * 2.0) * step(fract(h0 * 5.3), 0.4);
                let wy = w / m;
                let yy = abs(y - 4.0 * side * round(y / (4.0 * side)));
                let joint = covn * saturate((max(3.2 * hw, 1.5 * wy) - yy) / wy + 0.5) * min(3.2 * hw / (1.5 * w), 1.0);
                acc = acc + (cov * min(hw / (0.75 * w), 1.0) * (1.0 + 2.2 * pulse) + 1.3 * joint) * fade;
            }
        }
    }
    return acc;
}

// ---- the lattice: its levels ----------------------------------------------------------------------------------------
// The lines of one direction of the chunk grid on a level plane, at `x` blocks across them where a pixel covers `fx`
// blocks across them: every 16 blocks, or every 64, 256... where those would be closer than some 56 pixels, one spacing
// fading into the next.
fn ulv_rule(x: f32, fx: f32) -> f32 {
    let lod = max(0.5 * log2(fx * 56.0 / 16.0), 0.0);
    let l0 = floor(lod);
    let f = lod - l0;
    let s0 = 16.0 * exp2(2.0 * l0);
    let s1 = 4.0 * s0;
    let hp = 0.75 * fx;
    let c0 = saturate((hp - abs(x - s0 * round(x / s0))) / fx + 0.5);
    let c1 = saturate((hp - abs(x - s1 * round(x / s1))) / fx + 0.5);
    return max(c0 * (1.0 - f), c1) * (1.0 - smoothstep(4.0, 5.0, lod));
}
// The light of the levels along the ray: the grid drawn again on planes far under the world, each four times as deep as
// the one before, and two high over it. `o` as for the posts, `cy` the camera's height over the last chunk's ground.
fn ulv_levels(o_in: vec2<f32>, cy: f32, rd: vec3<f32>, pa: f32, far: f32) -> f32 {
    let m = max(length(rd.xz), 1.0e-4);
    let hd = rd.xz / m;
    let ay = max(abs(rd.y), 1.0e-4);
    // (a pixel's footprint on a level plane, across each direction of lines, for a ray a block long)
    let fx = pa * sqrt(hd.y * hd.y + hd.x * hd.x / (ay * ay));
    let fz = pa * sqrt(hd.x * hd.x + hd.y * hd.y / (ay * ay));
    let o = o_in + 16.0 * vec2<f32>(ul_cc() & vec2<i32>(255));
    var acc = 0.0;
    let n = 6 + i32(frame.resolution.x < 0.0);
    for (var k = 0; k < n; k = k + 1) {
        // (four below, from 256 under the ground down to 16,384; two above)
        var y = -256.0 * exp2(2.0 * f32(k));
        var gain = pow(0.8, f32(k));
        if (k >= 4) {
            y = UL_SKY_H + 784.0 * exp2(2.0 * f32(k - 4));
            gain = 0.45;
        }
        let tk = (y - cy) / rd.y;
        if (tk > 0.0 && tk < far) {
            let p = o + rd.xz * tk;
            let lum = max(ulv_rule(p.x, fx * tk), ulv_rule(p.y, fz * tk));
            // (dimmer far along it, and where it is seen edge on)
            acc = acc + lum * gain * exp(-tk / (abs(y - cy) * 9.0 + 600.0)) * smoothstep(0.004, 0.03, ay);
        }
    }
    return acc;
}

// ---- other loaded worlds --------------------------------------------------------------------------------------------
// The void is cut into cells this big; one in three or so holds a world: a rough disc of tiles (each a square of chunks)
// some 700 to 1,900 blocks across, strata under it, a dome of its sky's glow over it. Through the strike some of them
// unload, tile by tile from the rim in to one last tile; a few of those load back as ours does; a few load in new.
const ULV_CELL: vec3<f32> = vec3<f32>(9000.0, 4600.0, 9000.0);
const ULV_ISLE_FAR: f32 = 48000.0;
// What tile `g` of world `id` is at strike second `t`: x 1 if it is there, y how long it has been falling (under 0:
// it is not), z a number of its own, w how far out it is of the world's radius.
fn ulv_isle_tile(g: vec2<i32>, id: u32, kind: u32, t0: f32, dur: f32, tr: f32, t: f32) -> vec4<f32> {
    let hg = pcg(bitcast<u32>(g.x) ^ pcg(bitcast<u32>(g.y) ^ id));
    let h1 = f32(hg & 255u) / 255.0;
    let h2 = f32((hg >> 8u) & 255u) / 255.0;
    let x = length(vec2<f32>(g) + 0.5) * tr;
    var there = select(0.0, 1.0, x < 0.8 + 0.22 * h1);
    var fall = -1.0;
    if (kind == 1u || kind == 2u) {
        // (it goes, the rim first; the tile at the middle stays)
        if (g.x != 0 || g.y != 0) {
            let s = t - (t0 + dur * (1.0 - pow(min(x, 1.0), 1.4)) + 0.7 * (h2 - 0.5));
            if (s >= 0.0) {
                fall = s;
                if (s > 1.7) {
                    there = 0.0;
                }
            }
            if (kind == 2u && t >= UL_RELOAD + 0.4 + (UL_RELOAD_LEN - 0.7) * x + 0.2 * h2) {
                there = select(0.0, 1.0, x < 0.8 + 0.22 * h1);
                fall = -1.0;
            }
        }
    } else if (kind == 3u) {
        if (t < t0 + 0.5 * dur * x + 0.3 * h2) {
            there = 0.0;
        }
    }
    return vec4<f32>(there, fall, h2, x);
}
// The land of one world along the ray: `o` the camera from the middle of its top, `rr` its radius, `tl` a tile's side.
// rgb its colour, w how far along the ray (under 0: the ray misses it).
fn ulv_isle_land(o: vec3<f32>, rd: vec3<f32>, rr: f32, tl: f32, id: u32, kind: u32, t0: f32, dur: f32, t: f32, climate: f32, voidc: vec3<f32>, small: f32) -> vec4<f32> {
    let deep = 0.42 * rr;
    let hstep = 0.2 * tl;
    let hbox = 1.06 * rr;
    let iy = 1.0 / select(rd.y, 1.0e-5, abs(rd.y) < 1.0e-5);
    let ih = vec2<f32>(1.0) / select(rd.xz, vec2<f32>(1.0e-5), abs(rd.xz) < vec2<f32>(1.0e-5));
    // (the slab its tiles can be in, falling ones too, and the square round it)
    let ya = (3.0 * hstep - o.y) * iy;
    let yb = (-deep - 0.55 * rr - o.y) * iy;
    let xa = (-hbox - o.xz) * ih;
    let xb = (hbox - o.xz) * ih;
    let lo = min(xa, xb);
    let hi = max(xa, xb);
    let ta = max(max(min(ya, yb), max(lo.x, lo.y)), 0.0);
    let tb = min(max(ya, yb), min(hi.x, hi.y));
    if (ta >= tb) {
        return vec4<f32>(0.0, 0.0, 0.0, -1.0);
    }
    let p = o + rd * (ta + 0.002 * tl);
    var g = vec2<i32>(floor(p.xz / tl));
    let st = vec2<i32>(sign(rd.xz));
    var tm = ((vec2<f32>(g) + step(vec2<f32>(0.0), rd.xz)) * tl - o.xz) * ih;
    let td = abs(tl * ih);
    var tc = ta;
    var ax = 2;
    let off = vec2<f32>(f32(id & 1023u), f32((id >> 10u) & 1023u)) * 0.37;
    let n = 26 + i32(frame.resolution.x < 0.0);
    for (var j = 0; j < n; j = j + 1) {
        let te = min(min(tm.x, tm.y), tb);
        let s = ulv_isle_tile(g, id, kind, t0, dur, tl / rr, t);
        if (s.x > 0.5) {
            // (its land: sea, plain, forest, and the world's own high ground; in steps of height)
            let gf = vec2<f32>(g);
            let biome = fvnoise(gf * 0.23 + off);
            let lift = fvnoise(gf * 0.41 + off.yx + 31.0);
            var top = floor(saturate(lift * 1.7 - 0.35) * 3.99) * hstep;
            var surf = vec3<f32>(0.33, 0.47, 0.19);
            if (biome < 0.3) {
                surf = vec3<f32>(0.12, 0.23, 0.50);
                top = 0.0;
            } else if (biome > 0.62) {
                surf = vec3<f32>(0.16, 0.31, 0.12);
            }
            if (top > 2.5 * hstep) {
                surf = mix(vec3<f32>(0.46, 0.45, 0.44), vec3<f32>(0.84, 0.87, 0.92), step(0.5, climate));
            } else if (biome > 0.45 && biome < 0.62 && climate < 0.3) {
                surf = vec3<f32>(0.68, 0.62, 0.41);
            }
            surf = mix(surf * (0.9 + 0.2 * s.z), vec3<f32>(0.25, 0.37, 0.24), small);
            // (a tile that has let go drops and darkens into the void)
            var gone = 0.0;
            var drop = 0.0;
            if (s.y >= 0.0) {
                let u = s.y / 1.7;
                drop = 0.55 * rr * u * u;
                gone = smoothstep(0.25, 1.0, u);
            }
            top = top - drop;
            let bot = -deep - drop;
            let y0 = o.y + rd.y * tc;
            let y1 = o.y + rd.y * te;
            var th = -1.0;
            var c = vec3<f32>(0.0);
            if (y0 <= top && y0 >= bot) {
                // (its side: grass or water at the lip, earth, stone, the dark stone at the bottom)
                th = tc;
                let dy = (top - y0) / deep;
                c = vec3<f32>(0.20, 0.20, 0.23);
                if (dy < 0.05) {
                    c = surf * 0.85;
                } else if (dy < 0.17) {
                    c = vec3<f32>(0.42, 0.29, 0.18);
                } else if (dy < 0.6) {
                    c = vec3<f32>(0.40, 0.40, 0.42);
                }
                c = c * select(select(0.62, 0.8, ax == 1), 0.7, ax == 2);
            } else if (y0 > top && y1 < top) {
                th = (top - o.y) * iy;
                c = surf;
            } else if (y0 < bot && y1 > bot) {
                // (its underside: the dark stone, tile by tile)
                th = (bot - o.y) * iy;
                c = vec3<f32>(0.15, 0.155, 0.19) * (0.7 + 0.6 * s.z);
            }
            if (th >= 0.0) {
                return vec4<f32>(mix(c, voidc, gone), th);
            }
        }
        if (te >= tb) {
            break;
        }
        if (tm.x < tm.y) {
            g.x = g.x + st.x;
            tm.x = tm.x + td.x;
            ax = 0;
        } else {
            g.y = g.y + st.y;
            tm.y = tm.y + td.y;
            ax = 1;
        }
        tc = te;
    }
    return vec4<f32>(0.0, 0.0, 0.0, -1.0);
}
// The other worlds along the ray from `ro` (the camera from the last chunk's middle), over `base`: rgb what shows, w
// how far off the nearest solid thing is (1e9: nothing).
fn ulv_isles(ro: vec3<f32>, rd: vec3<f32>, t: f32, base: vec3<f32>) -> vec4<f32> {
    let sd = ulv_seed() * 0x9E3779B9u + 0x55u;
    // (the cells' layers lie half a cell up and down from ours: the layer ours is in is the one level with it)
    let lift = vec3<f32>(0.0, 0.5 * ULV_CELL.y, 0.0);
    let pc = (ro + lift) / ULV_CELL;
    var ci = vec3<i32>(floor(pc));
    let st = vec3<i32>(sign(rd));
    let rdi = ULV_CELL / select(rd, vec3<f32>(1.0e-5), abs(rd) < vec3<f32>(1.0e-5));
    var tm = (vec3<f32>(ci) + step(vec3<f32>(0.0), rd) - pc) * rdi;
    let td = abs(rdi);
    var col = base;
    var glow = vec3<f32>(0.0);
    var dist = 1.0e9;
    var tin = 0.0;
    let n = 16 + i32(frame.resolution.x < 0.0);
    for (var i = 0; i < n; i = i + 1) {
        let h = pcg((bitcast<u32>(ci.x) * 73856093u) ^ (bitcast<u32>(ci.y) * 19349663u) ^ (bitcast<u32>(ci.z) * 83492791u) ^ sd);
        // (ours has four neighbours, one in each of the four cells round it, a little over its own level: some 5,600
        // to 8,200 blocks off, near enough to make out their chunks)
        let next = ci.y == 0 && (ci.x == 0 || ci.x == -1) && (ci.z == 0 || ci.z == -1);
        // (more of the others in the layer level with ours, where they are seen from the side)
        if (next || (h & 255u) < select(select(60u, 90u, abs(ci.y) == 1), 150u, ci.y == 0)) {
            let jit = vec3<f32>(f32((h >> 8u) & 255u), f32((h >> 16u) & 255u), f32(h >> 24u)) / 255.0;
            var at = 0.2 + 0.6 * jit;
            if (next) {
                at = vec3<f32>(0.44, 0.57, 0.44) + vec3<f32>(0.2, 0.13, 0.2) * jit;
                at = select(at, vec3<f32>(1.0 - at.x, at.y, 1.0 - at.z), vec3<bool>(ci.x < 0, false, ci.z < 0));
            }
            let c = (vec3<f32>(ci) + at) * ULV_CELL - lift;
            let h2 = pcg(h ^ 0x68E31DA4u);
            let k0 = f32(h2 & 255u) / 255.0;
            let k1 = f32((h2 >> 8u) & 255u) / 255.0;
            let k2 = f32((h2 >> 16u) & 255u) / 255.0;
            var k3 = f32(h2 >> 24u) / 255.0;
            var rr = 380.0 + 720.0 * k0 * k0;
            if (next) {
                rr = 760.0 + 280.0 * k0;
            }
            let oc = c - ro;
            let along = dot(oc, rd);
            let away = dot(oc, oc) - along * along;
            // (none near ours: the nearest is some 5,000 blocks off)
            if (along > 0.0 && away < 2.4 * rr * rr && dot(c, c) > 2.2e7 && along < ULV_ISLE_FAR + rr) {
                // (what it does through the strike: most stay; some unload, some of those load back; a few load in)
                var kind = 0u;
                if (k1 > 0.86) {
                    kind = 3u;
                } else if (k1 > 0.72) {
                    kind = 2u;
                } else if (k1 > 0.5) {
                    kind = 1u;
                }
                var t0 = 1.0 + 19.0 * k2;
                var dur = 6.0 + 5.0 * k3;
                if (next) {
                    // (the neighbours unload one after the other through the strike, the last down to its one tile as
                    // ours is down to its one chunk; they load back as ours does; it is day on all four)
                    kind = 2u;
                    t0 = 7.5 + 3.4 * f32((u32(ci.x + 1 + 2 * (ci.z + 1)) + (sd >> 7u)) & 3u);
                    dur = 6.8;
                    k3 = 0.5 * k3;
                }
                // (how much of it stands: its sky's dome shrinks with it)
                var stands = 1.0;
                if (kind == 1u || kind == 2u) {
                    stands = pow(saturate(1.0 - (t - t0) / dur), 1.0 / 1.4);
                    if (kind == 2u) {
                        stands = max(stands, saturate((t - UL_RELOAD - 0.4) / (UL_RELOAD_LEN - 0.7)));
                    }
                } else if (kind == 3u) {
                    stands = saturate((t - t0) / (0.5 * dur));
                }
                // (its hour: day for most, a few at dusk, some at night)
                var light = vec3<f32>(1.0);
                var sky = vec3<f32>(0.42, 0.62, 1.0);
                if (k3 > 0.8) {
                    light = vec3<f32>(0.2, 0.24, 0.38);
                    sky = vec3<f32>(0.08, 0.11, 0.3);
                } else if (k3 > 0.66) {
                    light = vec3<f32>(0.85, 0.62, 0.48);
                    sky = vec3<f32>(0.95, 0.5, 0.3);
                }
                // (further off it sinks into the dark)
                let dd = length(oc);
                let seen = exp(-dd / 34000.0) * (1.0 - smoothstep(0.72 * ULV_ISLE_FAR, ULV_ISLE_FAR, dd));
                let o = -oc;
                let tiles = select(8.0 + floor(7.0 * k2), 14.0, next);
                let land = ulv_isle_land(o, rd, rr, 2.0 * rr / tiles, h2, kind, t0, dur, t, k0 * 0.6 + k3 * 0.4, base, smoothstep(0.3, 0.75, dd * ulv_pa() * tiles / (2.0 * rr)));
                // (its sky's glow: the length of the ray inside a low ball round what stands, most of it over the land)
                let rdome = (0.3 + 0.98 * stands) * rr;
                let q = vec3<f32>(o.x, (o.y - 0.1 * rdome) * 1.5, o.z);
                let qd = vec3<f32>(rd.x, rd.y * 1.5, rd.z);
                let qa = dot(qd, qd);
                let qb = dot(q, qd);
                let disc = qb * qb - qa * (dot(q, q) - rdome * rdome);
                if (disc > 0.0 && stands > 0.0) {
                    let sq = sqrt(disc);
                    let e0 = max((-qb - sq) / qa, 0.0);
                    var e1 = (-qb + sq) / qa;
                    if (land.w >= 0.0) {
                        e1 = min(e1, land.w);
                    }
                    let thick = max(e1 - e0, 0.0) / rdome;
                    glow = glow + sky * (1.0 - exp(-0.45 * thick * thick)) * 0.62 * seen * smoothstep(0.0, 0.25, stands);
                }
                if (land.w >= 0.0) {
                    col = mix(base, land.rgb * light, seen);
                    dist = land.w;
                    break;
                }
            }
        }
        if (tm.x < tm.y && tm.x < tm.z) {
            tin = tm.x;
            tm.x = tm.x + td.x;
            ci.x = ci.x + st.x;
        } else if (tm.y < tm.z) {
            tin = tm.y;
            tm.y = tm.y + td.y;
            ci.y = ci.y + st.y;
        } else {
            tin = tm.z;
            tm.z = tm.z + td.z;
            ci.z = ci.z + st.z;
        }
        if (tin > ULV_ISLE_FAR) {
            break;
        }
    }
    return vec4<f32>(col + glow, dist);
}

// The worlds too far off to make out: a light each, a low lens of its sky's glow, most of them near level with ours
// (in three sizes of cell round the bearing and up the height, one light at most a cell). Through the strike two in
// three go dark, each at its own second, and come back on as ours loads back.
fn ulv_lights(rd: vec3<f32>, pa: f32, t: f32) -> vec3<f32> {
    let el = asin(clamp(rd.y, -1.0, 1.0));
    if (abs(el) > 1.1) {
        return vec3<f32>(0.0);
    }
    let az = atan2(rd.z, rd.x);
    let ce = cos(el);
    let sd = ulv_seed() ^ 0x3C6EF372u;
    var acc = vec3<f32>(0.0);
    let n = 3 + i32(frame.resolution.x < 0.0);
    for (var l = 0; l < n; l = l + 1) {
        let round_n = 168 >> u32(l);
        let cell = TAU / f32(round_n);
        let u = vec2<f32>(az, el) / cell;
        let g = floor(u);
        let gi = vec2<i32>(g);
        let h = pcg((bitcast<u32>((gi.x + round_n) % round_n) * 73856093u) ^ (bitcast<u32>(gi.y) * 19349663u) ^ (sd + u32(l) * 83492791u));
        let ge = (g.y + 0.5) * cell;
        if (f32(h & 1023u) / 1023.0 < 0.035 + 0.6 * exp(-ge * ge / 0.009)) {
            let h2 = pcg(h);
            let k0 = f32(h2 & 255u) / 255.0;
            let k1 = f32((h2 >> 8u) & 255u) / 255.0;
            let k2 = f32((h2 >> 16u) & 255u) / 255.0;
            let jit = vec2<f32>(f32((h >> 10u) & 255u), f32((h >> 18u) & 255u)) / 255.0;
            let dv = (u - g - 0.22 - 0.56 * jit) * cell;
            let r = pa * (1.3 + 0.25 * f32(l) + 0.5 * k0 * k0);
            let q = vec2<f32>(dv.x * ce / (1.5 * r), dv.y / r);
            let lit = 1.0 - smoothstep(0.1, 1.0, dot(q, q));
            if (lit > 0.0) {
                var on = 1.0;
                if (k1 < 0.66) {
                    let off = 1.5 + 23.0 * k2;
                    let back = UL_RELOAD + 0.5 + (UL_RELOAD_LEN - 0.2) * k0;
                    on = 1.0 - smoothstep(off, off + 0.6, t) + smoothstep(back, back + 0.5, t);
                }
                let tone = mix(vec3<f32>(0.45, 0.66, 1.0), vec3<f32>(1.0, 0.66, 0.42), step(0.93, fract(k2 * 7.0 + k1 * 3.0)));
                acc = acc + tone * lit * on * (0.2 + 0.4 * k0 * k0 + 0.06 * f32(l));
            }
        }
    }
    return acc;
}

// ---- the sign ---------------------------------------------------------------------------------------------------------
// What the void is doing is written in it: "Unloading terrain" and under it a bar, how much of the world is left, in
// the pixel font, every font pixel a cell of the chunk grid lit (a block ULV_SIGN_CELL across, a little smaller than
// its cell). Four of them hang round the world, one on each of the grid's bearings, ULV_SIGN_D from the middle of the
// last chunk and ULV_SIGN_Y over its ground, facing in; each is thrown up from a projector far below and behind it,
// the fan of its rays showing in the dark. They print in from the left as the void opens behind the horizon; as the
// world loads back the "Un" goes, cell by cell, and the bar fills. The sky comes back in front of them; as the finale
// opens (UL_FIN) they show once more through it (`ulv_sign_over`), turn to "Terrain loaded", flare as the wave leaves
// the horizon and print out.
const ULV_SIGN_D: f32 = 1280.0;
const ULV_SIGN_CELL: f32 = 16.0;
const ULV_SIGN_Y: f32 = 128.0;
const ULV_SIGN_NX: i32 = 100;
const ULV_SIGN_NY: i32 = 14;
const ULV_SIGN_ON: f32 = UL_SWEEP0 + 0.1;
const ULV_SIGN_PRINT: f32 = 1.3;
const ULV_SIGN_OFF: f32 = UL_FIN + 0.6;
const ULV_SIGN_TEXT: vec3<f32> = vec3<f32>(0.80, 0.92, 1.0);
const ULV_SIGN_BAR: vec3<f32> = vec3<f32>(0.42, 1.0, 0.60);
// (the projector: this far under the sign's foot and behind its face)
const ULV_SIGN_PY: f32 = 1300.0;
const ULV_SIGN_PW: f32 = 700.0;
// When column `i` of the sign prints in.
fn ulv_sign_col(i: f32) -> f32 {
    return ULV_SIGN_ON + ULV_SIGN_PRINT * i / f32(ULV_SIGN_NX);
}
// Cell (i, j) of the sign (from its left, and up from its foot) at strike second `t`: x how bright it is (0: nothing
// there), y what it is: 0 the text's, 1 the bar's, z how full a cell of the bar is.
fn ulv_sign_cell(i: i32, j: i32, t: f32) -> vec3<f32> {
    if (i < 0 || i >= ULV_SIGN_NX || j < 0 || j >= ULV_SIGN_NY || (j > 1 && j < 6)) {
        return vec3<f32>(0.0);
    }
    let h = pcg(bitcast<u32>(i) * 0x9E3779B9u ^ pcg(bitcast<u32>(j) + 0x51u));
    let h0 = f32(h & 1023u) / 1023.0;
    let h1 = f32((h >> 10u) & 1023u) / 1023.0;
    let on = t - ulv_sign_col(f32(i)) - 0.45 * h0;
    let off = ULV_SIGN_OFF + 0.5 * h1 - t;
    if (on <= 0.0 || off <= 0.0) {
        return vec3<f32>(0.0);
    }
    var lit = 0.0;
    var kind = 0.0;
    var fill = 0.0;
    var flash = 0.0;
    if (j >= 6) {
        // (the text: "Unloading terrain", and "Loading terrain" under the same last letters as the world loads back,
        // each cell turning at its own moment)
        let g = vec2<i32>(i - 7, 13 - j);
        let m = t - UL_RELOAD - 0.6 * h0;
        if (m < 0.25) {
            lit = select(0.0, 1.0, ul_text(g, 0));
        }
        if (m > 0.0) {
            let now_lit = select(0.0, 1.0, ul_text(g - vec2<i32>(9, 0), 1));
            flash = abs(now_lit - lit) * exp(-m / 0.12);
            lit = mix(lit, now_lit, smoothstep(0.0, 0.25, m));
        }
        // (and once it is all back: "Terrain loaded")
        let m2 = t - UL_FIN - 0.05 - 0.18 * h0;
        if (m2 > 0.0) {
            let end_lit = select(0.0, 1.0, ul_text(g - vec2<i32>(6, 0), 2));
            flash = max(flash, abs(end_lit - lit) * exp(-m2 / 0.12));
            lit = mix(lit, end_lit, smoothstep(0.0, 0.1, m2));
        }
    } else {
        // (the bar: what is left of the world, then what is back of it; its empty cells stay faintly there)
        var left = 1.0 - saturate((t - UL_SWEEP0) / (UL_T1 - UL_SWEEP0));
        if (t >= UL_RELOAD) {
            // (full as the far sky locks back in front of it)
            left = saturate((t - UL_RELOAD) / (UL_RELOAD_LEN - 1.0));
        }
        let x = left * f32(ULV_SIGN_NX) - f32(i);
        fill = saturate(x);
        lit = 1.0;
        // (the cell the bar's end is in burns brighter)
        flash = 0.6 * saturate(1.0 - abs(x - 0.5) * 0.5);
        kind = 1.0;
    }
    if (lit <= 0.0) {
        return vec3<f32>(0.0);
    }
    // (it flares as it prints and settles; now and then a cell dims for a moment)
    var born = smoothstep(0.0, 0.1, on) * (1.0 + 1.5 * exp(-on / 0.14)) * smoothstep(0.0, 0.25, off);
    // (its last beat: all of it flares as the finale's wave leaves the horizon)
    born = born * (1.0 + 1.3 * smoothstep(UL_FIN, UL_FIN_GO, t) * exp(-max(t - UL_FIN_GO, 0.0) / 0.3));
    let ph = fract(t * 0.7 + h1 * 23.0);
    let dip = smoothstep(0.90, 0.94, ph) * (1.0 - smoothstep(0.96, 1.0, ph));
    return vec3<f32>(lit * born * (1.0 - 0.5 * dip) * (1.0 + 1.4 * flash), kind, fill);
}
// The signs along the ray: `o` the camera from the middle of the last chunk on its ground, `far` how far the ray
// goes before something solid. `col` and `a`: the lit cell it meets, to lay over what is behind; `d` how far off that
// is (1e9: none); `glow`: light to add (the haze round the text and the projector's rays).
struct UlvSign {
    col: vec3<f32>,
    a: f32,
    d: f32,
    glow: vec3<f32>,
    haze: f32,
}
fn ulv_sign(o: vec3<f32>, rd: vec3<f32>, far: f32, pa: f32, frag: vec2<f32>, t: f32) -> UlvSign {
    var out = UlvSign(vec3<f32>(0.0), 0.0, 1.0e9, vec3<f32>(0.0), 0.0);
    if (t < ULV_SIGN_ON - 0.4 || t > ULV_SIGN_OFF + 0.6) {
        return out;
    }
    let half = 0.5 * f32(ULV_SIGN_NX) * ULV_SIGN_CELL;
    let lo = vec3<f32>(-half, ULV_SIGN_Y, ULV_SIGN_D);
    let hi = vec3<f32>(half, ULV_SIGN_Y + f32(ULV_SIGN_NY) * ULV_SIGN_CELL, ULV_SIGN_D + ULV_SIGN_CELL);
    // (all of it comes up as the void opens and goes as the world is back)
    let there = smoothstep(ULV_SIGN_ON - 0.4, ULV_SIGN_ON + 0.5, t) * (1.0 - smoothstep(ULV_SIGN_OFF, ULV_SIGN_OFF + 0.6, t));
    // (the two signs the ray runs towards: the one east or west, the one south or north; each in its own axes, x to
    // its right as it is read, y up, z through it from its face)
    let nk = 2 + i32(frame.resolution.x < 0.0);
    for (var k = 0; k < nk; k = k + 1) {
        var q = vec3<f32>(0.0);
        var d = vec3<f32>(0.0);
        if (k == 0) {
            let s = select(-1.0, 1.0, rd.x > 0.0);
            q = vec3<f32>(s * o.z, o.y, s * o.x);
            d = vec3<f32>(s * rd.z, rd.y, s * rd.x);
        } else {
            let s = select(-1.0, 1.0, rd.z > 0.0);
            q = vec3<f32>(-s * o.x, o.y, s * o.z);
            d = vec3<f32>(-s * rd.x, rd.y, s * rd.z);
        }
        if (d.z < 1.0e-4) {
            continue;
        }
        let inv = vec3<f32>(1.0) / select(d, vec3<f32>(1.0e-6), abs(d) < vec3<f32>(1.0e-6));
        // the projector's rays: the stretch of the ray inside the pyramid from the projector up to the sign, lit the
        // more the nearer the projector, in streaks, one to a column of the sign
        let ap = vec3<f32>(0.0, lo.y - ULV_SIGN_PY, lo.z + ULV_SIGN_PW);
        let zb = -ULV_SIGN_PW;
        let x0 = q - ap;
        // (inside: x * zb >= half * z and x * zb <= -half * z, the same up and down, and z between zb and 0)
        var s0 = 0.0;
        var s1 = far;
        let hy0 = lo.y - ap.y;
        let hy1 = hi.y - ap.y;
        let fa = vec4<f32>(x0.x * zb + half * x0.z, -x0.x * zb + half * x0.z, x0.y * zb - hy0 * x0.z, -x0.y * zb + hy1 * x0.z);
        let fb = vec4<f32>(d.x * zb + half * d.z, -d.x * zb + half * d.z, d.y * zb - hy0 * d.z, -d.y * zb + hy1 * d.z);
        // (each side: fa + fb * s <= 0 inside)
        for (var e = 0; e < 4; e = e + 1) {
            if (abs(fb[e]) < 1.0e-6) {
                if (fa[e] > 0.0) {
                    s1 = -1.0;
                }
            } else {
                let sx = -fa[e] / fb[e];
                if (fb[e] > 0.0) {
                    s1 = min(s1, sx);
                } else {
                    s0 = max(s0, sx);
                }
            }
        }
        s0 = max(s0, (zb - x0.z) * inv.z);
        s1 = min(s1, -x0.z * inv.z);
        var rays = 0.0;
        if (s1 > s0) {
            let n = 4 + i32(frame.resolution.x < 0.0);
            let ds = (s1 - s0) / f32(n);
            let jit = ign(frag);
            for (var m = 0; m < n; m = m + 1) {
                let x = x0 + d * (s0 + (f32(m) + jit) * ds);
                // (how far from the projector towards the sign, and the column of the sign its ray ends on)
                let u = x.z / zb;
                let ci = (x.x / max(u, 1.0e-3) + half) / ULV_SIGN_CELL;
                let hc = fh21(vec2<f32>(floor(ci), 7.0 + floor(t * 1.5 + fh21(vec2<f32>(floor(ci), 3.0)) * 9.0)));
                let on = smoothstep(0.0, 0.5, t - ulv_sign_col(ci) + 0.3);
                // (a streak a column, soft at its edges; brighter towards the projector, where the rays crowd)
                let streak = (0.35 + 0.65 * hc) * (0.6 + 0.4 * sin(fract(ci) * 3.14159));
                rays = rays + on * streak * min(1.0 / (u * u + 0.004), 60.0) * ds;
            }
        }
        // (and the projector itself: a point of light)
        let near = dot(x0, x0) - dot(x0, d) * dot(x0, d);
        let size = 9.0 + 2.0 * pa * length(x0);
        var lamp = 0.0;
        if (dot(x0, d) < 0.0 && length(x0) < far) {
            lamp = exp(-near / (size * size)) + 0.25 * exp(-sqrt(near) / (6.0 * size));
        }
        out.glow = out.glow + (ULV_LINE * (1.0 - exp(-rays * 0.00026)) * 1.5 + vec3<f32>(0.62, 0.82, 1.0) * lamp) * there;

        // the sign itself: the slab its cells lie in, walked a cell at a time
        let ta = (lo - q) * inv;
        let tb = (hi - q) * inv;
        let tn = min(ta, tb);
        let tf = max(ta, tb);
        let t0 = max(max(tn.x, tn.y), max(tn.z, 0.0));
        let t1 = min(min(tf.x, tf.y), min(tf.z, far));
        if (t0 >= t1) {
            continue;
        }
        // (the haze of light the text hangs in: thicker where the ray crosses it at a slant, scan lines running up it)
        let pm = q + d * (0.5 * (t0 + t1));
        let row = (pm.y - lo.y) / ULV_SIGN_CELL;
        let band = 0.75 + 0.25 * sin(row * 6.2832 - t * 2.4) + 0.5 * smoothstep(0.8, 1.0, sin(row * 0.45 - t * 1.1));
        let printed = smoothstep(0.0, 0.5, t - ulv_sign_col((pm.x + half) / ULV_SIGN_CELL));
        let edge = smoothstep(0.0, 3.0 * ULV_SIGN_CELL, half - abs(pm.x)) * smoothstep(0.0, 2.0, min(row, f32(ULV_SIGN_NY) - row));
        let haze = band * printed * edge * there * min((t1 - t0) / ULV_SIGN_CELL, 3.0);
        out.glow = out.glow + ULV_LINE * 0.085 * haze;
        out.haze = out.haze + haze;
        let p0 = q + d * (t0 + 0.01);
        var ci = vec2<i32>(floor((p0.xy - lo.xy) / ULV_SIGN_CELL));
        let st = vec2<i32>(sign(d.xy));
        var tm = ((vec2<f32>(ci) + step(vec2<f32>(0.0), d.xy)) * ULV_SIGN_CELL + lo.xy - q.xy) * inv.xy;
        let td = abs(ULV_SIGN_CELL * inv.xy);
        let nc = 6 + i32(frame.resolution.x < 0.0);
        for (var n = 0; n < nc; n = n + 1) {
            let te = min(min(tm.x, tm.y), t1);
            let cell = ulv_sign_cell(ci.x, ci.y, t);
            if (cell.x > 0.0) {
                // (its block: a little smaller than the cell across and up, as deep as the slab)
                let gap = 0.125 * ULV_SIGN_CELL;
                let bl = vec3<f32>(lo.xy + vec2<f32>(ci) * ULV_SIGN_CELL + gap, lo.z);
                let bh = vec3<f32>(bl.xy + ULV_SIGN_CELL - 2.0 * gap, hi.z);
                let ba = (bl - q) * inv;
                let bb = (bh - q) * inv;
                let bn = min(ba, bb);
                let bf = max(ba, bb);
                let th = max(max(bn.x, bn.y), bn.z);
                if (th < min(min(bf.x, bf.y), bf.z) && th > 0.0 && th < far) {
                    let foot = th * pa;
                    var tone = mix(ULV_SIGN_TEXT, ULV_SIGN_BAR, cell.y);
                    var shade = 1.0;
                    if (bn.z >= bn.x && bn.z >= bn.y) {
                        // (its face: brighter round its rim where it is big enough to show, soft at its edge)
                        let pl = q.xy + d.xy * th - 0.5 * (bl.xy + bh.xy);
                        let e = 0.5 * (bh.x - bl.x) - max(abs(pl.x), abs(pl.y));
                        shade = (0.82 + 0.45 * (1.0 - smoothstep(0.0, 1.6, e)) * (1.0 - smoothstep(0.25, 0.9, foot))) * saturate(e / foot + 0.6);
                    } else if (bn.x > bn.y) {
                        shade = 0.5;
                    } else {
                        shade = select(0.34, 0.66, d.y < 0.0);
                    }
                    var cover = 0.94;
                    if (cell.y > 0.5) {
                        // (an empty cell of the bar is only the lattice's own colour, and seen through)
                        tone = mix(ULV_LINE * 0.8, ULV_SIGN_BAR, cell.z);
                        cover = 0.5 + 0.44 * cell.z;
                    }
                    out.col = tone * min(cell.x, 2.4) * shade;
                    out.a = saturate(cell.x * 1.2) * cover;
                    out.d = th;
                    return out;
                }
            }
            if (te >= t1) {
                break;
            }
            if (tm.x < tm.y) {
                ci.x = ci.x + st.x;
                tm.x = tm.x + td.x;
            } else {
                ci.y = ci.y + st.y;
                tm.y = tm.y + td.y;
            }
        }
    }
    return out;
}

// The finale's last beat on the sign: the sky is back in front of it, and it shows once more through it, over what the
// pixel shows (`col`, `reach` blocks off): the sky behind it dark as the void was, its cells and its light over that.
fn ulv_sign_over(col: vec3<f32>, rd: vec3<f32>, reach: f32, frag: vec2<f32>, t: f32) -> vec3<f32> {
    if (t < UL_FIN - 0.45 || t > ULV_SIGN_OFF + 0.6) {
        return col;
    }
    let cam = ul_lcam();
    let mid = ul_mid();
    let o = cam.xz;
    let sign = ulv_sign(vec3<f32>(o.x - 8.0, cam.y - mid.y + 1.0, o.y - 8.0), rd, reach, ulv_pa(), frag, t);
    let show = smoothstep(UL_FIN - 0.45, UL_FIN + 0.15, t);
    var c = mix(col, vec3<f32>(0.016, 0.036, 0.095), 0.7 * saturate(sign.haze * 0.9) * show);
    c = mix(c, sign.col, sign.a * show);
    return c + sign.glow * show;
}

// What is behind the world along the unit ray `rd` from the camera (`ul_lcam()`), at pixel `frag`, strike second `t`:
// rgb its colour, w how far off the sign's lit cell is where the pixel shows one (1e9: none; what falls further off
// than that is behind it). Called outside uniform control flow: sample with textureSampleLevel only.
fn ulv_void(rd: vec3<f32>, frag: vec2<f32>, t: f32) -> vec4<f32> {
    let cam = ul_lcam();
    let mid = ul_mid();
    let pa = ulv_pa();
    let base = ulv_base(rd);
    let isles = ulv_isles(vec3<f32>(cam.x - 8.0, cam.y - mid.y, cam.z - 8.0), rd, t, base);
    var c = isles.rgb;
    if (isles.w > 1.0e8) {
        c = c + ulv_lights(rd, pa, t);
    }
    let o = cam.xz;
    let cy = cam.y - mid.y;
    // (the sign hangs in front of the other worlds; the lattice's lines nearer than a lit cell of it cross it, those
    // behind it are hidden)
    let sign = ulv_sign(vec3<f32>(o.x - 8.0, cy + 1.0, o.y - 8.0), rd, isles.w, pa, frag, t);
    c = mix(c, sign.col, sign.a) + sign.glow;
    let far = min(isles.w, select(1.0e9, sign.d, sign.a > 0.5));
    // (the lattice stands where the world has gone: behind the front as it comes in, and gone again as it loads back)
    let rf = 16.0 * ulv_ring(select(t - 0.35, t, t >= UL_RELOAD));
    let lines = ulv_levels(o, cy, rd, pa, far) * 0.22 + ulv_posts(o, cy, rd, pa, rf, far, t) * 0.7;
    c = c + ULV_LINE * (1.0 - exp(-lines));
    return vec4<f32>(max(c + (ign(frag) - 0.5) * (1.5 / 255.0), vec3<f32>(0.0)), select(1.0e9, sign.d, sign.a > 0.5));
}

// ---- the sky's plates -----------------------------------------------------------------------------------------------
// A tile of the sky that has let go is a slab the size of its tile and a few blocks thick, its underside on the sky's
// plane as it leaves. Most swing down from one edge that holds a moment longer, then come free turning as they were
// (the rest turn about a diagonal from the start); each falls under its own weight against the air, slower than the
// land, turning about one level axis so it stays inside its own tile's column: a ray tries only the tile it is under.
// (it starts down at four fifths of the land's pull and settles to a steady fall; drawn this long, by when it is some
// 500 blocks under where it hung)
const ULV_TAU: f32 = 5.5;
const ULV_VT: f32 = 0.8 * UL_G * ULV_TAU;
const ULV_LIFE: f32 = 12.0;
// (as the world loads back a plate does nothing until the wave is all but on it: its way up into its place takes
// ULV_RISE near the middle and up to ULV_RISE_FAR longer for the furthest (`ulv_rise_len`), and ULV_RISE_MID longer
// for the first of all, the ones over the middle, which are seen all the way up and lock before the next set off.
// So what is on its way up at any moment is a ring, lowest at its outer edge, and the ring runs outward. Each plate's
// own way is up to ULV_RISE_VAR of that shorter or longer (`ulv_rise_of`), none setting off before the reload. One
// long gone comes up from ULV_UP seconds of fall down (and up to ULV_UP_MORE more, by its own number), some 460 to
// 500 blocks under the sky's plane: well under the land, out of the dark it went into; it leaves at ULV_UP_V times
// an even pace (`ulv_up`))
const ULV_RISE: f32 = 0.66;
const ULV_RISE_FAR: f32 = 0.5;
const ULV_RISE_MID: f32 = 0.22;
const ULV_RISE_VAR: f32 = 0.1;
const ULV_UP: f32 = 11.0;
const ULV_UP_MORE: f32 = 0.6;
const ULV_UP_V: f32 = -2.6;
// (the sky's tiles further out than this, in chunks, all let go together: they come down as one sheet)
const ULV_SHEET: f32 = UL_DF + 100.0;
const ULV_SHEET_T: f32 = UL_SWEEP0 + 0.35 - 0.075;
fn ulv_fall(u: f32) -> f32 {
    return ULV_VT * (u - ULV_TAU * (1.0 - exp(-u / ULV_TAU)));
}
// How long the way up of a plate `d` chunks out takes, and how far out the plates are whose way up has begun by `tt`
// (their own lateness aside).
fn ulv_rise_len(d: f32) -> f32 {
    return ULV_RISE + ULV_RISE_FAR * d / (d + UL_BACK_D) + select(0.0, ULV_RISE_MID, d <= UL_BACK_MID);
}
fn ulv_rise_of(hb: u32, d: f32, w: UlWhen) -> f32 {
    return min(ulv_rise_len(d) * (1.0 + ULV_RISE_VAR * (f32((hb >> 4u) & 255u) / 127.5 - 1.0)), w.back - UL_RELOAD - 0.05);
}
// (the longest of them counted)
fn ulv_rise_d(tt: f32) -> f32 {
    let k = 1.0 + ULV_RISE_VAR;
    let d = ul_wave_d(tt - UL_RELOAD - UL_BACK0 + k * ULV_RISE + 0.06, UL_BACK_RUN - k * ULV_RISE_FAR);
    return max(d, select(0.0, UL_BACK_MID, tt > UL_RELOAD));
}
// The second of its fall something on its way back up shows, `u` of the way (0 to 1) from `s0` seconds of fall to its
// seat: `v0` how fast that second was changing as it set off (over the whole way). One long gone leaves fast and has
// most of its way behind it early; all of them come into their seats still moving (as the second's 0.8th power: the
// last blocks in a few hundredths of a second, an edge-held plate swinging shut at an even turn) and stop there.
fn ulv_up(s0: f32, v0: f32, u: f32) -> f32 {
    let k = 1.0 - u;
    return pow(k, 0.8) * (s0 + (v0 + 0.8 * s0) * u * k * k);
}
// The sky's missing texture at `p` on its plane (blocks), where a pixel covers `foot` blocks: its squares of four
// blocks, and their even mix where they would be smaller than a pixel.
fn ulv_checker(p: vec2<f32>, foot: f32) -> vec3<f32> {
    let k = vec2<i32>(floor(p / 4.0));
    let c = select(vec3<f32>(0.0), vec3<f32>(0.97, 0.0, 0.86), ((k.x + k.y) & 1) == 0);
    return mix(c, vec3<f32>(0.485, 0.0, 0.43), smoothstep(1.0, 3.6, foot));
}
// The sky's own colour where the point `p0` (from the camera) of its plane hung: the game's sky there (its clouds
// too), read off the picture. A point off the picture takes the sky at the picture's nearest edge, shifted as the
// plain sky (the fog's colour running into the sky's by height) shifts from there to the point's own bearing, so a
// plate keeps its colour as the camera turns away from where it hung; with no sky on the picture there, the plain sky.
fn ulv_plain_sky(dy: f32) -> vec3<f32> {
    return mix(frame.fog_color.rgb, frame.sky_color.rgb, saturate(dy * 3.0));
}
fn ulv_sky_at(p0: vec3<f32>) -> vec3<f32> {
    let plain = ulv_plain_sky(normalize(p0).y);
    let clip = frame.projection * frame.view * vec4<f32>(p0, 1.0);
    if (clip.w <= 0.0) {
        return plain;
    }
    let at = vec2<f32>(clip.x / clip.w * 0.5 + 0.5, 0.5 - clip.y / clip.w * 0.5);
    let uv = clamp(at, vec2<f32>(0.002), vec2<f32>(0.998));
    // (the game's clouds are in the depth: what lies in their layer went with the sky's tile too)
    let depth = depth_at(uv);
    var sky_px = is_sky(depth);
    if (!sky_px) {
        sky_px = abs(ul_lcam().y + world_offset(uv, depth).y - UL_CLOUD_Y) < 6.0;
    }
    if (!sky_px) {
        return plain;
    }
    let seen = textureSampleLevel(scene_color, nearest_sampler, uv, 0.0).rgb;
    let edge = ulv_plain_sky(normalize(world_offset(uv, 0.5)).y);
    return seen * clamp(plain / max(edge, vec3<f32>(0.004)), vec3<f32>(0.5), vec3<f32>(2.0));
}
// Where a plate is `s` seconds after it let go: how far its middle is from where it hung (y down is negative), the
// angle it has turned and the level axis it turns about.
struct UlvPose {
    off: vec3<f32>,
    ang: f32,
    ax: vec2<f32>,
}
fn ulv_pose(hb: u32, side: f32, s: f32) -> UlvPose {
    let u = max(s - UL_GIVE, 0.0);
    let r0 = f32(hb & 255u) / 255.0;
    let r1 = f32((hb >> 8u) & 255u) / 255.0;
    var o: UlvPose;
    if (((hb >> 24u) & 3u) != 0u) {
        // (one edge holds: it swings down about it, lets go at `at`, and falls on turning as fast as it was)
        let e = (hb >> 26u) & 3u;
        let nrm = select(select(vec2<f32>(0.0, -1.0), vec2<f32>(0.0, 1.0), e == 2u), select(vec2<f32>(-1.0, 0.0), vec2<f32>(1.0, 0.0), e == 0u), e < 2u);
        let acc = 1.2 * UL_G / side * (0.45 + 0.4 * r0);
        let at = 0.12 + 0.24 * r1;
        let ur = sqrt(2.0 * at / acc);
        let wr = acc * ur;
        let hold = min(u, ur);
        let ah = 0.5 * acc * hold * hold;
        let free = u - hold;
        let ex = 1.0 - exp(-free / ULV_TAU);
        o.ang = ah + wr * free;
        o.ax = vec2<f32>(-nrm.y, nrm.x);
        let down = 0.5 * side * sin(ah) + 0.5 * side * wr * cos(at) * ULV_TAU * ex + ULV_VT * (free - ULV_TAU * ex);
        let inw = 0.5 * side * (1.0 - cos(ah)) * exp(-free / 1.5);
        o.off = vec3<f32>(nrm.x * inw, -down, nrm.y * inw);
    } else {
        let w = (10.0 / side + 0.12) * (0.6 + 0.8 * r0) * select(-1.0, 1.0, (hb & 0x10000000u) != 0u);
        o.ang = w * (u - 1.2 * (1.0 - exp(-u / 1.2)));
        o.ax = vec2<f32>(0.70710678, select(-0.70710678, 0.70710678, (hb & 0x4000000u) != 0u));
        o.off = vec3<f32>(0.0, -ulv_fall(u), 0.0);
    }
    return o;
}
// The second of its fall a plate shows at strike second `t` (`w` when its tile goes and is back, `rl` how long its way
// up takes: `ulv_rise_len`; `ulv_pose` of that second is where the plate is). As it falls, the seconds since it let
// go. As the world loads back, over the `rl` seconds before its tile is back, its fall played backwards into its
// seat, tumble and all, some ten times as fast as it fell (`ulv_up`): a plate long gone comes up out of the dark
// from ULV_UP seconds of fall down, quickest deep down, and is still coming fast as it reaches its place; one still
// falling as it is called back (the last few round the middle) falls on a moment, is slowed, turned and brought up
// from where it was, with no jump in its speed. It is in its seat, exactly, as its tile is back.
fn ulv_long_gone(w: UlWhen, rl: f32) -> bool {
    return w.back - rl - w.out >= ULV_LIFE;
}
fn ulv_sp(hb: u32, w: UlWhen, rl: f32, t: f32) -> f32 {
    let x = (t - w.back + rl) / rl;
    if (x <= 0.0) {
        return t - w.out;
    }
    var s0 = w.back - rl - w.out;
    var v0 = rl;
    if (s0 >= ULV_LIFE) {
        s0 = ULV_UP + ULV_UP_MORE * f32((hb >> 12u) & 255u) / 255.0;
        v0 = ULV_UP_V * s0;
    }
    return ulv_up(s0, v0, min(x, 1.0));
}
// The anchor: where the player is, as the mod gives it every tick (strike/unloading.rs's `UlAnchor`, words ULA_WORD to
// 15 of the table): eased after them, never jumping, no faster than a walk; where they will be three seconds on at
// the speed they are going; its height; how much of the dodge is on (none while the anchor is put somewhere else);
// and the places it was kept at every ULA_EVERY seconds (the last eight). Without the mod's words (the preview) the
// camera stands in for all of it. Places are x and z from the tiles' origin, heights from the sky's plane.
const ULA_MAGIC: u32 = 0x554C4100u;
const ULA_WORD: u32 = 3u;
const ULA_EVERY: f32 = 2.0;
struct UlvAnchor {
    at: vec2<f32>,
    ahead: vec2<f32>,
    y: f32,
    on: f32,
    kept: i32,
}
fn ulv_place(w: u32) -> vec2<f32> {
    return vec2<f32>(f32(bitcast<i32>(w << 16u) >> 16u), f32(bitcast<i32>(w) >> 16u)) / 16.0;
}
fn ulv_anchor(eye: vec3<f32>, ys: f32) -> UlvAnchor {
    var a = UlvAnchor(eye.xz, eye.xz, eye.y, 1.0, -1);
    if (arrayLength(&mod_data) > 15u && (mod_data[ULA_WORD] & 0xFFFFFF00u) == ULA_MAGIC) {
        a.on = f32(mod_data[ULA_WORD] & 255u) / 255.0;
        a.kept = i32(mod_data[ULA_WORD + 1u] & 0xFFFFFFu);
        a.y = bitcast<f32>(mod_data[ULA_WORD + 2u]) - ys;
        a.at = ulv_place(mod_data[ULA_WORD + 3u]);
        a.ahead = ulv_place(mod_data[ULA_WORD + 4u]);
    }
    return a;
}
// (the place kept as the `k`th: the oldest still kept if that one is older)
fn ulv_kept(a: UlvAnchor, k: i32) -> vec2<f32> {
    if (a.kept < 0) {
        return a.at;
    }
    return ulv_place(mod_data[ULA_WORD + 5u + (u32(clamp(k, max(a.kept - 7, 0), a.kept)) & 7u)]);
}
// A plate never touches the player, and is never seen to get out of their way. The player is a body ULV_BODY blocks
// round the line from their eye to their feet, taken to be anywhere within ULV_ROAM of the anchor or of the way from
// it to where they are heading (the anchor is the mod's, eased: a plate is moved by where that is, never by the live
// camera, so it drifts at most at the anchor's pace whatever the player does). A plate whose fall would bring any of
// its slab into that is moved aside, level, by just what it takes to pass by: across its turning axis (by how wide it
// will lie when it comes level with them: its slab's whole footprint, as it will be turned then and while it
// passes), or past its end where that is nearer. Which side of them it goes is settled once, from the place the
// anchor was kept at just after the plate let go (or as it started back up), and kept to: one who then walks across
// under it pushes it further the same way, at their pace, never from one side of them to the other; past its middle
// by more than a few blocks it stops giving way (and comes back once they are out the far side). The move comes in
// early, while the plate is still high (from 210 blocks off up or down, all of it by 45), never in the plate's first
// moments, and goes again as it leaves; a plate that would miss is not moved at all. What is left (one who runs under
// a plate at the last moment) is not drawn close to the body (`ulv_plates`: it thins away round them). `lo` the
// tile's low corner; the plate's move, in blocks (x, z).
const ULV_BODY: f32 = 4.0;
const ULV_ROAM: f32 = 4.0;
fn ulv_dodge(hb: u32, side: f32, lo: vec2<f32>, w: UlWhen, rl: f32, an: UlvAnchor, t: f32) -> vec2<f32> {
    let thick = 3.0 + side / 24.0;
    let sp = ulv_sp(hb, w, rl, t);
    let first = smoothstep(0.0, 1.0 + side / 48.0, sp) * an.on;
    if (first <= 0.0) {
        return vec2<f32>(0.0);
    }
    let p0 = ulv_pose(hb, side, sp);
    // (its middle from the body's, up, and how far apart the two are up and down: under 0, level with each other)
    let yb = an.y - 0.81 - (0.5 * thick + p0.off.y);
    let sc = abs(vec2<f32>(sin(p0.ang), cos(p0.ang)));
    let hbd = ULV_BODY + 0.81;
    let gap = abs(yb) - 0.5 * (side * sc.x + thick * sc.y) - hbd;
    let rise0 = w.back - rl;
    let near = 1.0 - smoothstep(45.0, 210.0, gap);
    if (near <= 0.0) {
        return vec2<f32>(0.0);
    }
    // (the place kept it takes its side from: the first after it let go, or, long gone and on its way back up, the
    // last before it started; nothing of the move before that place has come)
    var kt = floor(w.out / ULA_EVERY) + 1.0;
    if (t >= rise0 && ulv_long_gone(w, rl)) {
        kt = floor(rise0 / ULA_EVERY);
    }
    let have = smoothstep(0.0, 0.8, t - kt * ULA_EVERY) * select(1.0, 0.0, an.kept >= 0 && i32(kt) > an.kept);
    if (have <= 0.0) {
        return vec2<f32>(0.0);
    }
    // (how it is moving, and so how it will be turned when it comes level with them, and how far it turns as it passes)
    let p1 = ulv_pose(hb, side, ulv_sp(hb, w, rl, t + 0.1));
    let vy = (p1.off.y - p0.off.y) * 10.0;
    let om = (p1.ang - p0.ang) * 10.0;
    var tr = 0.0;
    if (yb * vy > 0.0) {
        tr = min(yb / vy, 3.0) * smoothstep(2.0, 12.0, abs(vy));
    }
    let da = abs(om) * (min((0.5 * sqrt(side * side + thick * thick) + hbd) / max(abs(vy), 12.0), 1.2) + 0.25 * tr);
    let ang = p0.ang + om * tr;
    // (the anchor and where they are heading, from its middle, along its axis and across it)
    let nrm = vec2<f32>(-p0.ax.y, p0.ax.x);
    let mid = lo + 0.5 * side;
    let pa = an.at - mid - p0.off.xz;
    let pq = an.ahead - mid - p0.off.xz;
    let par = vec2<f32>(dot(pa, p0.ax), dot(pq, p0.ax));
    let perp = vec2<f32>(dot(pa, nrm), dot(pq, nrm));
    let rb = ULV_BODY + ULV_ROAM;
    // (how far it reaches along its axis, and how wide it is across it where the player is: one that turns about a
    // diagonal is a diamond along it, widest at its middle and a point at each end)
    var reach = 0.5 * side;
    var across_w = side;
    if (((hb >> 24u) & 3u) == 0u) {
        reach = 0.70710678 * side;
        let par_near = select(min(abs(par.x), abs(par.y)), 0.0, par.x * par.y <= 0.0);
        across_w = 2.0 * clamp(reach - par_near + 0.42 * rb, 0.0, reach);
    }
    // (its footprint across its axis: the widest over that turn)
    let diag = sqrt(across_w * across_w + thick * thick);
    let a0 = atan2(thick, across_w);
    let u1 = abs(fract((ang - a0) / 3.14159265 + 0.5) - 0.5) * 3.14159265;
    let u2 = abs(fract((ang + a0) / 3.14159265 + 0.5) - 0.5) * 3.14159265;
    // (on its way back up it turns too fast to tell: its widest)
    let hw = 0.5 * diag * mix(max(cos(max(u1 - da, 0.0)), cos(max(u2 - da, 0.0))), 1.0, smoothstep(rise0, rise0 + 0.4, t));
    // (how far they reach in over its ends, and across it)
    let over = min(reach + rb - min(par.x, par.y), max(par.x, par.y) + rb + reach);
    let need = hw + rb - select(min(abs(perp.x), abs(perp.y)), 0.0, perp.x * perp.y <= 0.0);
    if (over <= 0.0 || need <= 0.0) {
        return vec2<f32>(0.0);
    }
    // (across: away from the side they were on, by what clears the nearest of their way; no further than a little
    // past its own middle, and back again once all of their way is out the far side)
    let sd = select(-1.0, 1.0, dot(ulv_kept(an, i32(kt)) - mid, nrm) >= 0.0);
    let dn = min(sd * perp.x, sd * perp.y);
    let df = max(sd * perp.x, sd * perp.y);
    let m = clamp(hw + rb - dn, 0.0, hw + rb + 4.0) * (1.0 - smoothstep(4.0, hw + rb, -df));
    let across = -sd * m * smoothstep(0.0, 2.0 * rb, over);
    // (past its end, where they reach in over it by no more than their own width)
    var along = over;
    if (over > rb) {
        along = rb * (1.0 - smoothstep(rb, 2.0 * rb, over));
    }
    along = -sign(par.x + par.y) * along * smoothstep(0.0, rb, need);
    return (nrm * across + p0.ax * along) * (near * first * have);
}
// `v` turned by `ang` about the level axis `ax` (its x and z).
fn ulv_turn(v: vec3<f32>, ax: vec2<f32>, cs: vec2<f32>) -> vec3<f32> {
    let cr = vec3<f32>(-ax.y * v.y, ax.y * v.x - ax.x * v.z, ax.x * v.y);
    let al = ax.x * v.x + ax.y * v.z;
    return v * cs.x + cr * cs.y + vec3<f32>(ax.x, 0.0, ax.y) * (al * (1.0 - cs.x));
}
// What a plate shows at a point of it: `p0` where that point hung (from the camera), `pw` the point's own place on the
// sky's plane (blocks, the world's), `face` 0 its underside (the sky's), 1 its back, 2 an edge (`up`: how far up the
// edge, 0 at the sky's side to 1), `nw` the face's normal now, `s` the seconds since it let go, `checks` how much of
// the missing texture it still shows, `foot` a pixel's size on it.
fn ulv_face(p0: vec3<f32>, pw: vec2<f32>, face: i32, up: f32, nw: vec3<f32>, s: f32, checks: f32, foot: f32) -> vec3<f32> {
    let sky = ulv_sky_at(p0);
    let sun = normalize(frame.sun.xyz + vec3<f32>(0.0, 1.0e-4, 0.0));
    // (lit from the sun and a little from below, where the void's light is)
    let lit = 0.5 + 0.5 * saturate(dot(nw, sun)) + 0.12 * saturate(-nw.y);
    var c = vec3<f32>(0.0);
    if (face == 0) {
        // (the sky's own side: as it hung at first, then lit as a thing)
        c = mix(sky, mix(ulv_checker(pw, foot), sky, 0.12), checks);
        c = c * mix(1.0, 0.62 + 0.38 * lit, smoothstep(0.1, 1.6, s));
    } else if (face == 1) {
        // (its back: dark, the chunk grid ruled on it)
        let f = abs(fract(pw / 16.0 + 0.5) - 0.5) * 16.0;
        let ln = 1.0 - smoothstep(0.3, 0.3 + max(foot, 0.2), min(f.x, f.y));
        // (and each chunk's square a shade of its own, in quarters where it is near enough to tell)
        let cell = floor(pw / 16.0);
        let quarter = floor(pw / 4.0);
        let shade = 0.82 + 0.3 * fh21(cell) + 0.12 * (fh21(quarter + 91.0) - 0.5) * (1.0 - smoothstep(0.4, 1.6, foot));
        c = (vec3<f32>(0.085, 0.105, 0.175) * shade + ULV_LINE * 0.3 * ln) * (0.4 + 0.8 * lit);
    } else {
        // (its edge: the sky's colour run to white where it was cut (less so by night), darker towards the back)
        let rim = mix(sky, vec3<f32>(1.0), 0.18 + 0.27 * saturate(sun.y * 3.0 + 0.5)) * mix(1.0, 0.42, smoothstep(0.25, 0.9, up));
        c = rim * (0.55 + 0.6 * lit);
    }
    return c;
}
// The plates of the sky that have let go and are falling: the nearest the ray `rd` meets nearer than `tmax` blocks.
fn ulv_plates(rd: vec3<f32>, tmax: f32, t: f32) -> UlHit {
    var miss = UlHit(vec3<f32>(0.0), 1.0e9, 0.0);
    if (t < ULV_SHEET_T) {
        return miss;
    }
    let cam = ul_lcam();
    let cc = ul_cc();
    let mid = ul_mid();
    let ys = mid.y - 1.0 + UL_SKY_H;
    let pa = ulv_pa();
    // (everything here is from the last chunk's low corner: exact however far out the world is)
    let ro2 = cam.xz;
    let cy = cam.y - ys;
    var far = tmax;
    // (a tile of the sky still standing hides what is over it)
    if (cy < 0.0 && rd.y > 0.012) {
        let tp = -cy / rd.y;
        if (tp < far) {
            let w = ul_sky_when(vec2<i32>(floor((ro2 + rd.xz * tp) / 16.0)));
            if (t < w.out || t >= w.back) {
                far = tp;
            }
        }
    }
    // the stretch of the ray that can meet a plate: between the sky's plane and as deep as any has fallen, and over
    // the ring of tiles that let go within a plate's life (inside it they still hang; outside they are long gone)
    let iy = 1.0 / select(rd.y, 1.0e-5, abs(rd.y) < 1.0e-5);
    let m2 = dot(rd.xz, rd.xz);
    let rel = ro2 - vec2<f32>(8.0);
    let rb = dot(rel, rd.xz);
    let rc = dot(rel, rel);
    var deep = min(ulv_fall(t - ULV_SHEET_T) + 100.0, 760.0);
    var rin = 16.0 * ulv_sky_ring(t + 0.45);
    rin = rin - select(select(92.0, 46.0, rin < 800.0), 23.5, rin < 416.0);
    var rout = min(16.0 * ulv_sky_ring(t - ULV_LIFE - 0.45), 16.0 * ULV_SHEET) + 92.0;
    var back_in = false;
    if (t > UL_RELOAD) {
        // (as the world loads back: the tiles whose plates are on their way up into place, between those already
        // seated (`ul_back`, turned round) and those not yet set off (`ulv_rise_d`), and whatever near the middle
        // still falls; none is deeper than the long gone come up from, its own reach as it turns counted)
        if (t > UL_RELOAD + UL_RELOAD_LEN + 0.02) {
            return miss;
        }
        rin = 16.0 * ul_back_d(t - 0.12);
        rin = rin - select(select(92.0, 46.0, rin < 800.0), 23.5, rin < 416.0);
        rout = max(16.0 * min(ulv_rise_d(t + 0.12), ULV_SHEET) + 92.0, 224.0);
        deep = ulv_fall(ULV_UP + ULV_UP_MORE) + 96.0;
        back_in = true;
    }
    let ya = (12.0 - cy) * iy;
    let yb = (-deep - cy) * iy;
    var t0 = max(min(ya, yb), 0.0);
    var t1 = min(max(ya, yb), far);
    var ti0 = 1.0e9;
    var ti1 = -1.0e9;
    if (m2 > 1.0e-8) {
        let dout = rb * rb - m2 * (rc - rout * rout);
        if (dout <= 0.0) {
            t1 = -1.0;
        } else {
            let sq = sqrt(dout);
            t0 = max(t0, (-rb - sq) / m2);
            t1 = min(t1, (-rb + sq) / m2);
        }
        let din = rb * rb - m2 * (rc - rin * rin);
        if (rin > 0.0 && din > 0.0) {
            let sq = sqrt(din);
            ti0 = (-rb - sq) / m2;
            ti1 = (-rb + sq) / m2;
        }
    } else if (rc > rout * rout || rc < rin * abs(rin)) {
        t1 = -1.0;
    }
    // the nearest plate: where the ray meets it, in its own axes, and what is needed to colour it afterwards
    var best = far;
    var b_lp = vec3<f32>(0.0);
    var b_n = vec3<f32>(0.0);
    var b_c = vec2<f32>(0.0);
    var b_half = vec3<f32>(0.0);
    var b_s = 0.0;
    var b_ax = vec2<f32>(0.0);
    var b_cs = vec2<f32>(1.0, 0.0);
    var b_hb = 0u;
    var b_a = 0.0;
    var b_left = 1.0e9;
    var b_new = 0.0;
    var b_clear = 1.0;
    let ih = vec2<f32>(1.0) / select(rd.xz, vec2<f32>(1.0e-6), abs(rd.xz) < vec2<f32>(1.0e-6));
    let sd = ulv_seed();
    // the plates the player moves aside (`ulv_dodge`): those of the tiles within the body's reach of the anchor and
    // of where they are heading, six at most, that are falling near their height and would touch them. Moved, a plate may stand out of its own
    // tile's column, so every ray tries these first, and the walk leaves them out. (No tile over the camera in play,
    // nothing is looked up.)
    let eye = vec3<f32>(ro2.x, cy, ro2.y);
    let an = ulv_anchor(eye, ys);
    let rb2 = ULV_BODY + ULV_ROAM;
    var near_id: array<vec3<i32>, 6>;
    var near_c: array<vec2<i32>, 6>;
    var near_by: array<vec2<f32>, 6>;
    var seen: array<vec3<f32>, 8>;
    var nn = 0;
    var ns = 0;
    let ranc = length(an.at - vec2<f32>(8.0));
    if (an.on > 0.0 && ranc > rin - 4.0 * rb2 && ranc < rout + 4.0 * rb2) {
        for (var k = 0; k < 8 && nn < 6; k = k + 1) {
            let pc = select(an.at, an.ahead, k >= 4) + rb2 * vec2<f32>(f32(2 * (k & 1) - 1), f32((k & 2) - 1));
            var known = false;
            for (var j = 0; j < ns; j = j + 1) {
                known = known || (all(pc >= seen[j].xy) && all(pc < seen[j].xy + seen[j].z));
            }
            if (known) {
                continue;
            }
            let c = vec2<i32>(floor(pc / 16.0));
            let tl = ul_tile(c, 1);
            let side = f32(16 << u32(tl.lvl));
            let lo = vec2<f32>(tl.q) * side;
            seen[ns] = vec3<f32>(lo, side);
            ns = ns + 1;
            if (tl.d > ULV_SHEET) {
                continue;
            }
            let w = ul_sky_tile_when(tl);
            let hb = pcg(bitcast<u32>(tl.q.x) ^ pcg(bitcast<u32>(tl.q.y) ^ pcg(sd ^ (u32(tl.lvl) * 0x51ED27u + 0xB5u))));
            let rl = ulv_rise_of(hb, tl.d, w);
            let s = t - w.out;
            let rise = (t - w.back + rl) / rl;
            if (s >= 0.0 && rise < 1.0 && (s < ULV_LIFE || rise > 0.0)) {
                let by = ulv_dodge(hb, side, lo, w, rl, an, t);
                if (dot(by, by) > 1.0e-6) {
                    near_id[nn] = vec3<i32>(tl.lvl, tl.q.x, tl.q.y);
                    near_c[nn] = c;
                    near_by[nn] = by;
                    nn = nn + 1;
                }
            }
        }
    }
    var tc = t0;
    let n = 56 + i32(frame.resolution.x < 0.0);
    for (var i = -nn; i < n; i = i + 1) {
        var c = vec2<i32>(0);
        var by = vec2<f32>(0.0);
        if (i < 0) {
            c = near_c[i + nn];
            by = near_by[i + nn];
        } else {
            if (tc > ti0 && tc < ti1) {
                tc = ti1;
            }
            if (tc >= t1 || tc >= best) {
                break;
            }
            // (the tile the ray is under here)
            c = vec2<i32>(floor((ro2 + rd.xz * (tc + 0.02)) / 16.0));
        }
        let tl = ul_tile(c, 1);
        let side = f32(16 << u32(tl.lvl));
        let lo = vec2<f32>(tl.q) * side;
        var fresh = tl.d <= ULV_SHEET;
        if (i >= 0) {
            // (where the ray leaves the tile's square)
            let ex = (select(lo, lo + side, rd.xz > vec2<f32>(0.0)) - ro2) * ih;
            let tin = tc;
            tc = max(min(ex.x, ex.y), tc + 0.05);
            // (as the world loads back every plate's height is all but known from how far out its tile is: the long
            // gone come up as a ring, a funnel of them, the inner ones ahead. A ray that crosses the tile's square over or
            // under where its plate can be (the least and the most far along it can be, its reach as it turns and
            // the swing of one that an edge held counted) meets nothing of it: most of the walk is passed by here)
            if (back_in && tl.d >= 5.0) {
                let rl = ulv_rise_len(tl.d);
                let left = ul_back(tl.d) - t;
                let s_most = ULV_UP + ULV_UP_MORE;
                let low = ulv_fall(ulv_up(s_most, ULV_UP_V * s_most, saturate(1.0 - (left + 0.1) / (rl * (1.0 - ULV_RISE_VAR))))) + 10.0 * sqrt(side) + 0.7 * side;
                let high = ulv_fall(max(ulv_up(ULV_UP, ULV_UP_V * ULV_UP, saturate(1.0 - (left - 0.1) / (rl * (1.0 + ULV_RISE_VAR)))) - UL_GIVE, 0.0)) - 40.0 - 0.52 * side;
                let ya = cy + rd.y * tin;
                let yb = cy + rd.y * tc;
                if (max(ya, yb) < -low || min(ya, yb) > -high) {
                    fresh = false;
                }
            }
            let id = vec3<i32>(tl.lvl, tl.q.x, tl.q.y);
            for (var j = 0; j < nn; j = j + 1) {
                fresh = fresh && !all(near_id[j] == id);
            }
        }
        if (fresh) {
            let w = ul_sky_tile_when(tl);
            let hb = pcg(bitcast<u32>(tl.q.x) ^ pcg(bitcast<u32>(tl.q.y) ^ pcg(sd ^ (u32(tl.lvl) * 0x51ED27u + 0xB5u))));
            let rl = ulv_rise_of(hb, tl.d, w);
            let s = t - w.out;
            let rise = (t - w.back + rl) / rl;
            if (s >= 0.0 && rise < 1.0 && (s < ULV_LIFE || rise > 0.0)) {
                let sp = ulv_sp(hb, w, rl, t);
                let po = ulv_pose(hb, side, sp);
                let thick = 3.0 + side / 24.0;
                let hbox = vec3<f32>(0.5 * side, 0.5 * thick, 0.5 * side);
                let ctr = vec3<f32>(lo.x + hbox.x + po.off.x + by.x, 0.5 * thick + po.off.y, lo.y + hbox.z + po.off.z + by.y);
                let q = vec3<f32>(ro2.x, cy, ro2.y) - ctr;
                // (near enough to its middle to meet it at all?)
                let al = dot(q, rd);
                if (dot(q, q) - al * al < 0.5 * side * side + thick * thick) {
                    let cs = vec2<f32>(cos(po.ang), -sin(po.ang));
                    let ql = ulv_turn(q, po.ax, cs);
                    let dl = ulv_turn(rd, po.ax, cs);
                    let idl = vec3<f32>(1.0) / select(dl, vec3<f32>(1.0e-6), abs(dl) < vec3<f32>(1.0e-6));
                    let ta = (-hbox - ql) * idl;
                    let tb = (hbox - ql) * idl;
                    let tn = min(ta, tb);
                    let tf = max(ta, tb);
                    let nearest = max(max(tn.x, tn.y), tn.z);
                    // (nothing of a plate is ever drawn within the player's body: a plate that comes at them thins
                    // away round them, from some nine blocks off to nothing at their body, never a hole with an edge)
                    let hp = rd * nearest;
                    let cl = smoothstep(ULV_BODY - 1.6, ULV_BODY + 5.5, length(hp - vec3<f32>(0.0, clamp(hp.y, -1.62, 0.0), 0.0)));
                    let clear = cl * cl;
                    if (nearest < min(min(tf.x, tf.y), tf.z) && nearest > 0.0 && nearest < best && clear > 0.0) {
                        b_clear = clear;
                        best = nearest;
                        b_lp = ql + dl * nearest;
                        b_n = -sign(dl) * step(vec3<f32>(nearest), tn);
                        b_c = lo + hbox.xz;
                        b_half = hbox;
                        b_s = sp;
                        b_ax = po.ax;
                        b_cs = vec2<f32>(cs.x, -cs.y);
                        b_hb = hb;
                        b_left = select(1.0e9, (1.0 - rise) * rl, rise > 0.0);
                        // (it fades at the end of its fall, deep down, and comes back the same way; one long gone
                        // comes up out of the dark down there, far under the land)
                        b_a = 1.0 - smoothstep(ULV_LIFE - 1.7, ULV_LIFE - 0.1, sp);
                        b_new = 0.0;
                        if (rise > 0.0 && ulv_long_gone(w, rl)) {
                            b_new = 1.0 - smoothstep(0.0, 0.16, rise);
                            b_a = b_a * smoothstep(0.0, 0.1, rise);
                        }
                    }
                }
            }
        }
    }
    // the sheet: the far sky past the last tiles that fall one by one, coming down flat and together, its tiles going
    // out one by one as it falls, the furthest first (where they are too small to tell apart, all of it thinning at
    // their pace). As the world loads back it comes up again the way the plates do, the last of the ripple: every
    // point of it by when its own tile is back (`ul_sky_back`), so the wave runs on out through it to the horizon
    var sheet = false;
    var sh_s = t - ULV_SHEET_T;
    let sh_up = t > ul_sky_back(ULV_SHEET, 0.0) - ulv_rise_len(ULV_SHEET) && t < UL_RELOAD + UL_RELOAD_LEN + 0.02;
    if (sh_s < 6.0 || sh_up) {
        var down = ulv_fall(max(sh_s - UL_GIVE, 0.0));
        var tk = (-down - cy) * iy;
        if (sh_up) {
            // (how far down it is depends on how far out the ray meets it: four times round is enough, it is all
            // but level)
            let s0 = ULV_UP + 0.5 * ULV_UP_MORE;
            tk = 3000.0;
            let nk = 4 + i32(frame.resolution.x < 0.0);
            for (var k = 0; k < nk; k = k + 1) {
                let dd = max(length((ro2 + rd.xz * clamp(tk, 0.0, 30000.0)) / 16.0 - 0.5), ULV_SHEET);
                let rl = ulv_rise_len(dd);
                sh_s = ulv_up(s0, ULV_UP_V * s0, saturate((t - ul_sky_back(dd, 0.5) + rl) / rl));
                down = ulv_fall(max(sh_s - UL_GIVE, 0.0));
                tk = (-down - cy) * iy;
            }
        }
        if (tk > 0.0 && tk < best) {
            let p = ro2 + rd.xz * tk;
            let q = vec2<i32>(floor(p / 128.0));
            let dq = length((vec2<f32>(q) + 0.5) * 8.0 - 0.5);
            if (dq > ULV_SHEET) {
                let hq = f32(pcg((bitcast<u32>(q.x) * 73856093u) ^ (bitcast<u32>(q.y) * 19349663u) ^ sd) & 1023u) / 1023.0;
                let small = smoothstep(3200.0, 7000.0, tk);
                // (the furthest first: the void opens along the horizon and upward from it)
                let goes = sh_s - 0.2 - 3.4 * (1.0 - smoothstep(ULV_SHEET, 4.5 * ULV_SHEET, dq));
                var a = mix(1.0 - smoothstep(0.0, 0.6, goes - 0.9 * hq), 1.0 - smoothstep(0.0, 1.5, goes), small);
                var rise = 0.0;
                var left = 1.0e9;
                if (sh_up) {
                    // (each tile of it comes out of the dark as its own way up begins, and is not drawn once it is back)
                    let rl = ulv_rise_len(dq);
                    rise = (t - ul_sky_tile_when(UlTile(3, q, dq)).back + rl) / rl;
                    left = (1.0 - rise) * rl;
                    a = smoothstep(0.0, 0.1, rise) * step(rise, 1.0);
                }
                if (a > 0.0) {
                    sheet = true;
                    b_clear = 1.0;
                    best = tk;
                    b_lp = vec3<f32>(p.x, 0.0, p.y);
                    b_s = sh_s;
                    b_left = left;
                    b_new = select(0.0, 1.0 - smoothstep(0.0, 0.16, rise), sh_up);
                    b_a = a;
                }
            }
        }
    }
    if (best >= far || b_a <= 0.0) {
        return miss;
    }
    // its colour: what its face shows there, then the dark it sinks into
    let voidc = ulv_base(rd);
    var p0 = vec3<f32>(0.0);
    var pw = vec2<f32>(0.0);
    var face = 2;
    var up = 0.0;
    var nw = vec3<f32>(0.0);
    var checks = 1.0;
    var foot = 0.0;
    var dark = 0.0;
    if (sheet) {
        let under = rd.y > 0.0;
        p0 = vec3<f32>(b_lp.x - ro2.x, -cy, b_lp.z - ro2.y);
        pw = b_lp.xz;
        face = select(1, 0, under);
        nw = vec3<f32>(0.0, select(1.0, -1.0, under), 0.0);
        foot = best * pa / max(abs(rd.y), 0.03);
        checks = max(1.0 - smoothstep(0.1, 0.9, b_s), 0.0) * step(1.0e8, b_left) + (1.0 - smoothstep(0.02, 0.09, b_left));
        // (it sinks into the dark as it goes, the further the sooner)
        dark = smoothstep(0.6, 5.0, b_s) * (0.3 + 0.5 * smoothstep(2500.0, 9000.0, best));
    } else {
        nw = ulv_turn(b_n, b_ax, b_cs);
        // (where the point hung: the plate's own axes are the world's as it hangs)
        let rest = vec3<f32>(b_c.x + b_lp.x, b_half.y + b_lp.y, b_c.y + b_lp.z);
        p0 = rest - vec3<f32>(ro2.x, cy, ro2.y);
        pw = rest.xz;
        foot = best * pa / max(abs(dot(nw, rd)), 0.05);
        up = (b_lp.y + b_half.y) / (2.0 * b_half.y);
        if (b_n.y < -0.5) {
            face = 0;
        } else if (b_n.y > 0.5) {
            face = 1;
        }
        // (the missing texture: one plate in eight keeps it all the way down; on the others the sky's own colour
        // comes back square by square as it tears loose. On its way back up every one takes it on again square by
        // square, only in the instant before it seats (`b_left` seconds to go): the seating shows as a thin ring of
        // it running out across the sky, not a band)
        let hq = pcg(bitcast<u32>(i32(floor(pw.x / 4.0))) ^ pcg(bitcast<u32>(i32(floor(pw.y / 4.0))) ^ b_hb));
        let fine = 1.0 - smoothstep(0.8, 2.4, foot);
        if (((b_hb >> 20u) & 7u) != 0u) {
            // (each square at its own moment, where a square is big enough to tell; further off all together)
            let at = 0.06 + 0.5 * f32(hq & 255u) / 255.0;
            checks = mix(1.0 - smoothstep(0.06, 0.68, b_s), 1.0 - smoothstep(at, at + 0.12, b_s), fine);
            if (b_left < 1.0e8) {
                checks = 1.0 - smoothstep(0.02, 0.09, b_left - 0.03 * f32(hq >> 24u) / 255.0 * fine);
            }
        }
        // (deep down it darkens into the void; far off too)
        let drop = (ys + rest.y) - (cam.y + rd.y * best);
        dark = max(smoothstep(200.0, 540.0, drop) * 0.85, smoothstep(1400.0, 6000.0, best) * 0.6 * smoothstep(0.3, 2.5, b_s));
    }
    // (one long gone comes up out of the dark it went into)
    let col = mix(ulv_face(p0, pw, face, up, nw, b_s, checks, foot), voidc, max(dark, 0.85 * b_new));
    // (seen from over the sky's plane, where the game shows no sky, it comes into being as it lets go)
    if (cy > 0.0) {
        b_a = b_a * smoothstep(0.0, 0.7, b_s);
    }
    return UlHit(col, best, b_a * b_clear);
}
