package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.TAU;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.box;
import static dev.orbital.uplink.Geo.fade;
import static dev.orbital.uplink.Geo.mix;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Pen.edge;
import static dev.orbital.uplink.Shape.CENTER;
import static dev.orbital.uplink.Shape.LEFT;

import dev.orbital.Laser;
import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.BladeLayout.Laid;
import dev.orbital.uplink.Geo.Placed;
import dev.orbital.uplink.Geo.Rect;
import dev.orbital.uplink.HubBand.BandRow;
import dev.orbital.uplink.Shape.Stroke;
import dev.orbital.uplink.TargetView.Strike;
import java.util.ArrayList;
import java.util.List;

/**
 * The Uplink drawn (uplink/draw.rs), as shapes in GUI pixels from the middle of the screen: the Rust's numbers, colours and
 * order, part for part. {@link #paint} is draw.rs's `paint`: it draws the wheel itself here (the hub's disc and ticks, the
 * blades with their icons and names, the orbit, the class's name on it, LOADED, the arrows either side, the corner switches)
 * and hands each panel to its own class, in the Rust's order:
 * <ul>
 * <li>{@link LaserPlate}: the plate under the wheel (drawn first: the wheel keeps clear of it);
 * <li>{@link HubBand}: the shown laser's own settings under the target view (laid out first: the strike line keeps clear of it);
 * <li>{@link TargetView}: the hub's to-scale view of what the laser does to the land;
 * <li>{@link SettingsPage} or [warn] {@link WarnCard}: the page opened out of the hub, or the card out of the plate;
 * <li>{@link Controls}: the segmented choices, buttons and fields they share.
 * </ul>
 * Every part reads the state and motion of {@link UplinkState} (mod.rs), which this class extends; the client draws the
 * shapes (client/wheel/UplinkPaint). UplinkGoldenTest holds them to Horizon 0.5.19's own, UplinkLayoutTest audits the port's.
 */
public final class Uplink extends UplinkState {
	/** The look's colours (the parts' too). */
	static final int INK = 0x090B0E, HOVER = 0xF0282D36, DISC = 0x090C10, DARK = 0x030406, ON = 0x6FDC78, OFF = 0xF0625C, WARN = 0xE8B04A,
			SKY = 0x6FC8FF;
	static final float INK_A = 0.88f;
	/** The gap over the plate's line about the player's view settings, stage pixels. */
	public static final float FAR_GAP = 10f;
	/** What a blade says of a laser never fired. */
	public static final String UNFIRED = "UNFIRED";
	/** The port's own: the sticker on the newest laser's icon, in UNFIRED's place, and what its class's arrow says in the count's. */
	public static final String NEW = "NEW", NEW_LASER = "NEW LASER";
	/**
	 * Blades laid out as Horizon 0.5.19 laid them (Geo.place), for the goldens made from its frames: the port lays them out its
	 * own way (BladeLayout, Kyle 2026-12-12) unless this is set.
	 */
	public static boolean HORIZON_BLADES = false;
	/** The port's own: what a blade says of a laser that may stutter or struggle on this PC (PcFit: nothing is locked for it). */
	public static final String HEAVY = "HEAVY";
	/** QUALITY's choices on the settings page: PERFORMANCE is FAST's passes and the World Eater at its lightest, as Horizon 0.5.19's. */
	public static final String[] QUALITY = {"FULL", "FAST", "PERFORMANCE"};

	/** A laser's icon as a picture, and its key art: the names the client finds their textures by. */
	public static String iconName(String key) {
		return "orbitallaser:item/" + key + "_icon";
	}

	public static String artName(String key) {
		return "orbitallaser:item/uplink/" + key;
	}

	/** The parts drawn by classes of their own (each reads this wheel's state). */
	final LaserPlate laserPlate = new LaserPlate(this);
	final HubBand hubBand = new HubBand(this);
	final TargetView targetView = new TargetView(this);
	final SettingsPage settingsPage = new SettingsPage(this);
	final WarnCard warnCard = new WarnCard(this);
	final Controls controls = new Controls(this);

	private Uplink(Ctx c, Map map, Geo.Widths widths) {
		super(c, map, widths);
	}

	/** The wheel opening on the loaded laser's class. */
	public static Uplink open(Ctx c, Map map, Geo.Widths widths) {
		Uplink u = new Uplink(c, map, widths);
		u.opened(c);
		return u;
	}

	static float[] polar(float cx, float cy, float deg, float r) {
		float a = Geo.rad(deg);
		return new float[] {cx + Geo.cos(a) * r, cy + Geo.sin(a) * r};
	}

	/** The 72 bearings the hub's and the orbit's ticks stand at, five degrees apart: each one's cosine and sine. */
	private static final float[] TICKS = new float[144];

	static {
		for (int k = 0; k < 72; k++) {
			float a = Geo.rad(k * 5f);
			TICKS[2 * k] = Geo.cos(a);
			TICKS[2 * k + 1] = Geo.sin(a);
		}
	}

	static boolean inside(Rect r, float x, float y) {
		return x >= r.x() && x <= r.x() + r.w() && y >= r.y() && y <= r.y() + r.h();
	}

