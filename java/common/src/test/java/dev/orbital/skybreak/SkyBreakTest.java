package dev.orbital.skybreak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The Sky Breaks' checks. */
class SkyBreakTest {
	private static final String SEQ = "17,31,19,17,25,35,-16,-17,25,20,40,38,-17,-28,17,-2,-22,-29,28,-35,36,10,17,38,-20,39,-39,27,-32,-33,-36,-16,-10,36,-37,19,1,16,35,-15,26,-11,-3,23,-40,-30,18,-5,12,30,-30,-8,0,-11,25,-4,-37,-32,32,-27,11,-27,-3,9,-32,-38,-40,-13,-14,-34,20,8,10,13,-31,32,40,-15,-6,3,-29,-1,2,-39,12,-25,-23,-9,-28,-39,-33,19,22,-18,31,-16,17,25,-16,-24,13,9,-26,10,13,-13,-40,-6,35,-2,-38,-14,-17,10,37,33,-28,-35,-22,-13,16,-7,-39,38,2,-3,9,-31,-31,-29,-14,34,-9,-39,36,7,7,39,18,-24,35,21,33,-23,9,-17,40,-21,-1,-11,38,-9,-16,-20,40,30,-15,9,21,37,-30,13,-34,-27,-27,-36,25,-8,-10,10,-8,13,36,22,-3,26,-18,-32,-24,-11,21,31,38,38,-31,-5,-13,-14,-38,-32,-6,12,17,-9,-33,-35,-18,-4,7,27,33,-24,-29,6,-23,17,2,26,34,-23,35,-36,-38,20,5,-1,-36,-38,36,-31,21,-32,-1,0,-23,-31,-31,17,29,7,-35,-24,3,5,-30,20,-31,13,-37,23,40,-21,19,17,21,37,-10,10,17,25,17,25,-1,-11,19,17,40,30,28,-35,36,10,17,38,-34,-27,-32,-33,-32,-38,-23,-31,-40,-6,-13,-14,12,-25,-16,-24,-37,23,-38,-32,-18,-32,-1,-11,-28,-35,-17,10,-22,-13,5,-1,18,-24,36,10,-9,-39,17,-9,-14,34,-16,-17,-6,3,-16,-20,17,38,-39,38,25,35,32,-27,-24,-11,-32,-33,9,-31,7,27,-15,9,-10,10,-30,20,2,-3,-32,-38,29,7,19,17,31,-16,40,-15,1,16,36,22,-15,9,-30,-8,-9,-39,-3,23,17,-9";
	/** The order Rust's own `HashMap<(i32, i32), (), BuildHasherDefault<Fx>>` lists those keys in (rustc 1.99, 64-bit). */
	private static final String RUST_ORDER = "26,-11,-1,0,-15,9,2,-39,-31,-29,-32,-38,-10,36,16,-7,-29,6,-31,17,-40,-30,-39,27,18,-5,3,5,-37,23,35,-2,13,-13,-14,-34,-29,-1,18,-24,7,27,-38,-14,34,-23,13,9,-18,-32,-22,-29,33,-24,35,-15,11,-27,-1,-11,-36,-38,40,30,20,8,28,-35,7,39,1,16,38,-9,35,21,-24,-11,38,38,17,-2,21,37,5,-1,-30,20,-32,-33,-3,9,-34,-27,2,-3,-36,-16,-33,-35,32,-27,25,35,-28,-35,9,-31,17,-9,-39,38,2,26,-35,-24,25,-4,-37,19,-9,-39,21,31,-31,13,-8,13,36,22,-38,20,-13,-14,-22,-13,-14,34,40,38,-16,-17,-3,23,-30,-8,-18,-4,-23,17,37,33,-26,10,-17,-28,-6,3,-20,39,35,-36,0,-11,17,31,36,-31,-16,-24,29,7,-6,12,40,-21,19,17,-38,-32,-28,-39,-30,13,-31,-5,-31,32,36,7,25,-8,12,-25,-17,10,-40,-6,17,25,22,-18,33,-23,-23,-9,36,10,12,30,-40,-13,40,-15,9,-17,17,38,10,13,31,-16,-3,26,-16,-20,25,20,-33,19,-27,-36,-23,-31,-10,10,21,-32,-37,-32";

	private static List<String> pairs(String s) {
		String[] t = s.split(",");
		List<String> out = new ArrayList<>();
		for (int i = 0; i < t.length; i += 2) {
			out.add(t[i] + " " + t[i + 1]);
		}
		return out;
	}

	@Test
	void sbFxListsKeysInTheOrderRustsMapDoes() {
		SbFx set = new SbFx();
		List<String> seq = pairs(SEQ);
		for (String p : seq) {
			String[] t = p.split(" ");
			set.insert(Integer.parseInt(t[0]), Integer.parseInt(t[1]));
		}
		List<String> got = new ArrayList<>();
		for (int[] k : set.keys()) {
			got.add(k[0] + " " + k[1]);
		}
		assertEquals(pairs(RUST_ORDER), got);
	}

	@Test
	void thePatternMakesPanesThatLandClearOfThePlayerAndEachOther() {
		for (int seed : new int[] {37, 5, 1234, 77}) {
			double[] me = {0.0, 5.0, 300.0};
			SbMesh.Mesh m = new SbMesh.Mesh(seed, me);
			List<SbShard> shards = SbMesh.shards(m, seed, me);
			assertTrue(shards.size() >= 4, "seed " + seed + ": only " + shards.size() + " panes");
			for (SbShard s : shards) {
				assertTrue(Math.hypot(s.site[0] - me[0], s.site[1] - me[2]) >= SbMesh.SB_ME, "a pane lands on the player");
				for (SbShard t : shards) {
					if (t != s) {
						assertTrue(Math.hypot(s.site[0] - t.site[0], s.site[1] - t.site[1]) >= SbMesh.SB_APART - 1.0, "panes too close");
					}
				}
			}
			assertEquals(SbMesh.SB_WORDS, 5416);
		}
	}
}
