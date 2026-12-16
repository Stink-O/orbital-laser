package dev.orbital.orrery;

import java.util.List;

/**
 * What the client does for as long as package B's machine and shadows are not written ({@code OrMachine}, {@code OrShadow.Shade}: their
 * bodies throw {@code UnsupportedOperationException("stage 0: ...")}), so the islands and the sky can be drawn without it: the machine's
 * words in the pass stay zero (no clockwork's blows, no places it grinds, no solids it casts shadows with), the middle island does not
 * turn ({@code driveTurn} is 0), and the islands' shadow map, which the server may send, is not applied. <b>Loud, not silent:</b>
 * {@code OrClient} logs once what is missing. It is probed, not switched: the day B's bodies answer, {@link #install} leaves the geo's real
 * machine in place and {@link #shadeReady} says yes, with no change here.
 *
 * <p><b>Owner: package D</b> (a stage of the port, to be deleted with the stage-0 stubs it stands in for).
 */
public final class OrStandIn {
	private OrStandIn() {}

	/** The machine with nothing in it. */
	static final OrGeo.Machine NONE = new OrGeo.Machine() {
		public float driveTurn(float t) {
			return 0.0f;
		}

		public List<float[]> sparks(OrGeo g, float t) {
			return List.of();
		}

		public int[] solidWords(OrGeo g, float t) {
			return new int[OrWords.MC_LEN];
		}

		public List<OrMachine.Event> events(OrGeo g) {
			return List.of();
		}
	};

	private static boolean stage0(UnsupportedOperationException e) {
		return String.valueOf(e.getMessage()).startsWith("stage 0:");
	}

	/** Whether {@code OrMachine}'s four answers ({@code driveTurn}, {@code sparks}, {@code solidWords}, {@code events}) are written, asked of {@code g} at 2 s. */
	public static boolean machineReady(OrGeo g) {
		try {
			OrMachine.driveTurn(2.0f);
			OrMachine.sparks(g, 2.0f);
			OrMachine.solidWords(g, 2.0f);
			OrMachine.events(g);
			return true;
		} catch (UnsupportedOperationException e) {
			if (stage0(e)) {
				return false;
			}
			throw e;
		}
	}

	/** Whether the shadows' pass words ({@code OrShadow.Shade.poses}) are written. */
	public static boolean shadeReady() {
		try {
			new OrShadow.Shade().poses(null, new float[OrGeo.OR_N][], new OrBuf());
			return true;
		} catch (UnsupportedOperationException e) {
			if (stage0(e)) {
				return false;
			}
			return true;
		} catch (RuntimeException e) {
			// (written, and the probe's empty arguments were more than it takes)
			return true;
		}
	}

	/** Puts the empty machine in {@code g} if the real one is not written; returns whether it did. */
	public static boolean install(OrGeo g) {
		if (machineReady(g)) {
			return false;
		}
		g.machine = NONE;
		return true;
	}
}