	static Stroke stroke(float w, int c) {
		return new Stroke(w, c, 0f, 0f);
	}

	@Override
	List<Shape> paint(Ctx c) {
		Map m = map;
		List<HitAt> hits = new ArrayList<>();
		Hit hover = hasCursor ? hit(cursorX, cursorY) : null;
		Pen p = new Pen(fonts, m);
		float cs = coreS;
		float wheelO = coreO * (1f - sheetO);
		float uiO = this.uiO * (1f - Math.min(sheetO * 1.6f, 1f));
		int shown = shown(c);
		boolean open = !isGoing() && !sheet;
		// ---- the plate under the wheel, first: the wheel keeps clear of where it stands this frame
		p.owner = 2;
		if (uiO > 0.01f) {
			plate(p, c, shown, uiO, hits, open);
		}
		float[] w = wheel();
		float cx = w[0], cy = w[1], z = w[2];
		float hub = h.x * cs;
		float r0 = (h.x + z * m.l(Geo.GAP)) * cs;
		float r1 = r0 + z * m.l(Geo.BW) * cs;
		float dr = this.dr.x * cs;
		float dx = cx, dy = cy + this.dy.x * cs;

		// ---- the band's rows laid out first (the pointed laser's own settings under the diagram): the strike line gives
		// way to them
		p.owner = 1;
		List<BandRow> band = hubFor >= 0 && wheelO > 0.01f ? hubBand.bandRows(p, c, hubFor, dx, dy + dr + m.l(5f), hub, hover) : null;
		// the strike line, from the pointed blade's inner edge to the diagram's middle: under the view's labels, and never
		// across a row of settings
		Strike strike = null;
		if (needO > 0.01f && wheelO > 0.01f) {
			List<Rect> keep = new ArrayList<>();
			if (band != null) {
				for (BandRow r : band) {
					keep.add(r.keep());
				}
			}
			strike = new Strike(polar(cx, cy, needA, r0 - m.l(1f)), needO * wheelO, keep);
		}
		// ---- the hub: its disc, rims and bearing ticks
		if (wheelO > 0.01f) {
			p.sector(cx, cy + m.l(10f), hub, hub + m.l(26f), 0f, TAU, argb(0.4f * wheelO, 0), 0, null);
			p.sector(cx, cy, 0f, hub, 0f, TAU, argb(wheelO, DISC), argb(wheelO, DISC), null);
			p.sector(cx, cy, hub, hub + m.l(5f), 0f, TAU, argb(0.92f * wheelO, DISC), argb(0.92f * wheelO, DISC), null);
			p.ring(cx, cy, hub + m.l(0.5f), m.l(1f), argb(0.3f * wheelO, 0xFFFFFF));
			p.ring(cx, cy, hub + m.l(5.5f), m.l(1f), argb(0.12f * wheelO, 0xFFFFFF));
			Stroke tick = Pen.clean(stroke(m.l(1f), argb(0.3f * wheelO, 0xFFFFFF)));
			for (int k = 0; k < 72; k++) {
				float len = k % 18 == 0 ? 12f : k % 6 == 0 ? 8f : 4f;
				float ra = hub - m.l(3f), rb = hub - m.l(3f + len);
				p.tick(cx + TICKS[2 * k] * ra, cy + TICKS[2 * k + 1] * ra, cx + TICKS[2 * k] * rb, cy + TICKS[2 * k + 1] * rb, tick);
			}
			p.solid(new Back.Circle(cx, cy, hub + m.l(6f)));
			targetView.diagram(p, dx, dy, dr, wheelO, strike);
		}
		// ---- the band
		if (band != null) {
			hubBand.band(p, c, hubFor, band, dx, dy + dr + m.l(5f), wheelO, hover, hits, open);
		}
		// ---- the orbit, the blades, the class on the orbit, LOADED
		p.owner = 6;
		rim = null;
		onOrbit.clear();
		if (wheelO > 0.01f) {
			rim = new float[] {cx, cy, r1 + z * m.l(15f) + m.l(0.5f)};
			float ro = r1 + z * m.l(11f);
			p.ring(cx, cy, ro, m.l(1f), argb(0.14f * wheelO, 0xFFFFFF));
			Stroke tick = Pen.clean(stroke(m.l(1f), argb(0.3f * wheelO, 0xFFFFFF)));
			for (int k = 0; k < 72; k++) {
				float ra = ro - m.l(2f), rb = ro + m.l(2f);
				p.tick(cx + TICKS[2 * k] * ra, cy + TICKS[2 * k + 1] * ra, cx + TICKS[2 * k] * rb, cy + TICKS[2 * k + 1] * rb, tick);
			}
			p.ring(cx, cy, r1 + z * m.l(15f), m.l(1f), argb(0.14f * wheelO, 0xFFFFFF));
		}
		int n = mem.size();
		float hd = half(n);
		float zp = zPlace();
		// (the loaded marks to draw once the blades are: the blade's bearing and outer radius, its opacity, colour and LOADING)
		List<float[]> loadedAt = new ArrayList<>();
		for (int j = 0; j < blades.size(); j++) {
			Blade b = blades.get(j);
			float o = b.o * wheelO;
			if (o < 0.01f) {
				continue;
			}
			Laser l = lasers().get(b.i);
			// (greyed: this game can't play it)
			PcFit.Fit fit = c.fit(b.i);
			boolean greyed = unavailable(l.key()) != null;
			float mdeg = mid(j, n) + b.a;
			float a0 = Geo.rad(mdeg - hd), a1 = Geo.rad(mdeg + hd);
			float b0r = r0 * b.s, b1r = r1 * b.s;
			boolean lit = b.hv > 0.5f && !greyed;
			Stroke st = stroke(m.l(1f), lit ? argb(0.75f * o, l.rgb()) : argb(0.16f * o, 0xFFFFFF));
			p.sector(cx, cy, b0r, b1r, a0, a1, argb(0.9f * o, 0x0C0E13), argb(0.9f * o, 0x0C0E13), st);
			int glow = b.flash > 0.05f ? argb(Math.min(b.flash, 1f) * o, 0xFFFFFF) : argb(b.hv * 0.11f * o, greyed ? 0x8D95A3 : l.rgb());
			p.sector(cx, cy, b0r, b1r, a0, a1, glow, glow, null);
			p.arc(cx, cy, b1r - m.l(3.5f), m.l(1f), Geo.rad(mdeg - hd + 0.8f), Geo.rad(mdeg + hd - 0.8f), argb(0.2f * o, 0xFFFFFF));
			float lm = loadedMark(b.i, c.loaded);
			// (its effects still being built)
			float lo = b.i == c.loaded ? loadO : 0f;
			if (lm > 0.005f) {
				// (crossing over on a load with the wheel open: the arc runs out from the blade's middle as it comes, and draws
				// in to it as it goes)
				float span = (hd - 2f) * (0.25f + 0.75f * lm);
				float ar = b1r + z * m.l(7f), aw = m.l(2f);
				p.arc(cx, cy, ar, aw, Geo.rad(mdeg - span), Geo.rad(mdeg + span), argb(o * lm * (1f - lo), l.rgb()));
				if (lo > 0.01f) {
					// (while it loads the arc is a faint track and a light runs along it one way, steadily, in at one end and
					// out at the other: the charge ring's linework, and nothing that fills up)
					p.arc(cx, cy, ar, aw, Geo.rad(mdeg - span), Geo.rad(mdeg + span), argb(0.22f * o * lm * lo, 0xFFFFFF));
					float seg = 2f * span * Overlay.ARC;
					float frac = now / Overlay.TURN;
					frac -= (float) Math.floor(frac);
					float mida = -span - seg / 2f + (2f * span + seg) * frac;
					float s0 = Math.max(mida - seg / 2f, -span), s1 = Math.min(mida + seg / 2f, span);
					if (s1 > s0) {
						p.arc(cx, cy, ar, aw, Geo.rad(mdeg + s0), Geo.rad(mdeg + s1), argb(o * lm * lo, l.rgb()));
					}
				}
			}
			if (!greyed) {
				p.arc(cx, cy, b0r + m.l(1.5f), m.l(1.5f), Geo.rad(mdeg - hd + 0.5f), Geo.rad(mdeg + hd - 0.5f), argb(b.hv * o, l.rgb()));
			}
			Back.Wedge wedge = new Back.Wedge(cx, cy, b0r, b1r, a0, a1);
			if (o > 0.5f) {
				p.wedges.add(wedge);
			}
			// its icon and name, where they fit
			String sub = bladeSub(c, b.i);
			float k = cs * b.s;
			// (placed in the blade the class's share gives, moved out to the middle of the blade as it stands: never past its
			// edges, the share now being as large or larger)
			float grow = h.x - m.l(Geo.BASE) + z * m.l(Geo.GAP + Geo.BW / 2f) - zp * m.l(Geo.GAP + Geo.BW / 2f);
			float ur0 = Geo.cos(Geo.rad(mid(j, n))), ur1 = Geo.sin(Geo.rad(mid(j, n)));
			float ca = Geo.cos(Geo.rad(b.a)), sa = Geo.sin(Geo.rad(b.a));
			int nameC = argb(o, greyed ? 0x8D95A3 : 0xECEFF3);
			int subC = argb(o, fit != PcFit.Fit.OK ? WARN : l.rgb());
			if (HORIZON_BLADES) {
				Placed pl = placed(p, b.i, j, n, sub, zp);
				float isz = m.l(48f) * zp * k;
				float[] ic = at(pl.ix(), pl.iy(), ur0, ur1, grow, k, ca, sa, cx, cy);
				p.image(iconName(l.key()), rect(ic[0] - isz / 2f, ic[1] - isz / 2f, isz, isz), argb(greyed ? 0.35f * o : o, 0xFFFFFF), 0f);
				float lh = LINE * pl.size() + m.l(3f);
				for (int li = 0; li < pl.lines().size(); li++) {
					float[] np = at(pl.nx(), pl.ny() + li * lh, ur0, ur1, grow, k, ca, sa, cx, cy);
					p.label(pl.lines().get(li), np[0], np[1], pl.size(), nameC, CENTER, wedge);
				}
				// (a laser never fired says so under its name, in its colour, placed with the name inside the blade; one too heavy
				// for this PC says HEAVY in amber in its place)
				if (sub != null && pl.hasSub()) {
					float[] sp = at(pl.nx(), pl.subY(), ur0, ur1, grow, k, ca, sa, cx, cy);
					p.label(sub, sp[0], sp[1], pl.subS(), subC, CENTER, wedge);
				}
			} else {
				// (the port's own, BladeLayout: one block on the blade's bisector, every part on whole screen pixels at rest)
				Laid pl = laid(p, c, n, zp)[j];
				float isz = pl.isz() * k;
				// (at rest a whole number of screen pixels a texel; growing or shrinking as the wheel opens, as it may)
				if (Math.abs(k - 1f) < 0.004f) {
					isz = pl.isz();
				}
				float[] ic = at(pl.ix(), pl.iy(), ur0, ur1, grow, k, ca, sa, cx, cy);
				float ix = BladeLayout.snapX(m, ic[0] - isz / 2f), iy = BladeLayout.snapY(m, ic[1] - isz / 2f);
				p.image(iconName(l.key()), rect(ix, iy, isz, isz), argb(greyed ? 0.35f * o : o, 0xFFFFFF), 0f);
				for (int li = 0; li < pl.lines().size(); li++) {
					float[] np = at(pl.nx(), pl.ny() + li * pl.lh(), ur0, ur1, grow, k, ca, sa, cx, cy);
					label(p, m, pl.lines().get(li), np[0], np[1], pl.size(), nameC, wedge);
				}
				if (sub != null && pl.hasSub()) {
					float[] sp = at(pl.nx(), pl.subY(), ur0, ur1, grow, k, ca, sa, cx, cy);
					label(p, m, sub, sp[0], sp[1], pl.subS(), subC, wedge);
				}
				if (c.isNew(b.i)) {
					// (a sticker over the icon's top right corner, at LOADED's size whatever the blade leaves its name: Kyle's pick of
					// four, 2026-12-15)
					float ns = m.size(Font.LOADED) * k, nw = p.width(NEW, ns), nh = LINE * ns;
					// (held by its lower left corner, so it hides as little of a small icon as of a large one)
					float nx = ix + 0.68f * isz + nw / 2f + m.l(4f) * k, ny = iy + 0.3f * isz - nh / 2f - m.l(1f) * k;
					Rect tag = rect(nx - nw / 2f - m.l(4f) * k, ny - nh / 2f - m.l(2f) * k, nw + m.l(8f) * k, nh + m.l(3f) * k);
					p.rounded(tag, m.l(3f) * k, argb(o, ON), stroke(m.l(1.5f), argb(o, INK)));
					label(p, m, NEW, nx, ny - nh / 2f, ns, argb(o, INK), box(tag));
				}
			}
			if (lm > 0.005f) {
				loadedAt.add(new float[] {mdeg, b1r, o * lm, l.rgb(), lo});
			}
		}
		// (where the class's name stands on the orbit, at the top: LOADED keeps clear of it)
		Rect clsBk = null;
		if (clsG >= 0 && wheelO > 0.01f) {
			float s = m.size(Font.CLASS);
			float tw = p.width(Catalog.CLASSES[clsG], s);
			float[] lp = polar(cx, cy, -90f + clsR, r1 + z * m.l(13f));
			float th = LINE * s;
			clsBk = rect(lp[0] - tw / 2f - m.l(12f), lp[1] - th / 2f - m.l(4f), tw + m.l(24f), th + m.l(8f));
		}
		// LOADED, a plate on the orbit at an end of the loaded blade's arc (further out if a name is in the way)
		for (float[] la : loadedAt) {
			float mdeg = la[0], b1r = la[1], o = la[2], lo = la[4];
			int rgb = (int) la[3];
			float s = m.size(Font.LOADED);
			// (LOADING while its effects are built: the plate widens for the longer word, one word giving way to the other)
			float w0 = p.width("LOADED", s), w1 = p.width(Overlay.LOADING, s);
			float tw = w0 + (w1 - w0) * soft(lo);
			String word = lo > 0.5f ? Overlay.LOADING : "LOADED";
			float wo = lo > 0.5f ? 2f * lo - 1f : 1f - 2f * lo;
			float th = LINE * s;
			// (its text runs straight: at the end of the arc where the orbit runs flatter, towards the top or the foot of the
			// wheel, never upright beside an arrow; further out if a name is in the way; and at the arc's other end if the
			// class's name on the orbit is, as the longer LOADING can be on the smallest GUI)
			Rect found = null;
			float fx = 0f, fy = 0f;
			for (int other = 0; other < 2; other++) {
				float out = 0f;
				Rect bk;
				float lx, ly;
				while (true) {
					float ro = b1r + z * m.l(13f) + out;
					float sp = (float) Math.toDegrees((tw / 2f + m.l(10f)) / ro);
					float cw = mdeg + hd - sp - 1.5f, ccw = mdeg - hd + sp + 1.5f;
					float[] lp = polar(cx, cy, (flat(ccw) > flat(cw) + 0.05f) != (other == 1) ? ccw : cw, ro);
					lx = lp[0];
					ly = lp[1];
					bk = rect(lx - tw / 2f - m.l(6f), ly - th / 2f - m.l(3f), tw + m.l(12f), th + m.l(6f));
					if (out > m.l(40f) || clearOfLabs(p, bk)) {
						break;
					}
					out += m.l(2f);
				}
				boolean clear = clsBk == null || Geo.apart(clsBk, bk, m.l(1f));
				if (found == null || clear) {
					found = bk;
					fx = lx;
					fy = ly;
				}
				if (clear) {
					break;
				}
			}
			// (neither end clear of the class's name, on the smallest GUI: along the orbit past the arc's end, as far as it takes)
			if (found != null && clsBk != null && !Geo.apart(clsBk, found, m.l(1f))) {
				float ro = b1r + z * m.l(13f);
				float sp = (float) Math.toDegrees((tw / 2f + m.l(10f)) / ro);
				along:
				for (int more = 1; more <= 30; more++) {
					for (float end : new float[] {1f, -1f}) {
						float[] lp = polar(cx, cy, mdeg + end * (hd - sp - 1.5f + more), ro);
						Rect bk = rect(lp[0] - tw / 2f - m.l(6f), lp[1] - th / 2f - m.l(3f), tw + m.l(12f), th + m.l(6f));
						if (Geo.apart(clsBk, bk, m.l(1f)) && clearOfLabs(p, bk)) {
							found = bk;
							fx = lp[0];
							fy = lp[1];
							break along;
						}
					}
				}
			}
			if (found == null) {
				continue;
			}
			p.owner = 7;
			onOrbit.add(found);
			p.rounded(found, m.l(3f), argb(0.94f * o, DISC), stroke(m.l(1f), argb(0.5f * o, rgb)));
			p.label(word, fx, fy - th / 2f, s, argb(o * wo, rgb), CENTER, box(found));
		}
		// the class's name on the orbit, at the top
		if (clsG >= 0 && wheelO > 0.01f) {
			float o = clsO * wheelO;
			float s = m.size(Font.CLASS);
			String name = Catalog.CLASSES[clsG];
			float tw = p.width(name, s);
			float[] lp = polar(cx, cy, -90f + clsR, r1 + z * m.l(13f));
			float th = LINE * s;
			Rect bk = rect(lp[0] - tw / 2f - m.l(12f), lp[1] - th / 2f - m.l(4f), tw + m.l(24f), th + m.l(8f));
			p.owner = 7;
			onOrbit.add(bk);
			p.rounded(bk, m.l(3f), argb(0.94f * o, DISC), edge(m.l(1f), 0.14f * o));
			p.label(name, lp[0], lp[1] - th / 2f, s, argb(o, 0xC9CED8), CENTER, box(bk));
		}

		// ---- the arrows either side: the next class each way, named
		p.owner = 3;
		float ax = r1 + m.l(40f);
		if (uiO > 0.01f) {
			float s = m.size(Font.ARROW);
			// (under the class's name, how many of its lasers have never been fired; room kept for it on both arrows while any
			// class has one, so they keep their size as the class turns)
			float us = m.size(Font.LOADED);
			boolean any = false;
			for (int g = 0; g < Catalog.CLASSES.length; g++) {
				any |= c.unfiredIn(g) > 0;
			}
			float extra = any ? LINE * us + m.l(3f) : 0f;
			for (int dir = -1; dir <= 1; dir += 2) {
				int g = Math.floorMod(group + dir, Catalog.CLASSES.length);
				String name = Catalog.CLASSES[g];
				int left = c.unfiredIn(g);
				boolean fresh = c.newIn(g);
				String count = fresh ? NEW_LASER : left > 0 ? left + " " + UNFIRED : null;
				float tw = Math.max(p.width(name, s), count == null ? 0f : p.width(count, us));
				float bw = Math.max(m.l(78f), tw + m.l(16f));
				float bh = Math.max(m.l(80f), m.l(12f + 11f + 8f) + LINE * s + m.l(10f) + extra);
				float x = dir < 0 ? cx - ax - bw : cx + ax;
				Rect b = rect(x, cy - bh / 2f, bw, bh);
				float[] f = fx(new Hit.Arrow(dir), hover, false);
				button(p, b, f[0], f[1], uiO);
				p.solid(box(b));
				float mx = x + bw / 2f, my = cy - m.l(9f) - extra / 2f;
				if (count != null) {
					p.label(count, mx, my + m.l(13f) + LINE * s + m.l(3f), us, fresh ? argb(uiO, ON) : argb(0.8f * uiO, 0x9AA2B0), CENTER, box(b));
				}
				float s6 = m.l(6f) * -dir;
				p.line(new float[] {mx + s6 / 2f + m.l(1f) * dir, my - m.l(6f), mx - s6 / 2f, my, mx + s6 / 2f + m.l(1f) * dir, my + m.l(6f)}, m.l(2f),
						argb(uiO, 0xFFFFFF), false);
				p.label(name, mx, my + m.l(6f) + m.l(11f) - m.l(4f), s, argb(uiO, 0xD3D8E0), CENTER, box(b));
				if (open) {
					hits.add(new HitAt(box(b), new Hit.Arrow(dir)));
				}
			}
		}

		// ---- the corner switches: terrain damage, settings; stop strike while one is under way
		p.owner = 4;
		float s = m.size(Font.CORNER);
		float padx = m.l(14f), pady = m.l(8f);
		float bh = LINE * s + 2f * pady;
		float top = m.top() + m.l(26f);
		String state = c.terrain ? "ON" : "OFF";
		// (where the terrain switch ends, drawn or not: the stop switch sits after it)
		float terrainRight = m.left() + m.l(40f) + p.width("TERRAIN DAMAGE", s) + m.l(8f) + p.width(state, s) + 2f * padx;
		if (uiO > 0.01f) {
			float w1 = p.width("TERRAIN DAMAGE", s), w2 = p.width(state, s);
			Rect b = rect(m.left() + m.l(40f), top, w1 + m.l(8f) + w2 + 2f * padx, bh);
			float[] f = fx(H_TERRAIN, hover, c.terrain);
			button(p, b, f[0], f[1], uiO);
			p.solid(box(b));
			p.label("TERRAIN DAMAGE", b.x() + padx, b.y() + pady, s, argb(uiO, 0xE6E9EF), LEFT, box(b));
			p.label(state, b.x() + padx + w1 + m.l(8f), b.y() + pady, s, fade(mix(0xFF000000 | OFF, 0xFF000000 | ON, f[2]), uiO), LEFT, box(b));
			terrainRight = b.x() + b.w();
			if (open) {
				hits.add(new HitAt(box(b), H_TERRAIN));
			}
			float sw = p.width("SETTINGS", s);
			b = rect(m.right() - m.l(40f) - sw - 2f * padx, top, sw + 2f * padx, bh);
			f = fx(H_SETTINGS, hover, false);
			button(p, b, f[0], f[1], uiO);
			p.solid(box(b));
			p.label("SETTINGS", b.x() + padx, b.y() + pady, s, argb(uiO, 0xE6E9EF), LEFT, box(b));
			// (the port's own: a dot on it while the settings page has news of this PC not yet seen: a QUALITY recommended, or
			// chosen for it)
			if (c.pc != null && c.pc.unseen()) {
				p.sector(b.x() + b.w() - m.l(6f), b.y() + m.l(6f), 0f, m.l(3f), 0f, TAU, argb(uiO, WARN), argb(uiO, WARN), null);
			}
			if (open) {
				hits.add(new HitAt(box(b), H_SETTINGS));
			}
			// (the port's own panels under the corner switches: FLY SPEED under SETTINGS, the clouds note under TERRAIN DAMAGE)
			float under = top + bh + m.l(10f);
			if (c.flyOnWheel) {
				flyPanel(p, c, hover, hits, open, under, s, padx, pady, bh, uiO);
			}
		}
		cloudO = ease(cloudO, c.clouds != 0 ? 1f : 0f, 0.25f, dt);
		if (c.clouds != 0) {
			cloudBits = c.clouds;
		}
		if (cloudO > 0.01f && cloudBits != 0 && uiO > 0.01f) {
			cloudNote(p, hover, hits, open && c.clouds != 0, top + bh + m.l(10f), uiO * cloudO);
		}
		float stopO = this.uiO;
		if (c.striking && stopO > 0.01f) {
			float sw = p.width("STOP STRIKE", s);
			// (sliding into the terrain switch's place once that has gone)
			float x = terrainRight + m.l(16f) + (m.left() + m.l(40f) - terrainRight - m.l(16f)) * soft((sheetO - 0.64f) / 0.36f);
			Rect b = rect(x, top, sw + 2f * padx, bh);
			float[] f = fx(H_STOP, hover, false);
			p.rounded(b, m.l(4f), argb(stopO, mix(mix(0xFF7A1E1E, 0xFFA02828, f[0]), 0xFFC84040, f[1]) & 0xFFFFFF), null);
			p.solid(box(b));
			p.label("STOP STRIKE", b.x() + padx, b.y() + pady, s, argb(stopO, 0xFFFFFF), LEFT, box(b));
			if (!isGoing()) {
				hits.add(new HitAt(box(b), H_STOP));
			}
		}

		// ---- the settings page, or [warn] the warning card
		if (sheetO > 0.01f) {
			p.owner = 5;
			if (warnPage) {
				warnCard.warnPage(p, hover, hits);
			} else {
				settingsPage.sheetPage(p, c, hover, hits);
			}
		}
		labs = p.labs;
		solids = p.solids;
		wedges = p.wedges;
		this.hits = hits;
		return p.out;
	}

