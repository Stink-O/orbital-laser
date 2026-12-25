package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.orbital.Laser;
import dev.orbital.naughtylist.NlGeo;
import dev.orbital.naughtylist.NlSounds;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** The far star's sound is for who looks at it. */
class NlLookTest {
	private static boolean seen(float yaw, float pitch, float x, float y, float z) {
		// (the game's camera: turned to face -z, then its pitch and yaw taken off)
		Matrix4f view = new Matrix4f().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw + 180));
		Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9f, 0.05f, 1000f, true);
		return NlClient.inPicture(view, projection, new Vector3f(x, y, z));
	}

	@Test
	void onlyWhatIsInThePictureIsLookedAt() {
		assertTrue(seen(0, 0, 0, 0, 900), "straight ahead (yaw 0 looks along +z)");
		assertTrue(seen(0, 0, 900, 300, 900), "in a corner of a wide picture");
		assertFalse(seen(0, 0, 0, 0, -900), "behind");
		assertFalse(seen(0, 0, 900, 0, 100), "far off to the side");
		assertFalse(seen(0, 0, 0, 900, 500), "overhead");
		assertTrue(seen(0, -60, 0, 900, 500), "looked up at");
		assertFalse(seen(180, 0, 0, 0, 900), "turned away");
		assertTrue(seen(90, 0, -900, 0, 0), "yaw 90 looks along -x");
	}

	@Test
	void everyOtherSoundIsHeard() {
		for (NlSounds.Cue c : NlSounds.cues(new NlGeo(37, new double[] {0, 1, 240}, null))) {
			// (no strike is on here, so nobody sees the star)
			assertEquals(!c.role().equals("twinkle"), NlClient.hears(Laser.NAUGHTY_LIST.sound(c.role())), c.role());
		}
	}
}
