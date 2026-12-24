package dev.orbital.client.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A strike's sounds kept in step with its picture (InStep.fix): moved on when late, left alone when near enough, stopped when over. */
class InStepTest {
	@Test
	void aLateStartIsJoinedWhereThePictureIs() {
		assertEquals(.6, InStep.fix(0, .6, 10.7, true));
		assertEquals(4.2, InStep.fix(3.9, 4.2, 10.7, false));
	}

	@Test
	void nearEnoughIsLeftAlone() {
		assertEquals(-1, InStep.fix(0, .03, 10.7, true));
		assertEquals(-1, InStep.fix(5, 5.1, 10.7, false));
		assertEquals(-1, InStep.fix(0, -.02, 10.7, true));
	}

	@Test
	void oneAheadIsHeldBackToo() {
		assertEquals(5, InStep.fix(5.5, 5, 10.7, false));
	}

	@Test
	void oneThatIsOverIsStoppedAndOneEndingIsLeftToEnd() {
		assertEquals(-2, InStep.fix(0, 3, 2.5, true));
		assertEquals(-1, InStep.fix(2.4, 2.6, 2.5, false));
	}
}