	/** The port's own FLY SPEED panel's name. */
	public static final String FLY_SPEED = "FLY SPEED";

	/**
	 * The port's own FLY SPEED panel on the wheel's main view (Kyle 2026-12-08: "easy to reach from the wheel itself, not in
	 * settings"), under SETTINGS at the top right, as dark as the corner switches: its name, the bar (1x to 40x: a click sets the
	 * speed, and while the button is held it follows the pointer: UplinkState.drag) and the box a speed up to 1000x is typed in.
	 * Greyed and dead where the server keeps the flying speed for ops (Ctx.flyOk).
	 */
	private void flyPanel(Pen p, Ctx c, Hit hover, List<HitAt> hits, boolean open, float y, float s, float padx, float pady, float bh, float o) {
		Map m = map;
		String flyText = typing != null && !seedTyping ? typing + "_" : Wheel.speedLabel(c.fly);
		float lw = p.width(FLY_SPEED, s);
		float barW = m.l(120f);
		float inset = m.l(4f);
		float fh = bh - 2f * inset;
		float fw = controls.boxW(p, flyText, s);
		float w = padx + lw + m.l(14f) + barW + m.l(14f) + fw + inset;
		Rect b = rect(m.right() - m.l(40f) - w, y, w, bh);
		float flyAo = c.flyOk ? o : 0.35f * o;
		boolean live = open && c.flyOk;
		button(p, b, 0f, 0f, o);
		p.solid(box(b));
		if (open) {
			hits.add(new HitAt(box(b), H_PANEL));
		}
		p.label(FLY_SPEED, b.x() + padx, b.y() + pady, s, argb(flyAo, 0xE6E9EF), LEFT, box(b));
		controls.flyBar(p, c, hits, b.x() + padx + lw + m.l(14f), b.y() + bh / 2f, barW, flyAo, hover, live);
		Rect f = rect(b.x() + b.w() - inset - fw, b.y() + inset, fw, fh);
		controls.field(p, f, H_FLYFIELD, flyText, typing != null && !seedTyping, SKY, s, (fh - LINE * s) / 2f, flyAo, hover, hits, live);
	}

