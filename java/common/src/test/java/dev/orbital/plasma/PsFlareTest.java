package dev.orbital.plasma;

import static dev.orbital.plasma.PsGeo.*;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The Plasma's lens flare stays steady while its beam is steered over hills and behind trees: it neither jumps up or down the beam nor blinks. */
class PsFlareTest {
	private static final double EX = -110, EY = 6, EZ = 0;

	private static double hill(double x, double z) {
		return 5 * Math.sin(x * .07) + 4 * Math.sin(z * .09 + 1);
	}

	/** A line of sight over the hills, through trees (3 wide, 9 tall) stood about every 11 blocks. */
	private static boolean clear(double x, double y, double z) {
		return at(x, y, z) == PsFlare.CLEAR;
	}

	private static int at(double x, double y, double z) {
		int in = PsFlare.CLEAR;
		double dx = x - EX, dy = y - EY, dz = z - EZ, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		for (double s = 6; s < d - 3; s += .5) {
			double px = EX + dx / d * s, py = EY + dy / d * s, pz = EZ + dz / d * s, h = hill(px, pz);
			int i = (int) Math.floor(px / 11), k = (int) Math.floor(pz / 11);
			double tx = i * 11 + 3 + 5 * hash(i, k, 1), tz = k * 11 + 3 + 5 * hash(i, k, 2);
			if (py < h) {
				return PsFlare.SOLID;
			}
			if (py < h + 9 && Math.abs(px - tx) < 1.5 && Math.abs(pz - tz) < 1.5) {
				in = PsFlare.THIN;
			}
		}
		return in;
	}

	@Test
	void steadyOverTheLand() {
		for (int fps : new int[] {30, 60, 144}) {
			int[] w = PsTable.whole(null);
			PsFlare flare = new PsFlare();
			double y0 = 0, s0 = 0, mostY = 0, mostS = 0, least = 1, old0 = 0, oldMost = 0, way = 0, oldWay = 0, on = 0, loose = 0;
			boolean first = true;
			for (double t = HIT + .01; t < LOCK; t += 1.0 / fps) {
				double x = 25 * Math.sin(t * .9), z = 45 * Math.sin(t * .6), foot = hill(x, z);
				w[BEAM] = Float.floatToRawIntBits((float) x);
				w[BEAM + 1] = Float.floatToRawIntBits((float) foot);
				w[BEAM + 2] = Float.floatToRawIntBits((float) z);
				flare.frame(w, (float) t, EX, EY, EZ, PsFlareTest::at);
				double y = Float.intBitsToFloat(w[FLARE]) - foot, s = Float.intBitsToFloat(w[FLARE + 1]);
				// (as it was: the first of three places that shows, there and then)
				double old = clear(x, foot + 2.5, z) ? 2.5 : clear(x, foot + 16.5, z) ? 16.5 : 58.5;
				if (!first) {
					mostY = Math.max(mostY, Math.abs(y - y0) * fps);
					mostS = Math.max(mostS, Math.abs(s - s0) * fps);
					oldMost = Math.max(oldMost, Math.abs(old - old0));
					way += Math.abs(y - y0);
					oldWay += Math.abs(old - old0);
				}
				if (t > HIT + 1) {
					least = Math.min(least, s);
				}
				// (never lying on the land that hides it: a spot of light loose from its beam)
				if (at(x, foot + y + 3, z) == PsFlare.SOLID) {
					loose = Math.max(loose, on += s / fps);
				} else {
					on = 0;
				}
				first = false;
				y0 = y;
				s0 = s;
				old0 = old;
			}
			System.out.printf("flare at %d fps: at most %.1f blocks a second, %.2f of its light a second, never under %.2f; before, jumps of %.0f blocks in a frame; up and down the beam %.0f blocks in all, before %.0f; on the land for %.3f s%n",
					fps, mostY, mostS, least, oldMost, way, oldWay, loose);
			assertTrue(loose < .08, "it lies on the land that hides it for " + loose + " s");
			assertTrue(mostY < 30, "it moves " + mostY + " blocks a second");
			assertTrue(way * 8 < oldWay, "it goes up and down the beam " + way + " blocks, as it was " + oldWay);
			assertTrue(mostS < 3, "its light changes by " + mostS + " a second");
			assertTrue(least > .35, "it all but goes out: " + least);
		}
	}
}
