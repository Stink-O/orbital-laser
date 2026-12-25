package dev.orbital.uplink;

import dev.orbital.Laser;
import dev.orbital.uplink.Geo.Back;
import dev.orbital.uplink.Geo.Fonts;
import dev.orbital.uplink.Geo.Lab;
import dev.orbital.uplink.Geo.Map;
import dev.orbital.uplink.Geo.Placed;
import dev.orbital.uplink.Geo.Rect;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * The Uplink's state, motion and input (uplink/mod.rs): the laser wheel as a view from orbit. One class of lasers at a time
 * as blades round a hub; the hub a to-scale target view of what the pointed laser does to the land ({@link Diagram}), its own
 * settings in a band under it; the plate under the wheel says what it leaves and what it does to the player
 * ({@link Catalog}). Point at a laser to see it, click to load it (the wheel closes); arrows either side and the scroll wheel
 * turn the class; SETTINGS opens a page of the rest. {@link Uplink} draws it each frame from the state here, every motion
 * frame-rate independent.
 *
 * <p>In order: what the client and the drawing share (a laser's {@link Row}s and the plate's tag; {@link Act}, what a click asks
 * of the client; {@link Hit}, what it lands on), the motion's helpers ({@link Spring}, {@link #ease}), the state, then opening,
 * turning and leaving, input ({@link #click}, the keys, [warn] the warning card's), the controls' motion ({@code fx},
 * {@code pill}), a frame ({@link #frame}, {@code step}: everything eased towards where it should be), and the layout (the hub's
 * size, the wheel's room between the screen's top and the plate). Its subclass {@link Uplink} draws it.
 */
public abstract class UplinkState {
	// ---- what the client and the drawing share: rows, the plate's tag, acts and hits ----

	/** A laser's own settings, a row each in the hub's band. */
	public enum Row {
		SOUND("BLAST SOUND"), KNOCK("KNOCKBACK"), FOLLOW("FOLLOW CAMERA"), IMPACT("IMPACT FRAMES"), FLASH("FLASHES"), CREASE("PATTERN"), WORM("TAKE"), VERSION("VERSION"), STEER("FOLLOW CURSOR"),
		APPROACH("APPROACH"), ARRIVAL("ARRIVAL"), COLOUR("COLOUR");

		public final String label;

		Row(String label) {
			this.label = label;
		}

		/** Its choices' names (none for the colours' swatches). */
		public String[] opts() {
			return switch (this) {
				case SOUND -> Wheel.SOUNDS;
				case KNOCK, FOLLOW, STEER -> ON_OFF;
				case IMPACT -> IMPACT_FX;
				case FLASH -> FULL_SOFT;
				case CREASE -> Wheel.FD_PATTERNS;
				case WORM -> HUNT_SCRIPTED;
				case VERSION -> VERSIONS;
				case APPROACH -> APPROACH_BUTTONS;
				case ARRIVAL -> ARRIVAL_BUTTONS;
				case COLOUR -> NO_OPTS;
			};
		}

		public int count() {
			return this == COLOUR ? Wheel.COLOUR_RGB.length : opts().length;
		}

		/** The choice picked, for laser `i`. */
		public int picked(Ctx c, int i) {
			return switch (this) {
				case SOUND -> {
					int s = Wheel.soundOf(lasers().get(i).key());
					yield s >= 0 && c.blastAlt[s] ? 1 : 0;
				}
				case KNOCK -> c.knock ? 0 : 1;
				case FOLLOW -> c.follow ? 0 : 1;
				case IMPACT -> Math.min(c.impact, 3);
				case FLASH -> c.impact == 0 ? 1 : 0;
				case CREASE -> c.pattern;
				case WORM -> c.wormScripted ? 1 : 0;
				case VERSION -> c.plasmaVersion;
				case STEER -> c.plasmaSteer ? 0 : 1;
				case APPROACH -> c.approach;
				case ARRIVAL -> c.arrival;
				case COLOUR -> c.colour;
			};
		}
	}

	public static final String[] IMPACT_FX = {"OFF", "KANADA", "BLACK FLASH", "CINEMATIC"};
	private static final String[] ON_OFF = {"ON", "OFF"}, FULL_SOFT = {"FULL", "SOFT"}, HUNT_SCRIPTED = {"HUNT", "SCRIPTED"}, VERSIONS = {"DEFAULT", "ALTERNATE", "LEGACY"}, NO_OPTS = {};
	private static final String[] APPROACH_BUTTONS = Wheel.buttons(Wheel.APPROACHES), ARRIVAL_BUTTONS = Wheel.buttons(Wheel.ARRIVALS);

	static List<Laser> lasers() {
		return Catalog.lasers();
	}

	/**
	 * A laser this game can't play here, and why: one the server or modpack switched off (`lasers.disabled`, told to the client
	 * as `PackRules`). The client sets {@link #UNAVAILABLE} as it starts; this class is in the common source set and can't name
	 * the client's classes. Shown as Horizon's native build shows its unplayable ones: greyed, its note on the plate.
	 */
	public static volatile java.util.function.Function<String, String> UNAVAILABLE = k -> null;

	public static String unavailable(String key) {
		return UNAVAILABLE.apply(key);
	}

	/** The lasers that push or carry the player, with a KNOCKBACK switch: every one the plate says PUSHES YOU or CARRIES YOU of (LaserUi.knocks). */
	public static boolean knocks(String key) {
		return LaserUi.of(key).knocks();
	}

	/**
	 * What the plate says laser `i` does to the player, as the settings stand, so it never says what will not happen: no push,
	 * carry or swallow with KNOCKBACK off, no swallow without terrain damage (the World Eater takes the player only with both).
	 */
	public static String plateTag(Ctx c, int i) {
		String key = lasers().get(i).key();
		String note = unavailable(key);
		if (note != null) {
			return note.toUpperCase(java.util.Locale.ROOT);
		}
		// (the loaded laser's effects still being built, for longer than a moment: the plate says that of it instead)
		if (i == c.loaded && c.loading >= Overlay.MOMENT) {
			return Overlay.LOADING;
		}
		StringBuilder b = new StringBuilder();
		for (Catalog.Effect e : Catalog.entry(key).effects()) {
			boolean happens = switch (e) {
				case PUSHES, CARRIES -> c.knock;
				case SWALLOWS -> c.knock && c.terrain;
				case MOVES, FLASHING -> true;
			};
			if (happens) {
				if (b.length() > 0) {
					b.append(", ");
				}
				b.append(e.label);
			}
		}
		return b.toString();
	}

	/** Laser `i` can't be loaded from the wheel: this game can't play it (nothing is locked for being slow: see {@link #warning}). */
	public static boolean refused(Ctx c, int i) {
		return unavailable(lasers().get(i).key()) != null;
	}

	/**
	 * [warn] The card picking laser `i` shows before it loads (null: none, it loads at once): a crash-risk block's own (Ctx.danger:
	 * always shown), else this PC's slow-PC warning (PcFit.struggle) unless the player turned it off for this laser (Ctx.noWarn).
	 */
	public static Warn warning(Ctx c, int i) {
		String key = lasers().get(i).key();
		Warn d = c.danger == null ? null : c.danger.apply(key);
		if (d != null) {
			return d;
		}
		return c.noWarn.contains(key) ? null : PcFit.struggle(c.pc, key);
	}

	/**
	 * What the plate says at its foot of laser `i` (null: nothing): Horizon's line about the player's view settings, and the
	 * port's notes with it (PcFit.notes), as many as fit the plate's two lines.
	 */
	abstract String plateNote(Ctx c, int i);

	/** What the plate says of laser `i` when the player's view settings won't show its strike (null: nothing). */
	public static Catalog.Far plateFar(Ctx c, int i) {
		if (unavailable(lasers().get(i).key()) != null) {
			return null;
		}
		return c.view == null ? null : Catalog.farNote(i, c.view);
	}

	private static final HashMap<String, List<Row>> ROWS = new HashMap<>();

	/**
	 * Laser `i`'s own settings, in the order the band shows them: a ship's APPROACH, ARRIVAL and COLOUR; anything else's BLAST
	 * SOUND, its own row, KNOCKBACK and FOLLOW CAMERA, as its LaserUi line has them.
	 */
	public static List<Row> rows(int i) {
		Laser l = lasers().get(i);
		return ROWS.computeIfAbsent(l.key(), k -> {
			if (l.isShip()) {
				return List.of(Row.APPROACH, Row.ARRIVAL, Row.COLOUR);
			}
			LaserUi u = LaserUi.of(k);
			List<Row> v = new ArrayList<>();
			if (u.sound() >= 0) {
				v.add(Row.SOUND);
			}
			if (u.own() != null) {
				v.add(u.own());
			}
			if (u.own() == Row.VERSION) {
				v.add(Row.STEER); // (the Plasma alone: its beam goes where they look, or stays)
			}
			if (u.knocks()) {
				v.add(Row.KNOCK);
			}
			if (u.follows()) {
				v.add(Row.FOLLOW);
			}
			return List.copyOf(v);
		});
	}

	/** What a click on the wheel asks of the client. */
	public sealed interface Act {
		record Nothing() implements Act {}

		/** Load this laser (the wheel closes). */
		record Load(int i) implements Act {}

		record Refused() implements Act {}

		record Terrain(boolean on) implements Act {}

		/** 0 FULL, 1 FAST, 2 PERFORMANCE. */
		record Quality(int q) implements Act {}

		record Panel(boolean on) implements Act {}

		record Fly(float v) implements Act {}

		/** A field took the keyboard (the speed's or the seed's). */
		record Field() implements Act {}

		record SeedLock(boolean on) implements Act {}

		record Stop() implements Act {}

		/** The port's own: QUALITY set to the tier recommended for this PC (0 FULL, 1 FAST, 2 PERFORMANCE). */
		record Apply(int q) implements Act {}

		/** The port's own: this PC tested again. */
		record TestPc() implements Act {}

		/** [warn] The warning card opened over laser `i` (nothing loaded yet). */
		record Warned(int i) implements Act {}

		/** [warn] LOAD ANYWAY on the warning card: load laser `i` (the wheel closes); `noAsk`, DON'T ASK AGAIN was on: never warn of it again. */
		record LoadAnyway(int i, boolean noAsk) implements Act {}

		/** [warn] The warning card's DON'T ASK AGAIN switched (taken only with LOAD ANYWAY). */
		record NoAsk(boolean on) implements Act {}

		/** [warn] The settings page's SLOW-PC WARNINGS: ASK AGAIN, every laser's warning card back. */
		record AskAgain() implements Act {}

		/** The port's own: FAR LAND, 0 STRIKES, 1 ALWAYS, 2 OFF (client/farland/FarLand: a coarse land past the render distance, under strikes or all the time). */
		record FarLand(int k) implements Act {}

		/** [auto] The port's own: FOLD SMOOTHING, 0 AUTO, 1 ON, 2 OFF (client/warp/FoldAuto: the Fold's early grid). */
		record FoldEarly(int k) implements Act {}

		/** SEASONAL EVENTS: 0 OFF, 1 ON. */
		record Seasonal(int k) implements Act {}

		/** A laser's setting: the row, the choice, the laser. */
		record Opt(Row row, int k, int i) implements Act {}

		/** The class turned, or the settings page opened or shut. */
		record Turned() implements Act {}
	}

	public static final Act NOTHING = new Act.Nothing(), TURNED = new Act.Turned(), REFUSED = new Act.Refused();

	/** What a click lands on. */
	public sealed interface Hit {
		record Terrain() implements Hit {}

		record Settings() implements Hit {}

		record Stop() implements Hit {}

		record Arrow(int dir) implements Hit {}

		record Opt(Row row, int k, int i) implements Hit {}

		record Back() implements Hit {}

		/** The settings page's panel itself (a click on it outside its controls does nothing). */
		record Sheet() implements Hit {}

		record SheetTerrain(boolean on) implements Hit {}

		record SheetQuality(int q) implements Hit {}

		/** The panel row's ON (true) and OFF (false): Horizon's SHOW LOADED LASER, the port's page's HUD PANEL. */
		record SheetPanel(boolean on) implements Hit {}

		/** The flying speed's bar: its left and width. */
		record FlyBar(float x0, float w) implements Hit {}

		record FlyField() implements Hit {}

		record SeedField() implements Hit {}

		record SeedLock(boolean on) implements Hit {}

		/** The port's own: THIS PC's APPLY, TEST MY PC, and SHOW ALL LASERS. */
		record SheetApply(int q) implements Hit {}

		record SheetTest() implements Hit {}

		/** [warn] SLOW-PC WARNINGS' ASK AGAIN. */
		record SheetAskAgain() implements Hit {}

		/** [warn] The warning card's LOAD ANYWAY, and its DON'T ASK AGAIN switch (its ON and OFF). Its BACK is Back, its panel Sheet. */
		record WarnLoad() implements Hit {}

		record WarnAsk(boolean on) implements Hit {}

		/** The port's own: the FAR LAND row's STRIKES (0), ALWAYS (1) and OFF (2), shown only without a far-terrain mod. */
		record SheetFarLand(int k) implements Hit {}

		/** [auto] The port's own: the FOLD SMOOTHING row's AUTO (0), ON (1) and OFF (2). */
		record SheetFoldEarly(int k) implements Hit {}

		record SheetSeasonal(int k) implements Hit {}

		/** The plate (a click on it does nothing). */
		record Plate() implements Hit {}

		/** The port's own panels on the wheel's main view (FLY SPEED's): a click on one outside its controls does nothing. */
		record Panel() implements Hit {}
	}

	public static final Hit H_TERRAIN = new Hit.Terrain(), H_SETTINGS = new Hit.Settings(), H_STOP = new Hit.Stop(), H_BACK = new Hit.Back(),
			H_SHEET = new Hit.Sheet(), H_FLYFIELD = new Hit.FlyField(), H_SEEDFIELD = new Hit.SeedField(), H_PLATE = new Hit.Plate(),
			H_FLYBAR = new Hit.FlyBar(0f, 0f), H_WARN_LOAD = new Hit.WarnLoad(), H_ASK_AGAIN = new Hit.SheetAskAgain(), H_TEST = new Hit.SheetTest(),
			H_PANEL = new Hit.Panel();

	/** A region a click can land on. */
	public record HitAt(Back back, Hit hit) {}

	// ---- the motion's helpers ----

	/** A critically damped spring: a soft start and a soft stop, no overshoot from rest. */
	public static final class Spring {
		public float x, v;

		public Spring(float x) {
			this.x = x;
		}

		public void to(float t, float w, float dt) {
			float x0 = x - t, v0 = v;
			float e = (float) Math.exp(-w * dt);
			x = t + (x0 + (v0 + w * x0) * dt) * e;
			v = (v0 - w * (v0 + w * x0) * dt) * e;
		}
	}

	/** How fast the backdrop comes in as the wheel opens: the share of what is still to come that a sixtieth of a second brings. */
	public static final float VEIL_IN = 0.2f;

	/** What opens closes on its target without passing it, at the same speed at any frame rate. */
	public static float ease(float x, float t, float rate, float dt) {
		return x + (t - x) * (1f - pow60(1f - rate, dt));
	}

	/** `base` to the power of `dt` seconds' sixtieths. */
	public static float pow60(float base, float dt) {
		return (float) Math.pow(base, dt * 60f);
	}

	/** A soft ease of a share 0..1. */
	public static float soft(float p) {
		p = Geo.clamp(p, 0f, 1f);
		return p * p * (3f - 2f * p);
	}

	/** A blade's motion: its turn (degrees), scale and opacity, the pointer's light on it and the pick's flash, moving to targets that take effect at `goAt`. */
	static final class Blade {
		final int i;
		float a, s, o, hv, flash;
		boolean go;
		float goAt, goA, goS, goO;
		float ta, ts, to;
		/** When its click is due on the wheel's clock (NaN: none is): set as it starts coming in ({@link UplinkState#CLICK_AFTER}). */
		float clickAt = Float.NaN;

		Blade(int i, float rot) {
			this.i = i;
			a = rot;
			s = 0.15f;
			ta = rot;
			ts = 0.15f;
		}

		void go(float at, float a, float s, float o) {
			go = true;
			goAt = at;
			goA = a;
			goS = s;
			goO = o;
		}
	}

	/** The plate's motion: the name sliding as it changes, the facts fading over, the picture's two slots crossfading. */
	static final class PlateState {
		int name = -1, old = -1;
		float nameT;
		int stats = -1;
		float statsO;
		/** What it says the laser does to the player, as shown: it fades over with the facts when a setting changes it. */
		String tag = "";
		/** What it says at its foot (the player's view settings, and the port's notes), as shown: it fades over with the facts too. */
		String note;
		final int[] art = {-1, -1};
		final float[] artA = {0f, 0f};
		int artOn;
	}

	static final class Fx {
		final Hit h;
		float hover, press, state;

		Fx(Hit h, float hover, float press, float state) {
			this.h = h;
			this.hover = hover;
			this.press = press;
			this.state = state;
		}
	}

	static final class Pill {
		final int key;
		final Spring x, w, d;

		Pill(int key, float x, float w, float d) {
			this.key = key;
			this.x = new Spring(x);
			this.w = new Spring(w);
			this.d = new Spring(d);
		}
	}

	// ---- the state ----

	/** The class shown, the laser pointed at (-1: none). */
	public int group;
	public int focus = -1;
	/** The fields' typing: what has been typed while one has the keyboard (null: neither has it), and whether it is the seed's. */
	public String typing;
	public boolean seedTyping;
	/** How much the loaded laser's blade and the plate say LOADING, eased: in only once the wait has lasted a moment. */
	float loadO;
	/** The laser picked (-1: none), and when: the wheel closes as its motion ends (`finished`). */
	public int picked = -1;
	float pickedT;
	/** When the game closed the wheel's screen itself (NaN: it has not): from then only its leaving is drawn, over the game. */
	public float left = Float.NaN;
	/** A laser this game can't play was clicked: its note on the plate lights for a moment (1, fading to 0). */
	float nudge;
	/** The settings page: open, how far the hub's circle has opened out into its panel, its rows' opacity, when they came. */
	public boolean sheet;
	float sheetO, sheetT, rowsO;
	/** The page's backing as drawn last. */
	public Rect sheetRect;
	/**
	 * [warn] The page is the warning card (opened out of the plate, not the hub): kept as it goes back, until another page opens.
	 * The laser it warns of, what it says (as it opened), its DON'T ASK AGAIN, and which of its controls the keyboard is on
	 * (WK_ASK, WK_BACK, WK_LOAD).
	 */
	public boolean warnPage;
	public int warn = -1;
	public Warn card;
	public boolean noAsk;
	public int warnKey;
	public static final int WK_ASK = 0, WK_BACK = 1, WK_LOAD = 2;
	/** [warn] The plate as last drawn (the warning card opens out of it). */
	Rect plateRect;
	final List<Fx> fx = new ArrayList<>();
	final List<Pill> pills = new ArrayList<>();
	/** The flying speed's bar: where its fill ends, eased (0 to 1 along it). */
	final Spring flyS = new Spring(Float.NaN);
	/** The target view's reach, eased (its log), where it goes, and its labelled rings, each with its opacity. */
	Spring ext;
	float extTo;
	List<float[]> marks = new ArrayList<>();
	float now;
	float coreS = 0.82f, coreO;
	/** How much of the backdrop is there: rising from none as the wheel opens, 1 while it is up, then fading as the wheel does. */
	float veil;
	float uiO;
	List<Integer> mem = List.of();
	List<Blade> blades = new ArrayList<>();
	/**
	 * The blades whose click came due since {@link #takeArrivals} was last called: each its place in the class and the class's
	 * size ({j, n}). Only blades coming in (opening, a class turning in), not those shutting or turning away. For the client's
	 * sounds (client/wheel/UiSounds); nothing drawn depends on it.
	 */
	private final List<int[]> arrivals = new ArrayList<>();
	/** The scale's ease rate (per 1/60 s) a blade's coming in runs at (and so where its click falls). */
	static final float SCALE_RATE = 0.17f;
	/**
	 * A blade's click is due this long after it starts coming in: as it is halfway out (~0.06 s; the owner's pick on 2026-12-07 of
	 * start, half, 90% out and a timed curve stopping dead). Timed on the wheel's own clock, the one its motion runs on, so a
	 * slow frame as the wheel opens moves both together.
	 */
	static final float CLICK_AFTER = (float) (Math.log(0.5) / (60.0 * Math.log(1.0 - SCALE_RATE)));
	/** A class turning: when the next one comes in (NaN: none is), which, and which way. */
	float turningAt = Float.NaN;
	int turningG;
	float turningDir;
	float scrolled = -1f;
	Spring h;
	/** The ring outside the hub (the gap, the blades, the orbit) as a share of its design size, eased. */
	Spring z = new Spring(1f);
	float zTo = 1f;
	/** A load with the wheel staying open: the laser loaded before (-1: none), and when. */
	int loadFrom = -1;
	float loadT = -1f;
	/** The plate's top as last drawn, and on which GUI: the wheel keeps clear of it. */
	Map plateYMap;
	float plateY;
	/** How the plate's facts are set on this GUI. */
	Map plateFitMap;
	Object plateFit;
	/** Whether the player's view settings fall short of any laser, for the settings last asked about. */
	Catalog.View farAnyFor;
	boolean farAny;
	Spring dr, dy = new Spring(0f), fl = new Spring(0f), reach = new Spring(0f), you = new Spring(0f);
	final Spring[] cr = new Spring[Diagram.RIM];
	int colour;
	int targetOf = -1;
	/** The extras' two slots (a laser, opacity, scale, fading in or out). */
	final int[] xsI = {-1, -1};
	final float[] xsO = {0f, 0f}, xsS = {1f, 1f}, xsT = {0f, 0f};
	int xsOn;
	int clsG = -1;
	float clsO, clsR, clsDir = 1f;
	float needA = -90f, needO;
	/** The laser whose rows the band shows (-1: none), since when. */
	int hubFor = -1;
	float rowsT;
	/** What is pointed at as the cursor crosses the blades: since when, and what was before a run of brief crossings. */
	float focusT;
	int focusWas = -1;
	/** The laser shown, and since when (the band follows it once it has held BRIEF). */
	int shownLast = -1;
	float shownT;
	final PlateState plate = new PlateState();
	float drift;
	float dt = 1f / 60f;
	boolean hasCursor;
	float cursorX, cursorY;
	/** The speed a click on the bar would give, while the cursor is on it (NaN: it is not). */
	public float barHover = Float.NaN;
	/** The flying speed's bar while the button pressed on it is held (null: it is not): the speed follows the pointer along it. */
	Hit.FlyBar dragging;
	public Map map;
	final Fonts fonts;
	final HashMap<String, Placed> places = new HashMap<>();
	/** The blades' blocks as BladeLayout laid them, by class shown and what each says under its name (Uplink.laid). */
	final HashMap<String, BladeLayout.Laid[]> laidCache = new HashMap<>();
	Map placesMap;
	final HashMap<Integer, Proj> proj = new HashMap<>();
	/** What the last paint drew where: the regions a click can land on (the last on top), and for the tests its labels, solids and blades. */
	List<HitAt> hits = new ArrayList<>();
	public List<Lab> labs = new ArrayList<>();
	public List<Pen.Solid> solids = new ArrayList<>();
	public List<Back.Wedge> wedges = new ArrayList<>();
	/** The wheel's outermost line as drawn (its middle and radius; null: none) and the plates on its orbit, for the audit. */
	public float[] rim;
	public final List<Rect> onOrbit = new ArrayList<>();

	// ---- opening, turning and leaving ----

	protected UplinkState(Ctx c, Map map, Geo.Widths widths) {
		this.map = map;
		this.fonts = new Fonts(widths);
		String key = lasers().get(c.loaded).key();
		group = Catalog.entry(key).cls();
		float e = Diagram.extent(key);
		ext = new Spring((float) Math.log(e));
		extTo = e;
		for (float k : Diagram.marks(e)) {
			marks.add(new float[] {k, 1f});
		}
		h = new Spring(map.l(Geo.BASE) * 0.7f);
		dr = new Spring(map.l(Geo.BASE - 10f));
		for (int k = 0; k < cr.length; k++) {
			cr[k] = new Spring(0f);
		}
		colour = lasers().get(c.loaded).rgb();
		hubFor = rows(c.loaded).isEmpty() ? -1 : c.loaded;
		shownLast = c.loaded;
	}

	/** The blades that began coming into place since the last call ({j, n} each, see {@link #arrivals}), and forgets them. */
	public final List<int[]> takeArrivals() {
		if (arrivals.isEmpty()) {
			return List.of();
		}
		List<int[]> out = new ArrayList<>(arrivals);
		arrivals.clear();
		return out;
	}

	/** The wheel opening on the loaded laser's class (after the constructor: the plate is measured by the drawing). */
	protected final void opened(Ctx c) {
		build(group, -55f);
		openBlades();
		target(c.loaded, true);
		// (the plate measured once, so the wheel opens already clear of it)
		measurePlate(c);
		zTo = zFor(c);
		z = new Spring(zTo);
	}

	abstract List<Shape> paint(Ctx c);

	abstract void plate(Pen p, Ctx c, int shown, float o, List<HitAt> hits, boolean open);

	/** The laser shown: the one pointed at, or the loaded one. */
	public int shown(Ctx c) {
		return focus >= 0 ? focus : c.loaded;
	}

	/** Since when the wheel is going (a pick, or the game having closed its screen), NaN if it is not. */
	float going() {
		return picked >= 0 ? pickedT : left;
	}

	public boolean isGoing() {
		return !Float.isNaN(going());
	}

	public boolean hasLeft() {
		return !Float.isNaN(left);
	}

	/** The pick's or the leaving's motion is over: the screen can close, the wheel go. */
	public boolean finished() {
		return isGoing() && now - going() >= 0.56f;
	}

	/**
	 * The game closed the wheel's screen: the wheel leaves as a pick does (the blades shut, it fades out), drawn over the game
	 * from now on; the keyboard and the settings page let go.
	 */
	public void leave() {
		if (hasLeft()) {
			return;
		}
		left = now;
		typing = null;
		seedTyping = false;
		sheet = false;
		if (picked < 0) {
			focus = -1;
			for (int j = 0; j < blades.size(); j++) {
				blades.get(j).go(now + 0.04f + j * 0.012f, 55f, 0.15f, 0f);
			}
		}
	}

	/** The plate measured as it will stand, for the wheel's room. */
	private void measurePlate(Ctx c) {
		int i = shown(c);
		plate.tag = plateTag(c, i);
		plate.note = plateNote(c, i);
		plate.stats = i;
		Pen p = new Pen(fonts, map);
		plate(p, c, i, 1f, new ArrayList<>(), false);
	}

	private void build(int g, float rot) {
		mem = Catalog.members(g);
		blades = new ArrayList<>();
		for (int i : mem) {
			blades.add(new Blade(i, rot));
		}
	}

	/** The lasers the wheel shows changed (Catalog.hide) while it is open: the class's blades made again, folded away under the settings page or out. */
	public void relist() {
		focus = -1;
		focusWas = -1;
		if (isGoing()) {
			return; // (only its leaving is left to draw)
		}
		build(group, 0f);
		if (!sheet) {
			openBlades();
		}
	}

	private void openBlades() {
		for (int j = 0; j < blades.size(); j++) {
			blades.get(j).go(now + 0.04f + j * 0.026f, 0f, 1f, 1f);
		}
	}

	private void shut(float rot) {
		for (int j = 0; j < blades.size(); j++) {
			blades.get(j).go(now + j * 0.012f, rot, 0.15f, 0f);
		}
	}

	/** Turn to class `g` (`dir` the way the arrows went). */
	public void setGroup(int g, float dir) {
		g = g % Catalog.CLASSES.length;
		if (g == group) {
			return;
		}
		group = g;
		focus = -1;
		focusWas = -1;
		clsDir = dir;
		shut(dir * 55f);
		turningAt = now + 0.21f;
		turningG = g;
		turningDir = dir;
	}

	public void turn(int dir) {
		int n = Catalog.CLASSES.length;
		setGroup(Math.floorMod(group + dir, n), dir);
	}

	/** Whether the class can turn now: not under the settings page, nor as the wheel goes. */
	public boolean canTurn() {
		return !sheet && !isGoing();
	}

	// ---- input ----

	/** The scroll wheel's notches: a class a turn (at most one every TURN_GAP). Whether it turned. */
	public boolean scroll(float notches) {
		if (Math.abs(notches) < 0.5f) {
			return false;
		}
		return keyTurn(notches > 0f ? -1 : 1);
	}

	/**
	 * The class turned by a key or the scroll wheel (`dir` -1 the one before, as the left arrow): at most one every TURN_GAP,
	 * however fast a held key repeats, so each turn is seen. Whether it turned.
	 */
	public boolean keyTurn(int dir) {
		if (!canTurn() || now - scrolled < TURN_GAP) {
			return false;
		}
		scrolled = now;
		turn(dir);
		return true;
	}

	/** Enter: the laser shown loaded, as a click on its blade loads it; on the wheel only (not under the settings page, nor as it goes). */
	public Act enter(Ctx c) {
		if (warnOpen()) {
			return warnPress(); // [warn]
		}
		if (!canTurn()) {
			return NOTHING;
		}
		int i = shown(c);
		if (refused(c, i)) {
			return REFUSED;
		}
		return pickOrWarn(c, i);
	}

	/** [warn] Laser `i` picked: loaded, or its warning card opened first (UplinkState.warning). */
	private Act pickOrWarn(Ctx c, int i) {
		Warn w = warning(c, i);
		if (w != null) {
			openWarn(i, w);
			return new Act.Warned(i);
		}
		pick(i);
		return new Act.Load(i);
	}

	/** The diagram's, the plate's and the band's targets for the laser shown. */
	private void target(int i, boolean atOnce) {
		if (targetOf == i && !atOnce) {
			return;
		}
		targetOf = i;
		Proj p = proj.computeIfAbsent(i, k -> Proj.get(lasers().get(k).key()));
		if (atOnce) {
			for (int k = 0; k < cr.length; k++) {
				cr[k] = new Spring(p.rim[k]);
			}
			fl = new Spring(p.flattens);
			reach = new Spring(p.reach);
			you = new Spring(p.you);
		}
		colour = lasers().get(i).rgb();
		extTo = Diagram.extent(lasers().get(i).key());
		if (atOnce) {
			ext = new Spring((float) Math.log(extTo));
		}
		if (xsI[xsOn] != i) {
			xsT[xsOn] = 0f;
			xsOn ^= 1;
			xsI[xsOn] = i;
			xsO[xsOn] = 0f;
			xsS[xsOn] = 0.94f;
			xsT[xsOn] = 1f;
		}
		if (atOnce) {
			xsO[xsOn] = 1f;
			xsS[xsOn] = 1f;
		}
	}

	/**
	 * Where the cursor is: what is pointed at follows it (over the hub it stays, so the band's settings can be reached; away
	 * from the wheel, nothing).
	 */
	private void point(float x, float y) {
		if (sheet || isGoing()) {
			return;
		}
		float[] w = wheel();
		float r = Geo.hypot(x - w[0], y - w[1]);
		float hub = h.x * coreS;
		if (r < hub - map.l(2f)) {
			// over the hub what is pointed at stays; a blade only crossed on the way in gives way to what was before
			if (focus != focusWas && now - focusT < BRIEF) {
				focus = focusWas;
				focusT = now - BRIEF;
			}
			return;
		}
		float r1 = hub + w[2] * coreS * map.l(Geo.GAP + Geo.BW);
		int f = r <= r1 + map.l(REACH) ? bladeAt(x, y) : -1;
		if (f != focus) {
			if (now - focusT >= BRIEF) {
				focusWas = focus;
			}
			focusT = now;
			focus = f;
		}
	}

	/**
	 * The laser whose blade lies towards (x, y), -1 for none. As the class turns it is the class coming in that answers, where
	 * its blades will stand: a quick click after a turn never loads a laser of the class just left.
	 */
	int bladeAt(float x, float y) {
		float[] w = wheel();
		float a = (float) Math.toDegrees(Math.atan2(y - w[1], x - w[0]));
		List<Integer> m = Float.isNaN(turningAt) ? mem : Catalog.members(turningG);
		int n = m.size(), best = -1;
		float bestD = Float.POSITIVE_INFINITY;
		for (int j = 0; j < n; j++) {
			float d = Math.abs(Geo.rem(mid(j, n) - a + 540f, 360f) - 180f);
			if (d < bestD) {
				bestD = d;
				best = j;
			}
		}
		return best < 0 ? -1 : m.get(best);
	}

	/** The middle of laser `i`'s blade as it stands (for a script to point or click at), or null if its class is not the one shown. */
	public float[] bladeMiddle(int i) {
		int n = mem.size(), j = mem.indexOf(i);
		if (j < 0) {
			return null;
		}
		float[] w = wheel();
		float r = h.x * coreS + w[2] * coreS * map.l(Geo.GAP + Geo.BW / 2f);
		float a = Geo.rad(mid(j, n));
		return new float[] {w[0] + Geo.cos(a) * r, w[1] + Geo.sin(a) * r};
	}

	/** The middle of the region a click on `want` lands on, from the last paint, or null if there is none. */
	public float[] middleOf(Hit want) {
		for (HitAt at : hits) {
			if (at.hit().equals(want) && at.back() instanceof Back.Box b) {
				return new float[] {b.b().x() + b.b().w() / 2f, b.b().y() + b.b().h() / 2f};
			}
		}
		return null;
	}

	/** The regions a click can land on, from the last paint (the last on top). */
	public List<HitAt> hits() {
		return hits;
	}

	/** What lies under the cursor, from the last paint: a control, or null. */
	public Hit hit(float x, float y) {
		Rect at = Geo.rect(x, y, 0f, 0f);
		for (int k = hits.size() - 1; k >= 0; k--) {
			if (hits.get(k).back().holds(at, 0f)) {
				return hits.get(k).hit();
			}
		}
		return null;
	}

	/** A click at (x, y). */
	public Act click(float x, float y, Ctx c) {
		if (isGoing()) {
			return NOTHING;
		}
		Hit hit = hit(x, y);
		dragging = null;
		if (hit != null) {
			press(hit);
		}
		// (a click anywhere but the field takes the keyboard from it)
		Hit field = seedTyping ? H_SEEDFIELD : H_FLYFIELD;
		if (typing != null && !field.equals(hit)) {
			typing = null;
			seedTyping = false;
		}
		switch (hit) {
			case Hit.Terrain t -> {
				return new Act.Terrain(!c.terrain);
			}
			case Hit.Settings s -> {
				openSheet();
				return TURNED;
			}
			case Hit.Back b -> {
				shutSheet();
				return TURNED;
			}
			case Hit.Stop s -> {
				return new Act.Stop();
			}
			case Hit.Arrow a -> {
				turn(a.dir());
				return TURNED;
			}
			case Hit.Opt o -> {
				return new Act.Opt(o.row(), o.k(), o.i());
			}
			case Hit.Sheet s -> {
				return NOTHING;
			}
			case Hit.Plate p -> {
				return NOTHING;
			}
			case Hit.SheetTerrain t -> {
				return new Act.Terrain(t.on());
			}
			case Hit.SheetQuality q -> {
				return new Act.Quality(q.q());
			}
			case Hit.SheetPanel p -> {
				return new Act.Panel(p.on());
			}
			case Hit.FlyBar b -> {
				// (and held: the speed follows the pointer until the button is let go, see drag)
				dragging = b;
				return new Act.Fly(Wheel.barSpeed((x - b.x0()) / b.w()));
			}
			case Hit.Panel n -> {
				return NOTHING;
			}
			case Hit.FlyField f -> {
				if (seedTyping) {
					typing = null;
				}
				seedTyping = false;
				if (typing == null) {
					typing = "";
				}
				return new Act.Field();
			}
			case Hit.SeedField f -> {
				if (!seedTyping) {
					typing = null;
				}
				seedTyping = true;
				if (typing == null) {
					typing = "";
				}
				return new Act.Field();
			}
			case Hit.SeedLock l -> {
				return new Act.SeedLock(l.on());
			}
			case Hit.SheetApply a -> {
				return new Act.Apply(a.q());
			}
			case Hit.SheetTest t -> {
				return new Act.TestPc();
			}
			case Hit.SheetAskAgain a -> {
				return new Act.AskAgain();
			}
			case Hit.WarnLoad w -> {
				return loadAnyway();
			}
			case Hit.WarnAsk a -> {
				noAsk = a.on();
				warnKey = WK_ASK;
				return new Act.NoAsk(noAsk);
			}
			case Hit.SheetFarLand f -> {
				return new Act.FarLand(f.k());
			}
			case Hit.SheetFoldEarly f -> {
				return new Act.FoldEarly(f.k()); // [auto]
			}
			case Hit.SheetSeasonal f -> {
				return new Act.Seasonal(f.k());
			}
			case null -> {
				if (sheet) {
					shutSheet();
					return TURNED;
				}
				float[] w = wheel();
				float r = Geo.hypot(x - w[0], y - w[1]);
				float hub = h.x * coreS;
				float r1 = hub + w[2] * coreS * map.l(Geo.GAP + Geo.BW);
				// (as far out as a blade lights under the pointer: a lit blade is one a click loads)
				if (r < hub - map.l(2f) || r > r1 + map.l(REACH)) {
					return NOTHING;
				}
				int i = bladeAt(x, y);
				if (i < 0) {
					return NOTHING;
				}
				if (refused(c, i)) {
					nudge = 1f;
					return REFUSED;
				}
				return pickOrWarn(c, i);
			}
		}
	}

	/**
	 * The pointer moved to `x` with the button held: while that press began on the flying speed's bar, the speed where the pointer
	 * is along it (past its ends, its ends: 1x and 40x); else nothing. The port's own (the owner 2026-12-08: holding the mouse on the bar
	 * should drag).
	 */
	public Act drag(float x) {
		if (dragging == null || isGoing()) {
			dragging = null;
			return NOTHING;
		}
		return new Act.Fly(Wheel.barSpeed((x - dragging.x0()) / dragging.w()));
	}

	/** The button let go: a drag along the bar ends. */
	public void release() {
		dragging = null;
	}

	/** Whether the flying speed's bar is being dragged. */
	public boolean dragging() {
		return dragging != null;
	}

	/** The settings page opening: the blades fold into the hub as its circle opens out into the page. */
	private void openSheet() {
		sheet = true;
		warnPage = false;
		focus = -1;
		for (int j = 0; j < blades.size(); j++) {
			blades.get(j).go(now + j * 0.012f, 0f, 0.62f, 0f);
		}
	}

	/**
	 * [warn] The warning card opening over laser `i`: the settings page's motion (the blades fold away, its rows come in once it is
	 * whole), opening out of the plate. The keyboard starts on LOAD ANYWAY where it is offered (Enter again loads, as Enter
	 * picked it), else on BACK.
	 */
	private void openWarn(int i, Warn w) {
		openSheet();
		// (the laser stays the one shown: the plate under the card is its, and BACK leaves it pointed at, Enter picking it again)
		focus = i;
		focusT = now - BRIEF;
		warnPage = true;
		warn = i;
		card = w;
		noAsk = false;
		warnKey = w.canLoad() ? WK_LOAD : WK_BACK;
	}

	/** [warn] Whether the warning card is open (not going back). */
	public boolean warnOpen() {
		return sheet && warnPage;
	}

	/** [warn] Whether the warning card's controls take input yet (its rows in): a key held from the pick never goes through it. */
	public boolean warnLive() {
		return warnOpen() && rowsO > 0.5f && !isGoing();
	}

	/** [warn] LOAD ANYWAY: the card goes back as the laser is picked and the wheel closes. */
	private Act loadAnyway() {
		int i = warn;
		if (!warnOpen() || i < 0 || card == null || !card.canLoad()) {
			return NOTHING;
		}
		boolean skip = noAsk && card.askable();
		shutSheet();
		pick(i);
		return new Act.LoadAnyway(i, skip);
	}

	/** [warn] Escape: the warning card goes back (BACK), the wheel staying open. Whether it was open. */
	public boolean escape() {
		if (!warnOpen()) {
			return false;
		}
		shutSheet();
		return true;
	}

	/** [warn] The warning card's controls in the keyboard's order, as offered. */
	private int[] warnKeys() {
		if (card == null) {
			return new int[] {WK_BACK};
		}
		return card.askable() ? card.canLoad() ? new int[] {WK_ASK, WK_BACK, WK_LOAD} : new int[] {WK_ASK, WK_BACK}
				: card.canLoad() ? new int[] {WK_BACK, WK_LOAD} : new int[] {WK_BACK};
	}

	/** [warn] The arrows and Tab on the warning card: the keyboard to the control before (-1) or after (1). Whether it moved. */
	public boolean warnMove(int dir) {
		if (!warnLive()) {
			return false;
		}
		int[] k = warnKeys();
		int at = 0;
		for (int j = 0; j < k.length; j++) {
			if (k[j] == warnKey) {
				at = j;
			}
		}
		int to = Math.max(0, Math.min(k.length - 1, at + dir));
		if (to == at) {
			return false;
		}
		warnKey = k[to];
		return true;
	}

	/** [warn] Enter or Space on the warning card: the control the keyboard is on, as a click on it. */
	public Act warnPress() {
		if (!warnLive()) {
			return NOTHING;
		}
		Hit h = switch (warnKey) {
			case WK_ASK -> new Hit.WarnAsk(!noAsk);
			case WK_LOAD -> H_WARN_LOAD;
			default -> H_BACK;
		};
		press(h);
		return switch (warnKey) {
			case WK_ASK -> {
				noAsk = !noAsk;
				yield new Act.NoAsk(noAsk);
			}
			case WK_LOAD -> loadAnyway();
			default -> {
				shutSheet();
				yield TURNED;
			}
		};
	}

	/** The page going back: its rows go, it draws back into the hub, and the blades come out again. */
	public void shutSheet() {
		if (!sheet) {
			return;
		}
		sheet = false;
		typing = null;
		seedTyping = false;
		for (int j = 0; j < blades.size(); j++) {
			blades.get(j).go(now + 0.3f + j * 0.026f, 0f, 1f, 1f);
		}
	}

	// ---- the controls' motion, and what the drawing asks of the state ----

	/** A control as its motion is kept: the bar by itself, wherever it lies. */
	private static Hit fxKey(Hit h) {
		return h instanceof Hit.FlyBar ? H_FLYBAR : h;
	}

	/**
	 * A control's eased hover (towards the cursor being on it), press (a flash at the click, fading) and state (towards `on`:
	 * a switch on, a field with the keyboard), moved on by this frame: {hover, press, state}.
	 */
	float[] fx(Hit h, Hit hover, boolean on) {
		h = fxKey(h);
		boolean lit = hover != null && fxKey(hover).equals(h);
		Fx e = null;
		for (Fx q : fx) {
			if (q.h.equals(h)) {
				e = q;
				break;
			}
		}
		if (e == null) {
			e = new Fx(h, 0f, 0f, on ? 1f : 0f);
			fx.add(e);
		}
		e.hover = ease(e.hover, lit ? 1f : 0f, 0.22f, dt);
		e.press = ease(e.press, 0f, 0.1f, dt);
		e.state = ease(e.state, on ? 1f : 0f, 0.2f, dt);
		return new float[] {e.hover, e.press, e.state};
	}

	private void press(Hit h) {
		h = fxKey(h);
		for (Fx q : fx) {
			if (q.h.equals(h)) {
				q.press = 1f;
				return;
			}
		}
		fx.add(new Fx(h, 0f, 1f, 0f));
	}

	/** A row's pill (its left, its width, how far under the row's first line), sliding to the choice at `x`, `w`, `down`; where it is now. */
	float[] pill(int key, float x, float w, float down) {
		Pill e = null;
		for (Pill q : pills) {
			if (q.key == key) {
				e = q;
				break;
			}
		}
		if (e == null) {
			e = new Pill(key, x, w, down);
			pills.add(e);
		}
		e.x.to(x, 18f, dt);
		e.w.to(w, 18f, dt);
		e.d.to(down, 18f, dt);
		return new float[] {e.x.x, e.w.x, e.d.x};
	}

	/** The page's eased fill of the flying speed's bar (0 to 1), towards `t`. */
	float flyFill(float t) {
		if (Float.isNaN(flyS.x) || dragging != null) {
			// (while dragged it keeps to the pointer, no easing behind it)
			flyS.x = t;
			flyS.v = 0f;
		}
		flyS.to(t, 16f, dt);
		return flyS.x;
	}

	/**
	 * How much of the backdrop (the world's blur and dim under the wheel) is there: none as the wheel opens, coming in with it,
	 * all of it while the wheel is up, then fading exactly as the wheel itself does, to next to none as the wheel is gone.
	 */
	public float veil() {
		return veil;
	}

	/** A wheel opened while the last one's leaving still lingered: its backdrop goes on from what was left of that one's. */
	public void veilFrom(float v) {
		veil = Geo.clamp(v, 0f, 1f);
	}

	/**
	 * Laser `i` loaded with the wheel staying open (a setting of it clicked while it was pointed at): its blade flashes as a
	 * pick's does, and the loaded marks (the arc and LOADED) cross over to it from `was`'s blade.
	 */
	public void loadedHere(int was, int i) {
		loadFrom = was;
		loadT = now;
		for (Blade b : blades) {
			if (b.i == i) {
				b.flash = 0.85f;
			}
		}
	}

	/** How much of the loaded marks laser `i`'s blade carries now (the loaded one 1, the rest 0; across a load with the wheel open, crossing over). */
	float loadedMark(int i, int loaded) {
		float k = soft((now - loadT) / LOAD_CROSS);
		if (i == loaded) {
			return loadFrom >= 0 ? k : 1f;
		} else if (loadFrom == i) {
			return 1f - k;
		}
		return 0f;
	}

	/** How much the wheel says LOADING (0 to 1). */
	public float loadO() {
		return loadO;
	}

	/** A laser picked: it flashes, the blades shut and the wheel fades out. */
	public void pick(int i) {
		picked = i;
		pickedT = now;
		focus = -1;
		typing = null;
		// (picked as the class turned: the one coming in stays away, the wheel is going)
		turningAt = Float.NaN;
		for (Blade b : blades) {
			if (b.i == i) {
				b.flash = 1f;
			}
		}
		for (int j = 0; j < blades.size(); j++) {
			blades.get(j).go(now + 0.15f + j * 0.012f, 55f, 0.15f, 0f);
		}
	}

	// ---- a frame ----

	/** A frame: the motion moved on by `dt` seconds with the cursor where it is (NaN: there is none), and the shapes to paint. */
	public List<Shape> frame(float dt, Ctx c, Map map, float cx, float cy) {
		dt = Geo.clamp(dt, 0f, 0.25f);
		now += dt;
		this.map = map;
		if (!map.equals(placesMap) || places.size() > 400) {
			places.clear();
			laidCache.clear();
			placesMap = map;
		}
		if (!Float.isNaN(cx) && !Float.isNaN(cy) && !(hasCursor && cursorX == cx && cursorY == cy)) {
			hasCursor = true;
			cursorX = cx;
			cursorY = cy;
			point(cx, cy);
		}
		if (!Float.isNaN(turningAt) && now >= turningAt) {
			turningAt = Float.NaN;
			build(turningG, -turningDir * 55f);
			openBlades();
		}
		target(shown(c), false);
		step(dt, c);
		return paint(c);
	}

	/** The motion: everything eased towards where it should be. */
	private void step(float dt, Ctx c) {
		// the wheel opening (expo), the pick fading it out, the settings page over it
		boolean goes = isGoing();
		float since = goes ? now - going() : 0f;
		if (goes && since > 0.12f) {
			coreS = ease(coreS, 0.9f, 0.09f, dt);
			coreO = ease(coreO, 0f, 0.14f, dt);
			// (the backdrop with it)
			veil = ease(veil, 0f, 0.14f, dt);
		} else if (!goes) {
			coreS = ease(coreS, 1f, 0.1f, dt);
			coreO = ease(coreO, 1f, 0.2f, dt);
			// (the backdrop comes in with it, and is whole from there)
			veil = ease(veil, 1f, VEIL_IN, dt);
			if (veil > 0.995f) {
				veil = 1f;
			}
		}
		uiO = ease(uiO, goes ? 0f : 1f, 0.2f, dt);
		nudge = ease(nudge, 0f, 0.06f, dt);
		// the settings page: the hub opens out into it (expo), then its rows come in; going back the rows go first and then
		// it draws back into the hub
		boolean whole = sheet && sheetO > 0.97f;
		if (whole && rowsO < 0.001f) {
			sheetT = now;
		}
		rowsO = ease(rowsO, whole ? 1f : 0f, sheet ? 0.2f : 0.32f, dt);
		if (sheet) {
			sheetO = ease(sheetO, 1f, 0.2f, dt);
		} else if (rowsO < 0.02f) {
			sheetO = ease(sheetO, 0f, 0.18f, dt);
		}
		// the hub and the diagram, for the rows the laser shown has (the pointed one, or with nothing pointed at the loaded
		// one: its settings are always there to reach)
		int shown = shown(c);
		if (shownLast != shown) {
			shownLast = shown;
			shownT = now;
		}
		int n = hubFor >= 0 ? rows(hubFor).size() : 0;
		float[] hl = hubLayout(n);
		h.to(hl[0], 15f, dt);
		zTo = zFor(c);
		z.to(zTo, 15f, dt);
		dr.to(hl[1], 15f, dt);
		dy.to(hl[2], 15f, dt);
		Proj p = targetOf >= 0 ? proj.get(targetOf) : null;
		if (p != null) {
			fl.to(p.flattens, 12f, dt);
			reach.to(p.reach, 12f, dt);
			you.to(p.you, 12f, dt);
			for (int k = 0; k < cr.length; k++) {
				cr[k].to(p.rim[k], 12f, dt);
			}
		}
		// the view's reach, and its rings coming and going with it
		ext.to((float) Math.log(extTo), 12f, dt);
		float[] want = Diagram.marks(extTo);
		for (float k : want) {
			boolean has = false;
			for (float[] e : marks) {
				has |= e[0] == k;
			}
			if (!has) {
				marks.add(new float[] {k, 0f});
			}
		}
		for (float[] e : marks) {
			e[1] = ease(e[1], contains(want, e[0]) ? 1f : 0f, 0.12f, dt);
		}
		marks.removeIf(e -> !(contains(want, e[0]) || e[1] > 0.01f));
		marks.sort((a, b) -> Float.compare(a[0], b[0]));
		for (int q = 0; q < 2; q++) {
			xsO[q] = ease(xsO[q], xsT[q], 0.12f, dt);
			xsS[q] = ease(xsS[q], xsT[q] > 0.5f ? 1f : 0.94f, 0.12f, dt);
		}
		// the band's rows
		// (after BRIEF, so a blade crossed on the way into the hub never flips the settings under the cursor)
		int rowsFor = rows(shown).isEmpty() ? -1 : shown;
		if (rowsFor != hubFor && now - shownT >= BRIEF) {
			hubFor = rowsFor;
			rowsT = now;
			pills.removeIf(e -> e.key < 100);
		}
		// the blades
		for (int j = 0; j < blades.size(); j++) {
			Blade b = blades.get(j);
			if (b.go && now >= b.goAt) {
				// (a blade coming in: its click, due halfway out, UiSounds; anything else cancels one not yet played)
				b.clickAt = b.goO > 0.5f ? b.goAt + CLICK_AFTER : Float.NaN;
				b.ta = b.goA;
				b.ts = b.goS;
				b.to = b.goO;
				b.go = false;
			}
			if (now >= b.clickAt) {
				arrivals.add(new int[] {j, blades.size()});
				b.clickAt = Float.NaN;
			}
			b.a = ease(b.a, b.ta, 0.15f, dt);
			b.s = ease(b.s, b.ts, SCALE_RATE, dt);
			b.o = ease(b.o, b.to, 0.2f, dt);
			b.hv = ease(b.hv, focus == b.i ? 1f : 0f, 0.16f, dt);
			b.flash *= pow60(0.9f, dt);
		}
		// the class's name on the orbit: it slides out along it and the next slides in
		if (clsG != group && clsO < 0.02f) {
			clsG = group;
			clsR = -clsDir * 5f;
		}
		boolean here = clsG == group;
		clsO = ease(clsO, here ? 1f : 0f, 0.18f, dt);
		clsR = ease(clsR, here ? 0f : clsDir * 5f, 0.14f, dt);
		// the strike line from the pointed blade; with nothing pointed at, a quieter one from the loaded laser's blade (if it
		// is in the class shown), tying the view and the settings under it to that blade
		int nm = mem.size();
		int tied = focus >= 0 ? focus : c.loaded;
		if (!mem.contains(tied)) {
			tied = -1;
		}
		if (tied >= 0) {
			int j = mem.indexOf(tied);
			if (needO < 0.02f) {
				needA = mid(j, nm);
			}
			float d = Geo.rem(mid(j, nm) - needA + 540f, 360f) - 180f;
			needA += d * (1f - pow60(0.84f, dt));
		}
		float wantO;
		if (isGoing() || !Float.isNaN(turningAt)) {
			wantO = 0f;
		} else if (tied >= 0 && focus >= 0) {
			wantO = 1f;
		} else if (tied >= 0) {
			// (coming in with its blade as the wheel opens or the class turns)
			float bo = 0f;
			for (Blade b : blades) {
				if (b.i == tied) {
					bo = soft((b.o - 0.5f) / 0.5f);
					break;
				}
			}
			wantO = QUIET_LINE * bo;
		} else {
			wantO = 0f;
		}
		needO = ease(needO, wantO, 0.16f, dt);
		// the plate: its name slides, its facts fade over, its picture crossfades
		if (plate.name != shown) {
			plate.old = plate.name;
			plate.name = shown;
			plate.nameT = now;
		}
		// LOADING on the loaded blade and the plate: in once the wait has lasted a moment, out as the effects are ready
		boolean loading = c.isLoading() && (c.loading >= Overlay.MOMENT || loadO > 0.01f);
		loadO = ease(loadO, loading ? 1f : 0f, 0.15f, dt);
		if (!loading && loadO < 0.01f) {
			loadO = 0f;
		}
		String tag = plateTag(c, shown);
		String note = plateNote(c, shown);
		if (plate.stats != shown || !plate.tag.equals(tag) || !java.util.Objects.equals(plate.note, note)) {
			plate.statsO = ease(plate.statsO, 0f, 0.3f, dt);
			if (plate.statsO < 0.03f || plate.stats < 0) {
				plate.stats = shown;
				plate.tag = tag;
				plate.note = note;
			}
		} else {
			plate.statsO = ease(plate.statsO, 1f, 0.25f, dt);
		}
		if (plate.art[plate.artOn] != shown) {
			plate.artOn ^= 1;
			plate.art[plate.artOn] = shown;
			plate.artA[plate.artOn] = 0f;
		}
		int on = plate.artOn;
		plate.artA[on] = Math.min(plate.artA[on] + dt / 0.35f, 1f);
		plate.artA[on ^ 1] = Math.max(plate.artA[on ^ 1] - dt / 0.35f, 0f);
		drift = (drift + dt) % 5000f;
		this.dt = dt;
	}

	private static boolean contains(float[] v, float k) {
		for (float f : v) {
			if (f == k) {
				return true;
			}
		}
		return false;
	}

	// ---- the layout ----

	/**
	 * The hub's radius and the diagram's radius and middle for `n` rows of settings (GUI pixels): the hub grows a little for
	 * each row, the diagram shrinks into its top and the rows take the band under it.
	 */
	public float[] hubLayout(int n) {
		Map m = map;
		if (n == 0) {
			float hub = m.l(Geo.BASE);
			return new float[] {hub, hub - m.l(10f), 0f};
		}
		float rh = rowH();
		float hub = m.l(Geo.BASE) + n * (m.l(16f) + (rh - m.l(44f)));
		float b1 = hub * 0.68f;
		float b0 = b1 - n * rh - m.l(4f);
		float top = -hub + m.l(10f), bot = b0 - m.l(4f);
		return new float[] {hub, (bot - top) / 2f, (top + bot) / 2f};
	}

	/** The room the wheel has: from TOP_ROOM under the screen's top to PLATE_ROOM over the plate (GUI pixels). */
	public float[] room() {
		Map m = map;
		// (before the plate is measured: as tall as it ever is)
		float py = m.equals(plateYMap) ? plateY : m.bottom() - m.l(10f) - m.l(130f);
		return new float[] {m.top() + m.l(TOP_ROOM), py - m.l(PLATE_ROOM)};
	}

	/**
	 * How far the wheel reaches over and under its middle with a hub of radius `hub` and the ring outside it at `z`: over it
	 * the class's name on the orbit, under it the orbit's outer line or LOADED on it.
	 */
	public float[] reachOf(float hub, float z) {
		Map m = map;
		float rest = hub + z * m.l(Geo.GAP + Geo.BW);
		float ring = rest + z * m.l(15f) + m.l(0.5f);
		float onOrbit = rest + z * m.l(13f);
		float cls = onOrbit + Geo.LINE * m.size(Geo.Font.CLASS) / 2f + m.l(4f);
		float loaded = onOrbit + Geo.LINE * m.size(Geo.Font.LOADED) / 2f + m.l(3f);
		return new float[] {Math.max(ring, cls), Math.max(ring, loaded)};
	}

	private boolean fits(float hub, float z, float[] room) {
		float[] r = reachOf(hub, z);
		return r[0] + r[1] <= room[1] - room[0];
	}

	/** The largest share of its design size the ring outside a hub of radius `hub` can have and still fit the room. */
	public float zFit(float hub) {
		float[] room = room();
		if (fits(hub, 1f, room)) {
			return 1f;
		}
		float lo = Z_LOW, hi = 1f;
		for (int k = 0; k < 16; k++) {
			float mid = (lo + hi) / 2f;
			if (fits(hub, mid, room)) {
				lo = mid;
			} else {
				hi = mid;
			}
		}
		return lo;
	}

	/**
	 * The ring's share for the class shown (and the one leaving, and the loaded laser, whose settings the hub may show): what
	 * its laser with the most rows needs, so the blades keep their size whichever is pointed at.
	 */
	public float zFor(Ctx c) {
		int n = rows(c.loaded).size();
		for (int i : Catalog.members(group)) {
			n = Math.max(n, rows(i).size());
		}
		for (int i : mem) {
			n = Math.max(n, rows(i).size());
		}
		return zFit(hubLayout(n)[0]);
	}

	/** The share the blades' icons and names are placed at: the class's, or the eased share while that is still smaller (a step of 1/32 at a time). */
	public float zPlace() {
		float zz = wheel()[2];
		return Math.max((float) Math.floor(Math.min(zTo, zz) * 32f), 1f) / 32f;
	}

	/**
	 * The wheel as it stands this frame: its middle and the ring's share {cx, cy, z}. The share is the eased one, but never more
	 * than fits round the hub as it is now; the middle is the design's, moved only as far as it must be to keep the wheel in
	 * its room (between the two when it can't be).
	 */
	public float[] wheel() {
		float[] room = room();
		float cy0 = map.centreY();
		float hub = h.x;
		float zz = Math.min(z.x, zFit(hub));
		float[] r = reachOf(hub, zz);
		float lo = room[0] + r[0], hi = room[1] - r[1];
		float cy = lo <= hi ? Geo.clamp(cy0, lo, hi) : (lo + hi) / 2f;
		return new float[] {0f, cy, zz};
	}

	/** A settings row's height. */
	public float rowH() {
		Map m = map;
		float ls = m.size(Geo.Font.ROW_LABEL), bs = m.size(Geo.Font.ROW_BUTTON);
		return Math.max(m.l(44f), Geo.LINE * ls + m.l(3f) + Geo.LINE * bs + 2f * m.l(4.5f) + 2f * m.l(2f) + m.l(6f));
	}

	/** The least room over the wheel under the screen's top, and between the wheel and the plate (stage pixels). */
	public static final float TOP_ROOM = 8f, PLATE_ROOM = 8f;
	/** How long the loaded marks take to cross from one blade to another on a load with the wheel open (seconds). */
	public static final float LOAD_CROSS = 0.4f;
	/** The least share of its size the ring outside the hub is ever given. */
	public static final float Z_LOW = 0.6f;
	/** How long a blade must be pointed at before the band takes its settings (seconds). */
	public static final float BRIEF = 0.15f;
	/** How far outside the blades the pointer still lights the nearest one, and a click there loads it (stage pixels). */
	public static final float REACH = 40f;
	/** The least time between two turns of the class by a key or the scroll wheel (seconds). */
	public static final float TURN_GAP = 0.28f;
	/** The strike line's strength from the loaded laser's blade while nothing is pointed at (a pointed blade's is 1). */
	public static final float QUIET_LINE = 0.4f;

	/** Blade j of n's middle bearing, degrees (the first at the top, then clockwise). */
	public static float mid(int j, int n) {
		return -90f + j * 360f / Math.max(n, 1);
	}

	/** A blade's half-angle, degrees. */
	public static float half(int n) {
		return Math.min(180f / Math.max(n, 1) - 1.1f, 29f);
	}

	/** A run's length as m:ss. */
	public static String clock(float s) {
		int t = (int) Geo.round(s);
		return t / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", t % 60);
	}
}