	/** The clouds note's eased presence, and which clouds it spoke of last (kept while it fades out). */
	private float cloudO;
	private int cloudBits;

	/** The clouds note's title and buttons. */
	public static final String CLOUDS_ON = "CLOUDS ARE ON", CLOUD_OK = "OK", CLOUD_NEVER = "DON'T SHOW AGAIN";

	/** What the clouds note says under its title, for the clouds that are on (Ctx.CLOUDS_GAME, CLOUDS_DH). */
	public static String cloudWords(int bits) {
		boolean game = (bits & Ctx.CLOUDS_GAME) != 0, dh = (bits & Ctx.CLOUDS_DH) != 0;
		String where = game && dh ? "VIDEO SETTINGS > CLOUDS, AND DISTANT HORIZONS' CLOUDS"
				: dh ? "DISTANT HORIZONS' CLOUD SETTING" : "VIDEO SETTINGS > CLOUDS";
		return "CLOUDS CAN COVER THE LASERS' EFFECTS. THEY LOOK BEST WITH CLOUDS OFF: " + where;
	}

	/**
	 * The port's own clouds note (Kyle 2026-12-10), under TERRAIN DAMAGE at the top left while clouds that can cover the strikes are
	 * on and the player has not put it away: a dark card as the corner switches, its title in amber as the slow-PC warning's head,
	 * what to do, and OK (gone for this session) and DON'T SHOW AGAIN (gone for good). It never changes the player's settings, and
	 * nothing waits on it.
	 */
	private void cloudNote(Pen p, Hit hover, List<HitAt> hits, boolean live, float y, float o) {
		Map m = map;
		float ts = m.size(Font.CORNER), ss = m.size(Font.ROW_BUTTON);
		float pad = m.l(12f), padx = m.l(10f), pady = m.l(6f);
		float w = Math.max(m.l(280f), p.width(CLOUDS_ON, ts) + 2f * pad);
		float inner = w - 2f * pad;
		List<String> lines = wrapAll(p, cloudWords(cloudBits), inner, ss);
		float ls = LINE * ss + m.l(3f);
		float bh = LINE * ss + 2f * pady;
		float h = pad + LINE * ts + m.l(6f) + lines.size() * ls - m.l(3f) + m.l(10f) + bh + pad;
		Rect b = rect(m.left() + m.l(40f), y, w, h);
		Back bk = box(b);
		p.rounded(b, m.l(4f), fade(argb(INK_A, INK), o), stroke(m.l(1f), argb(0.4f * o, WARN)));
		p.solid(bk);
		if (live) {
			hits.add(new HitAt(bk, H_PANEL));
		}
		float lx = b.x() + pad, ty = b.y() + pad;
		p.label(CLOUDS_ON, lx, ty, ts, argb(o, WARN), LEFT, bk);
		ty += LINE * ts + m.l(6f);
		for (String l : lines) {
			p.label(l, lx, ty, ss, argb(o, 0xD5D9E0), LEFT, bk);
			ty += ls;
		}
		float by = b.y() + h - pad - bh;
		float nw = p.width(CLOUD_NEVER, ss) + 2f * padx, ow = p.width(CLOUD_OK, ss) + 2f * padx;
		float rx = b.x() + w - pad;
		controls.sheetButton(p, rect(rx - nw, by, nw, bh), CLOUD_NEVER, H_CLOUD_NEVER, o, ss, padx, pady, hover, hits, live, false);
		controls.sheetButton(p, rect(rx - nw - m.l(8f) - ow, by, ow, bh), CLOUD_OK, H_CLOUD_OK, o, ss, padx, pady, hover, hits, live, true);
	}

