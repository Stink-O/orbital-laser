package dev.orbital.test;

/**
 * What one laser's test builds and expects. The land is the rectangle (cx + x0 .. cx + x1) x (cz + z0 .. cz + z1) round the target;
 * the player stands `playerDx` blocks along x from it. `docR` is the documented crater radius, `docDepth` its depth (0 = not
 * checked), `docFlatten` the radius everything standing is flattened to (0 = not checked); from docs/HOW-IT-WORKS.md ("What
 * each strike destroys").
 */
record Spec(int order, String key, int x0, int x1, int z0, int z1, int playerDx, int docR, int docDepth, int docFlatten, int docKill,
		String docNote) {
	int cx() {
		return 4000 * (order + 1) + Footprint.MID;
	}

	int cz() {
		return Footprint.MID;
	}

	/**
	 * Pieces connect through their edges and corners too (the Colossi's statues are built in steps; the Orrery's islands lie tilted, a tree
	 * on one a staircase of logs touching along their edges: the same in LaserSpec's `pieces(DIAGONAL)`).
	 */
	boolean diagonal() {
		return key.equals("colossi") || key.equals("orrery") || key.equals("naughtylist");
	}

	/** Pieces lying on lava are there by design (the Earthquake's crust rafts on its lava lake). */
	boolean rafts() {
		return key.equals("earthquake");
	}
}
