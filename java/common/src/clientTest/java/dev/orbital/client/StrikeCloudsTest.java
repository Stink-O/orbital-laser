package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Distant Horizons' box shaders given its clouds' fade (StrikeClouds.shader), and another's left alone. */
class StrikeCloudsTest {
	private static final String VERT = "void main()\n{\n    fColor = lightColor * %s;\n    if (v < 12) { fColor.rgb *= uWestShading; }\n}\n";

	@Test
	void theShadersAreGivenTheFade() {
		for (String colour : new String[] {"aColor", "uColor"}) {
			String v = StrikeClouds.shader(VERT.formatted(colour));
			assertTrue(v.contains("lightColor * " + colour + ";\n    if (uWestShading >= 8.0) { fColor.a = -floor(uWestShading / 8.0); }"), v);
			assertTrue(v.contains("fColor.rgb *= mod(uWestShading, 8.0);"), v);
		}
		String f = StrikeClouds.shader("void main()\n{\n    fragColor = fColor;\n}");
		assertTrue(f.contains("discard;") && f.contains("if (fColor.a < 0.0)"), f);
		// (all of the clouds there, no strike yet: the shading is as it was)
		assertEquals(0.8f, StrikeClouds.west(0.8f), 1e-6f);
		assertEquals(0.8f, StrikeClouds.west(0.8f + 8 * 1000), 1e-3f);
	}

	@Test
	void anotherShaderIsLeftAlone() {
		String other = "uniform float uWestShading;\nvoid main() { c = light * uWestShading; }";
		assertEquals(other, StrikeClouds.shader(other));
		assertFalse(StrikeClouds.shader("void main() { x = y; }").contains("discard"));
	}
}
