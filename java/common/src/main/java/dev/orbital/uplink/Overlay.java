package dev.orbital.uplink;

import static dev.orbital.uplink.Geo.LINE;
import static dev.orbital.uplink.Geo.TAU;
import static dev.orbital.uplink.Geo.argb;
import static dev.orbital.uplink.Geo.box;
import static dev.orbital.uplink.Geo.rect;
import static dev.orbital.uplink.Pen.edge;
import static dev.orbital.uplink.Shape.CENTER;
import static dev.orbital.uplink.Shape.LEFT;
import static dev.orbital.uplink.UplinkState.ease;
import static dev.orbital.uplink.UplinkState.soft;

import dev.orbital.Laser;
import dev.orbital.uplink.Catalog.Far;
import dev.orbital.uplink.Geo.Font;
import dev.orbital.uplink.Geo.Fonts;
import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Rect;
import java.util.ArrayList;
import java.util.List;

/**
 * Over the game while playing (uplink/overlay.rs): the loaded laser's mark over the hotbar while the designator is in hand,
 * the charge ring round the crosshair while it designates (with the countdown's words over the mark), and a short line such
 * as NO TARGET IN RANGE. Whether the next strike leaves the land as it is or not is said under the mark's name, and while the
 * designator charges under the countdown's words.
 *
 * While the loaded laser's effects are being built the same plate says so: the laser's icon drawn smaller inside a ring in
 * the charge ring's linework, an arc of it turning steadily (the wait's length is unknown: nothing fills up), and LOADING
 * under its name where the terrain line stands. It comes in only once the wait has lasted MOMENT, so a load of a few frames
 * never flashes, or at once when the designator is pressed (the answer to why nothing charges); once shown it stays long
 * enough to read, and it eases out as the effects are ready. It shows whether or not the mark is switched on.
 *
 * When the player's view settings won't show the loaded laser's strike, the mark says so on its second line for FAR_SECS
 * after that laser is loaded, in the terrain line's place, and then gives it back; and the countdown says it under its words
 * while the designator is held.
 */
public final class Overlay {
	private static final int INK = 0x090B0E;
	/** The most dots the countdown's words end in (one more every fifth of a second of the charge). */
	public static final int DOTS = 4;
	/** How dark the ring under the charge is. */
	private static final float RING_UNDER = 0.5f;
	/** Seconds a laser's icon and name take to give way to another's on the plate. */
	private static final float FACE = 0.26f;
	/** The terrain damage switch's words and colours, as the wheel's own switch says them. */
	private static final String TERRAIN = "TERRAIN DAMAGE";
	private static final int ON = 0x6FDC78, OFF = 0xF0625C;
	/**
	 * How far over the screen's foot the plate stands, GUI pixels: over the hotbar, the hearts and armour, and the held item's
	 * name the game draws for two seconds after a switch, which the plate never sits on.
	 */
	public static final float FOOT = 64f;
	/** What the plate says under the laser's name while its effects are built. */
	public static final String LOADING = "LOADING";
	/** A load shorter than this is never said (seconds). */
	public static final float MOMENT = 0.35f;
	/** Once said, LOADING stays this long, so it reads and never blinks. */
	private static final float LOAD_MIN = 0.8f;
	/** The ring's arc: the seconds a turn takes, and its share of the ring. */
	public static final float TURN = 1.6f, ARC = 0.26f;
	/** How much smaller the icon is drawn inside the ring. */
	private static final float ICON_IN = 0.36f;
	/** How long the mark says what the player's view settings won't show of a laser newly loaded, and how long the line takes to come and to go. */
	public static final float FAR_SECS = 4f, FAR_EASE = 0.6f;
	/** The line's colour (the wheel's amber). */
	private static final int AMBER = 0xE8B04A;
	/**
	 * The port's own (not in Horizon's overlay): what the key hint at the plate's right end says under the key that opens the
	 * wheel (Kyle, 2026-12-04: "a prompt in the little card ... showing the button for the menu, like an R").
	 */
	public static final String HINT = "LASERS";

	/** The loaded laser's effects being built: which laser, for how many seconds, and whether to say so at once (the designator was pressed). */
	public record Load(int laser, float t, boolean now) {}