	/** Text wrapped at its spaces onto as many lines as it takes at `w` (Geo.wrap stops at three). */
	private static List<String> wrapAll(Pen p, String text, float w, float size) {
		List<String> lines = new ArrayList<>();
		String cur = "";
		for (String word : text.split(" ")) {
			String more = cur.isEmpty() ? word : cur + " " + word;
			if (cur.isEmpty() || p.width(more, size) <= w) {
				cur = more;
			} else {
				lines.add(cur);
				cur = word;
			}
		}
		if (!cur.isEmpty()) {
			lines.add(cur);
		}
		return lines;
	}

	private static float flat(float a) {
		return Math.abs(Geo.sin(Geo.rad(a)));
	}

	private static boolean clearOfLabs(Pen p, Rect bk) {
		for (Geo.Lab l : p.labs) {
			if (!Geo.apart(l.rect(), bk, 0f)) {
				return false;
			}
		}
		return true;
	}

	/** A point of a blade's icon and name as placed, on the blade as it stands (grown, scaled and turned). */
	private static float[] at(float x, float y, float ur0, float ur1, float grow, float k, float ca, float sa, float cx, float cy) {
		float px = (x + ur0 * grow) * k, py = (y + ur1 * grow) * k;
		return new float[] {cx + px * ca - py * sa, cy + px * sa + py * ca};
	}

