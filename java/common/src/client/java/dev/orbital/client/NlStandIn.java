package dev.orbital.client;

import dev.orbital.Net;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.client.render.OrGpuRender;
import dev.orbital.naughtylist.NlClock;
import dev.orbital.naughtylist.NlGeo;
import dev.orbital.naughtylist.NlStand;
import dev.orbital.naughtylist.NlTree;
import dev.orbital.orrery.OrRender;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * The black tree in the crater drawn from the moment it is due (NlStand), until its real blocks show: each section of it goes once
 * this client has had that section's blocks for a while (their mesh is made by then). So the star never hangs over nothing, however
 * late the land is. Where the land never comes to this client (past its render distance) it stays, after the strike too.
 */
final class NlStandIn {
	private NlStandIn() {}

	/** How long both are there (seconds): the same blocks in the same places, the drawn ones a hair nearer the eye. */
	private static final double BOTH = 2.5;
	/** After the strike, how long a section whose land is here may still differ before its stand-in goes. */
	private static final double LATE = 20;

	private static final List<OrGpuRender> SETS = new ArrayList<>();
	private static boolean ticking;

	private static final class Tree {
		final int bx, by, bz;
		CompletableFuture<NlStand> coming;
		NlStand stand;
		Block[][] want;
		float[][] poses;
		long[] here;
		boolean[] gone;
		int left, turn, came;
		float clock;
		boolean real;
		long over;

		Tree(Net.StrikeFx fx) {
			bx = fx.bx();
			by = fx.by();
			bz = fx.bz();
		}
	}

	private static Tree tree;

	static void begin(Net.StrikeFx fx, double[] me) {
		clear();
		Tree t = new Tree(fx);
		t.coming = CompletableFuture.supplyAsync(() -> new NlStand(new NlGeo(fx.seed(), me, null), t.bx, t.by, t.bz));
		tree = t;
		if (!ticking) {
			ticking = true;
			ClientEvents.TICK_END.register(mc -> after());
			ClientEvents.DISCONNECT.register(mc -> clear());
		}
	}

	/** Whether any of it is drawn. */
	static boolean up() {
		return tree != null;
	}

	static void clear() {
		tree = null;
		SETS.forEach(OrGpuRender::clear);
	}

	/** The strike is over: run to its end, what is left of the stand-in waits for its blocks; stopped before that, it goes. */
	static void end() {
		if (tree != null && tree.real && tree.clock > NlClock.LEN - 1) {
			tree.over = System.nanoTime();
			log("{} parts still wait for their real blocks as the strike ends", tree.left);
		} else {
			clear();
		}
	}

	private static void after() {
		if (tree != null && tree.over != 0) {
			step(tree, tree.clock);
		}
	}

	/** This frame's. `real`: the server lays the tree in the world (the terrain is on). */
	static void frame(float t, boolean real) {
		Tree s = tree;
		if (s == null) {
			return;
		}
		s.clock = t;
		s.real |= real;
		step(s, t);
	}

