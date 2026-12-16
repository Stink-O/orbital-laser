package dev.orbital.orrery;

/**
 * The world warp's cut and move in plain Java (shaders/orrery_warp.wgsl's {@code orr_cell}, {@code orr_bottom}, {@code orr_island},
 * {@code orr_apply}, line for line), over the very floats the warp's shader reads: the 216 of {@code OrGeo.warpData(t)}, twelve an
 * island (its turn x y z w; its pivot now and its base; its seed point x, z, its pivot's y as it lay, and 1). The entities and block
 * entities that stand on an island are carried with it by asking this where their position is and where it goes
 * ({@code client/warp/OrEntityWarp}); because it reads the warp's own data and cuts as the warp does, an entity is of the island
 * its block is drawn as part of, at the frame it is drawn (a twin of {@code OrGeo.cell}/{@code bottom}/{@code pose}, which package A
 * writes: the golden's {@code cells} hold this one to the Rust's {@code cell2} and {@code bottom} today, and a test beside A's holds the two
 * together when it lands).
 *
 * <p>Plain Java and pure; coordinates are from the origin ({@code OrGeo.rel}). <b>Owner: package D.</b>
 */
public final class OrCut {
	/** The disc the cut reaches, and how far past it a point may be and still be tested ({@code OR_WR}, and the 14 of {@code orr_island}). */
	private static final float WR = OrGeo.OR_R;
	/** The least edge distance of an island's own block ({@code OR_WEDGE}: a corner of land beyond a crack lies within a block of the boundary). */
	private static final float WEDGE = OrGeo.OR_EDGE;

	private final int seed;
	private final float[] data;

	/** The island and the one beside it, how far from the boundary between them. */
	public record Cell(int island, int other, float edge) {}

	/** {@code seed}: the shader's seed as a whole number ({@link #seedOf}); {@code warpData}: {@code OrGeo.warpData(t)}'s 216 floats (kept, not copied: hand it a copy if it will change). */
	public OrCut(int seed, float[] warpData) {
		if (warpData.length < OrGeo.OR_N * 12) {
			throw new IllegalArgumentException("the warp's data is 216 floats, " + warpData.length);
		}
		this.seed = seed;
		this.data = warpData;
	}

	/** The seed the shader takes the float it is given for ({@code u32(max(seed, 0) + 0.5)}). */
	public static int seedOf(float shaderSeed) {
		return (int) (long) (Math.max(shaderSeed, 0.0f) + 0.5f);
	}

	/** Whether the warp is to move anything: the data's first island says it has something ({@code warp_data[2].w}). */
	public boolean ready() {
		return data[11] > 0.5f;
	}

	private float seedX(int i) {
		return data[12 * i + 8];
	}

	private float seedZ(int i) {
		return data[12 * i + 9];
	}

	private float base(int i) {
		return data[12 * i + 7];
	}