	/** A blade's icon and name placed in the blade a hub of the design's size gives with the ring at `zp`, with `sub` under the name (null: none). */
	private Placed placed(Pen p, int i, int j, int n, String sub, float zp) {
		String key = i + ":" + n + ":" + sub + ":" + Float.floatToIntBits(zp);
		Placed pl = places.get(key);
		if (pl == null) {
			Map m = map;
			float r0 = m.l(Geo.BASE) + zp * m.l(Geo.GAP);
			pl = Geo.place(p.fonts, m, lasers().get(i).title(), Geo.rad(mid(j, n)), Geo.rad(half(n)), r0, r0 + zp * m.l(Geo.BW), zp * m.l(48f),
					m.size(Font.BLADE), sub, m.size(Font.LOADED));
			places.put(key, pl);
		}
		return pl;
	}

	/**
	 * Every blade of the class shown laid out together (BladeLayout.layClass: one size for all of them), in the blade a hub
	 * of the design's size gives with the ring at `zp`; each with its line under the name as this frame has it.
	 */
	private Laid[] laid(Pen p, Ctx c, int n, float zp) {
		StringBuilder key = new StringBuilder("blades:").append(n).append(':').append(Float.floatToIntBits(zp));
		List<BladeLayout.Of> of = new ArrayList<>();
		for (int j = 0; j < blades.size(); j++) {
			int i = blades.get(j).i;
			String sub = bladeSub(c, i);
			key.append(':').append(i).append(sub == null ? "" : sub);
			of.add(new BladeLayout.Of(lasers().get(i).title(), sub, Geo.rad(mid(j, n))));
		}
		String k = key.toString();
		Laid[] got = laidCache.get(k);
		if (got == null) {
			Map m = map;
			float r0 = m.l(Geo.BASE) + zp * m.l(Geo.GAP);
			got = BladeLayout.layClass(p.fonts, m, of, Geo.rad(half(n)), r0, r0 + zp * m.l(Geo.BW), zp * m.l(48f), m.size(Font.BLADE), m.size(Font.LOADED));
			if (laidCache.size() > 200) {
				laidCache.clear();
			}
			laidCache.put(k, got);
		}
		return got;
	}