	/** The loading ring, in the charge ring's linework: a faint ring and an arc of it in `rgb`, turning steadily with `now` (seconds). */
	public static void ringSign(Pen p, float cx, float cy, float r, float w, float now, int rgb, float o) {
		if (o < 0.01f) {
			return;
		}
		p.ring(cx, cy, r, w, argb(0.22f * o, 0xFFFFFF));
		float frac = now / TURN;
		frac -= (float) Math.floor(frac);
		float a = -TAU / 4f + TAU * frac;
		p.arc(cx, cy, r, w, a, a + TAU * ARC, argb(o, rgb));
	}

	private float now;
	/** The designator's charge (0 to 1; NaN: not held) as the ticks say and as drawn, while held; and what the countdown says. */
	private float aim = Float.NaN;
	private float drawn;
	private String words;
	private int wordsRgb;
	/** When the strike fired (NaN: it has not): the ring flies out and fades. */
	private float fired = Float.NaN;
	/** A line said, its colour, and when. */
	private String said;
	private int saidRgb;
	private float saidT;
	private float markO;
	/** The charge's presence, eased: the terrain state moves from under the mark's name to under the countdown. */
	private float aimO;
	/** LOADING's presence, eased; since when it shows (NaN: it does not); the laser the plate shows, the one before, and when that changed. */
	private float loadO;
	private float loadSince = Float.NaN;
	private int face = -1, faceOld = -1;
	private float faceT;
	/** What the player's view settings won't show of the loaded laser; the laser the mark named last and the seconds its line still has; the line's presence and what it says. */
	private Far far;
	private int farFor = -1;
	private float farLeft;
	private float farO;
	private Far farSaid;
	/** The plate's width as drawn (it widens at once and narrows eased) and the last frame's seconds. */
	private float plateW;
	private float dt;
	/** The key that opens the wheel, as the plate's hint says it (null: no hint, as Horizon's plate and the goldens). */
	private String hintKey;
	private final Fonts fonts;
	/** The labels the last paint drew (for the tests), and the plate's rectangle if it was drawn. */
	public List<Lab> labs = new ArrayList<>();
	public Rect plate;

	public Overlay(Geo.Widths widths) {
		this.fonts = new Fonts(widths);
	}

	private static List<Laser> lasers() {
		return Catalog.lasers();
	}

	/** The designator held for `p` of its charge, saying `words` in a colour. */
	public void aim(float p, String words, int rgb) {
		if (Float.isNaN(aim)) {
			drawn = 0f;
			fired = Float.NaN;
		}
		aim = p;
		this.words = words;
		wordsRgb = rgb;
	}

	/** The designator let go. */
	public void aimOff() {
		aim = Float.NaN;
		words = null;
	}

	public boolean aiming() {
		return !Float.isNaN(aim);
	}

	/** The line said last, while it shows. */
	public String said() {
		return said;
	}

	public void fired() {
		aim = Float.NaN;
		words = null;
		fired = now;
	}

	public void say(String text, int rgb) {
		said = text;
		saidRgb = rgb;
		saidT = now;
		fired = Float.NaN;
	}

	/** What the player's view settings won't show of the loaded laser, if anything. */
	public void far(Far far) {
		this.far = far;
	}

	/** How much of the far terrain's line shows on the mark (0 to 1), and the seconds it still has. */
	public float farO() {
		return farO;
	}

	public float farLeft() {
		return farLeft;
	}

	/**
	 * The key that opens the wheel, for the plate's hint: a keycap with it and LASERS under it at the plate's right end, while
	 * the mark shows (the Override in hand), gone while it charges. Null (the key unbound, or never said): no hint, and the
	 * plate as Horizon's.
	 */
	public void keyHint(String key) {
		hintKey = key == null || key.isBlank() ? null : key;
	}

	/** How much of LOADING shows (0 to 1). */
	public float loadO() {
		return loadO;
	}