	/** {@code orr_cell}: the cell of (x, z), or null where it is outside the disc. */
	public Cell cell2(float x, float z) {
		float[] w = OrGeo.warped(seed, x, z);
		float rr = (float) Math.sqrt(w[0] * w[0] + w[1] * w[1]);
		if (rr >= WR) {
			return null;
		}
		float d1 = 1.0e12f, d2 = 1.0e12f;
		int i1 = 0, i2 = 0;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			float ex = w[0] - seedX(i), ez = w[1] - seedZ(i);
			float d = ex * ex + ez * ez;
			if (d < d1) {
				d2 = d1;
				i2 = i1;
				d1 = d;
				i1 = i;
			} else if (d < d2) {
				d2 = d;
				i2 = i;
			}
		}
		float dx = seedX(i1) - seedX(i2), dz = seedZ(i1) - seedZ(i2);
		float l = Math.max((float) Math.sqrt(dx * dx + dz * dz), 1.0f);
		return new Cell(i1, i2, Math.min((d2 - d1) / (2.0f * l), WR - rr));
	}

	/** {@code orr_bottom}: how low island i hangs under (x, z), {@code edge} from its boundary. */
	public float bottom(int i, float x, float z, float edge) {
		float base = base(i);
		float deep = base - OrGeo.OR_BULGE * OrGeo.smooth(edge / 14.0f) - 3.0f * OrGeo.vn(seed, x / 9.0f, z / 9.0f, 5);
		float rim = base + OrGeo.OR_THICK - 1.4f * (edge - 2.0f) + (OrGeo.vn(seed, x / 3.5f, z / 3.5f, 6) - 0.5f) * 3.0f;
		return Math.max(deep, rim);
	}

	/** {@code orr_island}: which island the point (from the origin) is of, or -1 for the land that stays. */
	public int island(float rx, float ry, float rz) {
		if (rx * rx + rz * rz > (WR + 14.0f) * (WR + 14.0f)) {
			return -1;
		}
		Cell c = cell2(rx, rz);
		if (c == null || c.edge() < WEDGE || ry < bottom(c.island(), rx, rz, c.edge()) - 1.0f) {
			return -1;
		}
		return c.island();
	}

	/**
	 * {@link #island} with nothing allocated, for the entities' every frame ({@code OrCarry}): the same answer, over a scratch pair of floats
	 * this object keeps (so one thread at a time: the render thread's).
	 */
	public int islandAt(float rx, float ry, float rz) {
		if (rx * rx + rz * rz > (WR + 14.0f) * (WR + 14.0f)) {
			return -1;
		}
		float[] w = scratch;
		warpedInto(seed, rx, rz, w);
		float rr = (float) Math.sqrt(w[0] * w[0] + w[1] * w[1]);
		if (rr >= WR) {
			return -1;
		}
		float d1 = 1.0e12f, d2 = 1.0e12f;
		int i1 = 0, i2 = 0;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			float ex = w[0] - seedX(i), ez = w[1] - seedZ(i);
			float d = ex * ex + ez * ez;
			if (d < d1) {
				d2 = d1;
				i2 = i1;
				d1 = d;
				i1 = i;
			} else if (d < d2) {
				d2 = d;
				i2 = i;
			}
		}
		float dx = seedX(i1) - seedX(i2), dz = seedZ(i1) - seedZ(i2);
		float l = Math.max((float) Math.sqrt(dx * dx + dz * dz), 1.0f);
		float edge = Math.min((d2 - d1) / (2.0f * l), WR - rr);
		if (edge < WEDGE || ry < bottom(i1, rx, rz, edge) - 1.0f) {
			return -1;
		}
		return i1;
	}

	private final float[] scratch = new float[2];

	/** {@link OrGeo#warped} written into {@code out} (x, z). */
	private static void warpedInto(int seed, float x, float z, float[] out) {
		out[0] = x + (OrGeo.vn(seed, x / 19.0f, z / 19.0f, 1) - 0.5f) * 11.0f + (OrGeo.vn(seed, x / 7.0f, z / 7.0f, 2) - 0.5f) * 1.6f;
		out[1] = z + (OrGeo.vn(seed, x / 19.0f, z / 19.0f, 3) - 0.5f) * 11.0f + (OrGeo.vn(seed, x / 7.0f, z / 7.0f, 4) - 0.5f) * 1.6f;
	}

	/** {@link #apply} with nothing allocated: where the point goes, written to {@code out} (x, y, z). */
	public void applyTo(int i, float rx, float ry, float rz, float[] out) {
		int a = 12 * i;
		float vx = rx - seedX(i), vy = ry - data[a + 10], vz = rz - seedZ(i);
		float qx = data[a], qy = data[a + 1], qz = data[a + 2], qw = data[a + 3];
		float cx = qy * vz - qz * vy + qw * vx;
		float cy = qz * vx - qx * vz + qw * vy;
		float cz = qx * vy - qy * vx + qw * vz;
		out[0] = data[a + 4] + (vx + 2.0f * (qy * cz - qz * cy));
		out[1] = data[a + 5] + (vy + 2.0f * (qz * cx - qx * cz));
		out[2] = data[a + 6] + (vz + 2.0f * (qx * cy - qy * cx));
	}

	/**
	 * The inverse of {@link #applyTo}: where island i's land would have to have lain for the point to be where it is, written to {@code out}. A
	 * move of the island is rigid, so a distance from the point to what the island carries is the one from this place to where it lay
	 * (the entities' distance tests, which keep to the unmoved place).
	 */
	public void unapplyTo(int i, float rx, float ry, float rz, float[] out) {
		int a = 12 * i;
		float vx = rx - data[a + 4], vy = ry - data[a + 5], vz = rz - data[a + 6];
		float qx = -data[a], qy = -data[a + 1], qz = -data[a + 2], qw = data[a + 3];
		float cx = qy * vz - qz * vy + qw * vx;
		float cy = qz * vx - qx * vz + qw * vy;
		float cz = qx * vy - qy * vx + qw * vz;
		out[0] = seedX(i) + (vx + 2.0f * (qy * cz - qz * cy));
		out[1] = data[a + 10] + (vy + 2.0f * (qz * cx - qx * cz));
		out[2] = seedZ(i) + (vz + 2.0f * (qx * cy - qy * cx));
	}

	/** {@code orr_apply}: where the point (from the origin) of island i is now: its pivot's place plus the turn of what lay from the pivot. */
	public float[] apply(int i, float rx, float ry, float rz) {
		int a = 12 * i;
		float vx = rx - seedX(i), vy = ry - data[a + 10], vz = rz - seedZ(i);
		float[] r = qrot(data[a], data[a + 1], data[a + 2], data[a + 3], vx, vy, vz);
		return new float[] {data[a + 4] + r[0], data[a + 5] + r[1], data[a + 6] + r[2]};
	}

	/** Island i's turn as a quaternion (x, y, z, w). */
	public float[] turn(int i) {
		return new float[] {data[12 * i], data[12 * i + 1], data[12 * i + 2], data[12 * i + 3]};
	}

	/** Island i's turn (x, y, z, w) written to {@code out} from {@code at}, nothing allocated. */
	public void turnTo(int i, float[] out, int at) {
		System.arraycopy(data, 12 * i, out, at, 4);
	}

	/** Island i's depth under the origin as the data has it ({@code orr_bottom}'s base): it changes once, when the strike's land fact arrives. */
	public float baseOf(int i) {
		return base(i);
	}

	/** {@code orr_qrot}: {@code v + 2 q.xyz x (q.xyz x v + q.w v)}. */
	public static float[] qrot(float qx, float qy, float qz, float qw, float vx, float vy, float vz) {
		float cx = qy * vz - qz * vy + qw * vx;
		float cy = qz * vx - qx * vz + qw * vy;
		float cz = qx * vy - qy * vx + qw * vz;
		return new float[] {vx + 2.0f * (qy * cz - qz * cy), vy + 2.0f * (qz * cx - qx * cz), vz + 2.0f * (qx * cy - qy * cx)};
	}
}