	/** What a blade says under its name: HEAVY on this PC (the port's own), else UNFIRED for a laser never fired (the newest has its sticker), else nothing. */
	private static String bladeSub(Ctx c, int i) {
		return c.fit(i) != PcFit.Fit.OK ? HEAVY : c.unfired(i) && !c.isNew(i) ? UNFIRED : null;
	}

	/** A blade's line of text, centred on x, its left edge and top on whole screen pixels. */
	private static void label(Pen p, Map m, String text, float x, float y, float size, int color, Back back) {
		float w = p.width(text, size);
		float left = BladeLayout.snapX(m, x - w / 2f);
		p.label(text, left + w / 2f, BladeLayout.snapY(m, y), size, color, CENTER, back);
	}

	/** A dark button's backing: lightening under the cursor, a flash as it is clicked. */
	private void button(Pen p, Rect b, float hv, float pr, float o) {
		Map m = map;
		int fill = mix(argb(INK_A, INK), HOVER, hv);
		p.rounded(b, m.l(4f), fade(mix(fill, 0xF0404652, 0.6f * pr), o), edge(m.l(1f), (0.08f + 0.1f * hv) * o));
	}

	/** The plate under the wheel (LaserPlate). */
	@Override
	void plate(Pen p, Ctx c, int shown, float o, List<HitAt> hits, boolean open) {
		laserPlate.plate(p, c, shown, o, hits, open);
	}

	@Override
	String plateNote(Ctx c, int i) {
		return laserPlate.plateNote(c, i);
	}
}