	/**
	 * A frame: the shapes to draw (the Rust sends them only when they change; here they are drawn every frame). `mark`: the
	 * loaded laser while its mark shows (-1: it does not); `terrain`: whether terrain damage is on; `load`: the loaded laser's
	 * effects being built, while that is to be said (null: not).
	 */
	public List<Shape> frame(float dt, int mark, boolean terrain, Load load, Map map) {
		dt = Geo.clamp(dt, 0f, 0.25f);
		now += dt;
		this.dt = dt;
		// LOADING: said once the wait has lasted a moment (or at once, asked for), kept while it lasts, and once said for long
		// enough to read
		boolean showing = loadO > 0.01f;
		boolean want = load != null ? load.now() || load.t() >= MOMENT || showing : !Float.isNaN(loadSince) && now - loadSince < LOAD_MIN;
		if (want && Float.isNaN(loadSince)) {
			loadSince = now;
		}
		float rate = !want ? 0.07f : load != null && load.now() ? 0.35f : 0.14f;
		loadO = ease(loadO, want ? 1f : 0f, rate, dt);
		if (!want && loadO < 0.01f) {
			loadO = 0f;
			loadSince = Float.NaN;
		}
		// the laser the plate shows: the one being loaded, or the mark's; a change dissolves over
		float present = Math.max(markO, loadO);
		int shows = load != null && want ? load.laser() : mark;
		if (shows >= 0 && face != shows) {
			if (present > 0.05f && face >= 0) {
				faceOld = face;
				faceT = now;
			} else {
				faceOld = -1;
			}
			face = shows;
		} else if (shows < 0 && present < 0.01f) {
			// (nothing to show and nothing left of it: the charge ring is no laser's colour)
			face = -1;
		}
		if (now - faceT >= FACE) {
			faceOld = -1;
		}
		// what the settings won't show of the laser, on the mark: for FAR_SECS from when the mark first names a laser, its
		// clock running only while its words are in (not while LOADING has the line, nor while the countdown says it instead);
		// a change of what it says goes out first
		if (mark >= 0 && farFor != mark) {
			farFor = mark;
			farLeft = FAR_SECS;
		}
		if (farO <= 0f) {
			farSaid = far;
		}
		// (it starts as LOADING lets go of the line, so the terrain line never shows between the two; and on a mark only now
		// coming in the plate comes at the words' width, with no terrain line first)
		boolean farOn = far != null && farSaid == far && mark >= 0 && farLeft > 0f && load == null;
		if (farOn && markO < 0.05f) {
			farO = Math.max(farO, 0.5f);
		}
		farO = Geo.clamp(farO + (farOn ? dt : -dt) / FAR_EASE, 0f, 1f);
		if (farOn && farO >= 1f && Float.isNaN(aim)) {
			farLeft = Math.max(farLeft - dt, 0f);
		}
		markO = ease(markO, mark >= 0 ? 1f : 0f, 0.2f, dt);
		aimO = ease(aimO, Float.isNaN(aim) ? 0f : 1f, 0.25f, dt);
		if (!Float.isNaN(aim)) {
			drawn = ease(drawn, aim, 0.35f, dt);
		}
		float ringT = !Float.isNaN(fired) && now - fired < 0.7f ? now - fired : Float.NaN;
		float sayT = said != null && now - saidT < 2.3f ? now - saidT : Float.NaN;
		if (Float.isNaN(sayT)) {
			said = null;
		}
		return paint(terrain, map, ringT, sayT);
	}