	private static void step(Tree s, float t) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			clear();
			return;
		}
		if (s.stand == null) {
			if (!s.coming.isDone()) {
				return;
			}
			s.stand = s.coming.join();
			hold(s);
		}
		if (!s.real || t < NlClock.TREE || s.left == 0) {
			return;
		}
		Vec3 eye = mc.gameRenderer.mainCamera().position();
		long now = System.nanoTime();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		if (s.turn++ == 0) {
			log("drawn from {} s, in {} parts, {} sets", t, s.gone.length, s.poses.length);
		}
		for (int i = 0; i < s.gone.length; i++) {
			NlStand.Cell c = s.stand.cells.get(i);
			if (s.gone[i] || c.star() && t < NlClock.STAR) {
				continue;
			}
			float[] p = s.poses[c.set()];
			int o = c.group() * 8;
			at.set(s.bx + c.blocks().get(0).x(), s.by, s.bz + c.blocks().get(0).z());
			boolean loaded = FarCover.near(mc.level, at.getX(), at.getZ());
			// (a few looked at a frame: each every tenth)
			if (loaded && s.here[i] == 0 && (i + s.turn) % 10 == 0 && there(s, i, c, mc, at)) {
				s.here[i] = now;
				if (++s.came == 1 || s.came == s.gone.length) {
					log("{} of its {} parts have their real blocks at {} s", s.came, s.gone.length, t);
				}
			}
			if (s.here[i] != 0 && now - s.here[i] > BOTH * 1e9 || loaded && s.here[i] == 0 && s.over != 0 && now - s.over > LATE * 1e9
					// (Distant Horizons' land has it long since)
					|| !loaded && StrikeShader.DH_LOADED && s.over != 0 && now - s.over > 150e9) {
				s.gone[i] = true;
				java.util.Arrays.fill(p, o, o + 8, 0f);
				if (--s.left == 0) {
					clear();
					return;
				}
				continue;
			}
			double ex = eye.x - s.bx - 0.5 - c.x(), ey = eye.y - s.by - 1 - c.y(), ez = eye.z - s.bz - 0.5 - c.z(), l = Math.max(1, Math.sqrt(ex * ex + ey * ey + ez * ez)),
					near = 0.02 + l * 0.00012;
			p[o] = (float) (c.x() + ex / l * near);
			p[o + 1] = (float) (c.y() + ey / l * near);
			p[o + 2] = (float) (c.z() + ez / l * near);
			// (3 long: whole, and clear of the fog at the render distance's end, where the game has no land to stand it on)
			p[o + 6] = loaded ? 1 : 3;
			p[o + 7] = FarCover.pack(0, FarCover.haze(-ex, -ey, -ez));
		}
		for (int k = 0; k < s.poses.length; k++) {
			SETS.get(k).setBoxPoses(s.bx + 0.5, s.by + 1.0, s.bz + 0.5, s.poses[k]);
		}
	}

	private static void hold(Tree s) {
		int n = s.stand.cells.size();
		while (SETS.size() < s.stand.sets.size()) {
			OrGpuRender r = new OrGpuRender();
			r.sized = true;
			r.overLand = true;
			SETS.add(r);
		}
		s.poses = new float[s.stand.sets.size()][];
		for (int k = 0; k < s.poses.length; k++) {
			s.poses[k] = new float[s.stand.sets.get(k).groups() * 8];
			SETS.get(k).setBoxes(OrRender.Palette.plain(s.stand.sets.get(k).palette()), s.stand.sets.get(k).boxes());
			SETS.get(k).setBoxPoses(s.bx + 0.5, s.by + 1.0, s.bz + 0.5, s.poses[k]);
		}
		s.here = new long[n];
		s.gone = new boolean[n];
		s.left = n;
		Map<String, Block> named = new HashMap<>();
		s.want = new Block[n][];
		for (int i = 0; i < n; i++) {
			s.want[i] = s.stand.cells.get(i).blocks().stream().map(v -> named.computeIfAbsent(v.block(), NlStandIn::block)).toArray(Block[]::new);
		}
	}

	private static Block block(String name) {
		int cut = name.indexOf('[');
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(cut < 0 ? name : name.substring(0, cut)));
	}

	/** Whether its real blocks are here: all but one in thirty (the player may have broken some). */
	private static boolean there(Tree s, int i, NlStand.Cell c, Minecraft mc, BlockPos.MutableBlockPos at) {
		int off = 0, most = c.blocks().size() / 30;
		for (int k = 0; k < s.want[i].length; k++) {
			NlTree.Vox v = c.blocks().get(k);
			at.set(s.bx + v.x(), s.by + 1 + v.y(), s.bz + v.z());
			if (mc.level.getBlockState(at).getBlock() != s.want[i][k] && ++off > most) {
				return false;
			}
		}
		return true;
	}

	private static void log(String what, Object... of) {
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "naughty list, the tree's stand-in: " + what, of);
	}
}