	private List<Shape> paint(boolean terrain, Map m, float ringT, float sayT) {
		Pen p = new Pen(fonts, m);
		int shown = face;
		// the plate over the hotbar: the loaded laser's icon and name, the mark; while its effects are built, LOADING
		float s = m.size(Font.CHIP);
		float ts = m.size(Font.STAT_LABEL);
		String st = terrain ? "ON" : "OFF";
		int sc = terrain ? ON : OFF;
		float gap = m.l(6f);
		float top = m.bottom() - FOOT;
		float o = Math.max(markO, loadO);
		plate = null;
		if (shown >= 0 && o > 0.01f) {
			int i = shown;
			float lo = loadO;
			// (a laser taking another's place: the one before fades out, then it fades in, never one over the other)
			float k = Geo.clamp((now - faceT) / FACE, 0f, 1f);
			int old = faceOld >= 0 && faceOld != i && k < 1f ? faceOld : -1;
			float isz = Math.max(m.l(28f), 8f);
			// (its name, and under it the terrain damage switch's words: quiet, giving way to the countdown's while it charges,
			// and to LOADING while its effects are built)
			float tw = Math.max(p.width(lasers().get(i).title(), s), old < 0 ? 0f : p.width(lasers().get(old).title(), s));
			float t1 = p.width(TERRAIN, ts);
			float tline = t1 + gap + p.width(st, ts);
			float pl = m.l(8f), pr = m.l(14f), pv = m.l(6f);
			float lg = m.l(3f);
			float textH = LINE * s + lg + LINE * ts;
			float h = Math.max(isz, textH) + 2f * pv;
			// (the key hint's column at its right end, behind a hairline: the key on a keycap at the name's height, LASERS under
			// it on the terrain line's; its room kept while the mark is there at all, so the plate never moves for it)
			String hk = hintKey != null && markO > 0.01f ? hintKey : null;
			float capPad = m.l(4f), capV = m.l(2.5f);
			float keyW = hk == null ? 0f : p.width(hk, ts);
			float capH = LINE * ts + 2f * capV;
			float capW = Math.max(keyW + 2f * capPad, capH);
			float hintW = hk == null ? 0f : Math.max(capW, p.width(HINT, ts));
			float hintGap = m.l(9f);
			float room = hk == null ? 0f : 2f * hintGap + hintW;
			// (as wide as the widest it says, so it keeps its width as LOADING gives way to the terrain line; a longer name
			// widens it at once, a shorter one narrows it eased)
			float wantW = pl + isz + m.l(10f) + Math.max(Math.max(tw, tline), p.width(LOADING, ts)) + room + pr;
			plateW = plateW < wantW || o < 0.05f || Math.abs(plateW - wantW) < 0.25f ? wantW : ease(plateW, wantW, 0.2f, dt);
			// (the far terrain's line is longer than a name: the plate eases out to it before its words come in, and back once
			// they have gone, so they are never off it and it never jumps)
			float fo = farO;
			float farW = farSaid == null ? 0f : pl + isz + m.l(10f) + p.width(farSaid.label(), ts) + room + pr;
			float w = plateW + Math.max(farW - plateW, 0f) * soft(2f * fo);
			float farIn = soft(2f * fo - 1f);
			Rect b = rect(-w / 2f, m.bottom() - FOOT - h, w, h);
			top = b.y();
			plate = b;
			p.rounded(b, m.l(4f), argb(0.88f * o, INK), edge(m.l(1f), 0.08f * o));
			float icx = b.x() + pl + isz / 2f, icy = b.y() + h / 2f;
			float x = b.x() + pl + isz + m.l(10f), y = b.y() + (h - textH) / 2f;
			// (the icon smaller inside the ring while it loads, its own size again once it has)
			float isd = isz * (1f - ICON_IN * lo);
			for (int pass = 0; pass < 2; pass++) {
				int j = pass == 0 ? old : i;
				float a = pass == 0 ? soft(1f - 2f * k) : old >= 0 ? soft(2f * k - 1f) : 1f;
				if (j < 0) {
					continue;
				}
				Laser l = lasers().get(j);
				p.image(Uplink.iconName(l.key()), rect(icx - isd / 2f, icy - isd / 2f, isd, isd), argb(a * o * (1f - 0.15f * lo), 0xFFFFFF), 0f);
				p.label(l.title(), x, y, s, argb(a * o, l.rgb()), LEFT, box(b));
			}
			float rw = Math.max(m.l(2f), 1f);
			// (the arc in the colour of the laser named: the one before until its name has gone)
			int named = old >= 0 && k < 0.5f ? old : i;
			ringSign(p, icx, icy, isz / 2f - rw / 2f, rw, now, lasers().get(named).rgb(), lo);
			y = y + LINE * s + lg;
			// (the terrain line out before LOADING is in, and back after it has gone: one line at a time)
			float to = markO * (1f - aimO) * soft(1f - 2f * lo) * soft(1f - 2f * fo);
			if (to > 0.01f) {
				p.label(TERRAIN, x, y, ts, argb(0.8f * to, 0x9AA2B0), LEFT, box(b));
				p.label(st, x + t1 + gap, y, ts, argb(to, sc), LEFT, box(b));
			}
			float saidO = (lo + (soft(2f * lo - 1f) - lo) * markO) * soft(1f - 2f * fo);
			if (saidO > 0.01f) {
				p.label(LOADING, x, y, ts, argb(saidO, 0xC9CED8), LEFT, box(b));
			}
			// (what the settings won't show of it, in the terrain line's place for a few seconds)
			float fa = markO * (1f - aimO) * farIn;
			if (farSaid != null && fa > 0.01f) {
				p.label(farSaid.label(), x, y, ts, argb(fa, AMBER), LEFT, box(b));
			}
			// (the key hint: quiet, as the terrain line; it goes while the Override charges, the countdown saying what it does)
			float ho = markO * (1f - aimO);
			if (hk != null && ho > 0.01f) {
				float hcx = b.x() + w - pr - hintW / 2f;
				float dx = hcx - hintW / 2f - hintGap;
				p.tick(dx, b.y() + pv, dx, b.y() + h - pv, Pen.clean(edge(m.l(1f), 0.1f * ho)));
				float nameY = b.y() + (h - textH) / 2f;
				Rect cap = rect(hcx - capW / 2f, nameY + (LINE * s - capH) / 2f, capW, capH);
				p.rounded(cap, m.l(2f), argb(0.07f * ho, 0xFFFFFF), edge(m.l(1f), 0.38f * ho));
				p.label(hk, hcx, cap.y() + capV, ts, argb(0.95f * ho, 0xE6E9EF), CENTER, box(b));
				p.label(HINT, hcx, y, ts, argb(0.8f * ho, 0x9AA2B0), CENTER, box(b));
			}
		}
		// the line over it: the countdown's words, or what was said
		float ss = m.size(Font.SAY);
		String t = null;
		int c = 0;
		float lineO = 0f;
		if (words != null) {
			t = words;
			c = wordsRgb;
			lineO = 1f;
		} else if (said != null && !Float.isNaN(sayT)) {
			t = said;
			c = saidRgb;
			lineO = soft(Math.min(sayT / 0.15f, (2.3f - sayT) / 0.3f));
		}
		if (t != null) {
			// (the countdown's dots count up: its box is as wide as its most, the words set from its left, so they stand still
			// while the dots grow)
			boolean counting = words != null && t.endsWith(".");
			String widest = counting ? t.replaceAll("\\.+$", "") + ".".repeat(DOTS) : t;
			// (while it charges, under its words: whether the strike will leave the land as it is, at their size)
			boolean charging = words != null;
			float t1 = p.width(TERRAIN, ss);
			float tline = charging ? t1 + gap + p.width(st, ss) : 0f;
			// (and under that, quieter, what the player's view settings won't show of the strike, if anything)
			Far f = charging ? far : null;
			float tw = Math.max(Math.max(Math.max(p.width(widest, ss), p.width(t, ss)), tline), f == null ? 0f : p.width(f.label(), ts));
			float lg = m.l(4f);
			float h = LINE * ss + m.l(12f) + (charging ? lg + LINE * ss : 0f) + (f != null ? lg + LINE * ts : 0f);
			Rect b = rect(-tw / 2f - m.l(12f), top - m.l(8f) - h, tw + m.l(24f), h);
			p.rounded(b, m.l(4f), argb(0.88f * lineO, INK), edge(m.l(1f), 0.08f * lineO));
			if (counting || charging) {
				p.label(t, -tw / 2f, b.y() + m.l(6f), ss, argb(lineO, c), LEFT, box(b));
			} else {
				p.label(t, 0f, b.y() + m.l(6f), ss, argb(lineO, c), CENTER, box(b));
			}
			if (charging) {
				float y = b.y() + m.l(6f) + LINE * ss + lg;
				p.label(TERRAIN, -tw / 2f, y, ss, argb(lineO, 0xE6E9EF), LEFT, box(b));
				p.label(st, -tw / 2f + t1 + gap, y, ss, argb(lineO, sc), LEFT, box(b));
				if (f != null) {
					p.label(f.label(), -tw / 2f, y + LINE * ss + lg, ts, argb(lineO, AMBER), LEFT, box(b));
				}
			}
		}
		// the charge ring round the crosshair, and its flight outward as it fires
		float r = Math.max(m.l(32f), 10f);
		float w = Math.max(m.l(3f), 1f);
		// (on a dark ring a little wider than itself: a pale laser's charge reads against a bright sky or snow too)
		float under = w + 2f * Math.max(m.l(1.5f), 1f);
		int col = shown >= 0 ? lasers().get(shown).rgb() : 0xFFFFFF;
		if (!Float.isNaN(aim)) {
			p.ring(0f, 0f, r, under, argb(RING_UNDER, INK));
			p.ring(0f, 0f, r, w, argb(0.22f, 0xFFFFFF));
			float a = -TAU / 4f;
			p.arc(0f, 0f, r, w, a, a + TAU * Geo.clamp(drawn, 0f, 1f), argb(1f, col));
		} else if (!Float.isNaN(ringT)) {
			float q = 1f - ringT / 0.7f;
			float k = 1f - q * q * q;
			p.ring(0f, 0f, r * (1f + 1.4f * k), under, argb(RING_UNDER * (1f - k), INK));
			p.ring(0f, 0f, r * (1f + 1.4f * k), w, argb(1f - k, col));
		}
		labs = p.labs;
		return p.out;
	}
}
