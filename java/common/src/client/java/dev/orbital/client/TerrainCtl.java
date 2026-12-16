package dev.orbital.client;

import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * TEST ONLY (mcctl.py {@code terrain}): what the game's own terrain renderer holds, for looking into holes in the land (job Q3). Not Sodium's.
 * <pre>
 * terrain rebuild                 every section built again (F3 + A)
 * terrain sections                how many sections the game draws and what state its meshes are in
 * terrain at X Y Z                the section holding that block: its mesh, whether it is drawn
 * terrain ray X Y Z DX DY DZ N    the integrated server's blocks along a ray (N steps of a quarter block): the runs of one block kind
 * terrain cray (same)             the client's own blocks along the same ray
 * </pre>
 */
final class TerrainCtl {
	private TerrainCtl() {}

	static String ctl(Minecraft mc, String arg) throws Exception {
		String[] a = arg.trim().split("\\s+");
		if (mc.player == null || mc.level == null) {
			return "error no world";
		}
		switch (a[0]) {
			case "rebuild" -> {
				mc.levelExtractor.allChanged();
				return "ok rebuild asked";
			}
			case "sections" -> {
				var lr = mc.levelRenderer;
				var va = lr.viewArea();
				if (va == null) {
					return "error no view area";
				}
				int total = 0, uncompiled = 0, empty = 0, drawn = 0;
				var visible = new java.util.IdentityHashMap<RenderSection, Boolean>();
				for (RenderSection s : lr.visibleSections()) {
					visible.put(s, Boolean.TRUE);
				}
				int[] bounds = {Integer.MAX_VALUE, Integer.MIN_VALUE};
				for (RenderSection s : lr.visibleSections()) {
					SectionMesh m = s.getSectionMesh();
					total++;
					if (m == CompiledSectionMesh.UNCOMPILED) {
						uncompiled++;
					} else if (m == CompiledSectionMesh.EMPTY || !m.hasRenderableLayers()) {
						empty++;
					} else {
						drawn++;
					}
				}
				var disp = lr.sectionRenderDispatcher();
				return String.format(Locale.ROOT, "ok visible %d (uncompiled %d, empty %d, with geometry %d) compile queue %d", total, uncompiled, empty, drawn,
						disp == null ? -1 : disp.getCompileQueueSize());
			}
			case "census" -> {
				// terrain census FILE X0 Z0 X1 Z1 Y0 Y1 (blocks): one line to FILE for every section of the box whose client chunk holds blocks there:
				// "sx sy sz STATE graph visible dirty neighbours" (STATE u: not compiled, n: compiled with nothing to draw, b: has layers; the rest 0 or 1),
				// for telling a section the game never built a mesh for from one its culling leaves out (the World Eater's holes)
				var lr = mc.levelRenderer;
				var va = lr.viewArea();
				if (va == null) {
					return "error no view area";
				}
				java.nio.file.Path file = java.nio.file.Path.of(a[1]);
				int x0 = Math.floorDiv(Integer.parseInt(a[2]), 16), z0 = Math.floorDiv(Integer.parseInt(a[3]), 16);
				int x1 = Math.floorDiv(Integer.parseInt(a[4]), 16), z1 = Math.floorDiv(Integer.parseInt(a[5]), 16);
				int y0 = Math.floorDiv(Integer.parseInt(a[6]), 16), y1 = Math.floorDiv(Integer.parseInt(a[7]), 16);
				var visible = new java.util.IdentityHashMap<RenderSection, Boolean>();
				for (RenderSection s : lr.visibleSections()) {
					visible.put(s, Boolean.TRUE);
				}
				var graph = lr.sectionOcclusionGraph();
				var cache = mc.level.getChunkSource();
				// (which sections still wait to be compiled: the tracker's dirty flags, which the game takes only for the sections it draws)
				net.minecraft.client.SectionUpdateTracker tracker = null;
				try {
					java.lang.reflect.Field tf = mc.levelExtractor.getClass().getDeclaredField("sectionUpdateTracker");
					tf.setAccessible(true);
					tracker = (net.minecraft.client.SectionUpdateTracker) tf.get(mc.levelExtractor);
				} catch (Throwable t) {
					// (no dirty column)
				}
				StringBuilder sb = new StringBuilder();
				int unloaded = 0, empty = 0, u = 0, n = 0, b = 0, inGraph = 0, vis = 0, dirtyN = 0;
				BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
				for (int sx = x0; sx <= x1; sx++) {
					for (int sz = z0; sz <= z1; sz++) {
						var chunk = cache.getChunk(sx, sz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
						if (chunk == null) {
							unloaded += y1 - y0 + 1;
							continue;
						}
						for (int sy = y0; sy <= y1; sy++) {
							int idx = chunk.getSectionIndexFromSectionY(sy);
							if (idx < 0 || idx >= chunk.getSections().length) {
								continue;
							}
							if (chunk.getSections()[idx].hasOnlyAir()) {
								empty++;
								continue;
							}
							q.set(sx * 16, sy * 16, sz * 16);
							RenderSection s = va.getRenderSectionAt(q);
							if (s == null) {
								continue;
							}
							SectionMesh m = s.getSectionMesh();
							char st = m == CompiledSectionMesh.UNCOMPILED ? 'u' : m.hasRenderableLayers() ? 'b' : 'n';
							boolean g = graph.getNode(s) != null, v = visible.containsKey(s);
							var ds = tracker == null ? null : tracker.getDirtyState(s.getSectionNode());
							boolean dirty = ds != null && ds.isDirty();
							dirtyN += dirty ? 1 : 0;
							boolean nbrs = tracker != null && tracker.hasAllNeighbors(mc.level, s.getSectionNode());
							switch (st) {
								case 'u' -> u++;
								case 'n' -> n++;
								default -> b++;
							}
							inGraph += g ? 1 : 0;
							vis += v ? 1 : 0;
							sb.append(sx).append(' ').append(sy).append(' ').append(sz).append(' ').append(st).append(' ').append(g ? 1 : 0).append(' ')
									.append(v ? 1 : 0).append(' ').append(dirty ? 1 : 0).append('\n');
						}
					}
				}
				java.nio.file.Files.writeString(file, sb.toString());
				return String.format(Locale.ROOT, "ok census unloaded %d empty %d | with blocks: uncompiled %d nothing-to-draw %d built %d | in graph %d visible %d dirty %d", unloaded, empty,
						u, n, b, inGraph, vis, dirtyN);
			}
			case "audit", "vaudit" -> {
				// terrain audit FILE X0 Z0 X1 Z1 Y0 Y1 (blocks): for every section of the box that holds blocks or has a mesh with layers, the mesh the game
				// holds against one compiled afresh from the client's blocks now (the game's own compiler, on this thread, nothing applied):
				// "sx sy sz STATE graph visible dirty held fresh visSame ageMs CLASS" (held, fresh: the indices of all layers; visSame: whether the
				// faces see each other alike; CLASS ok, missing: no layers held, some now; ghost: layers held, none now; stale: both, different)
				// terrain vaudit: the same for the sections the game is drawing this frame only, no file (what a player sees as it is)
				var lr = mc.levelRenderer;
				var va = lr.viewArea();
				if (va == null || lr.sectionRenderDispatcher() == null) {
					return "error no view area";
				}
				boolean vOnly = a[0].equals("vaudit");
				java.util.List<RenderSection> todo = new java.util.ArrayList<>();
				if (vOnly) {
					todo.addAll(lr.visibleSections());
				} else {
					int x0 = Math.floorDiv(Integer.parseInt(a[2]), 16), z0 = Math.floorDiv(Integer.parseInt(a[3]), 16);
					int x1 = Math.floorDiv(Integer.parseInt(a[4]), 16), z1 = Math.floorDiv(Integer.parseInt(a[5]), 16);
					int y0 = Math.floorDiv(Integer.parseInt(a[6]), 16), y1 = Math.floorDiv(Integer.parseInt(a[7]), 16);
					var cache = mc.level.getChunkSource();
					BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
					for (int sx = x0; sx <= x1; sx++) {
						for (int sz = z0; sz <= z1; sz++) {
							var chunk = cache.getChunk(sx, sz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
							if (chunk == null) {
								continue;
							}
							for (int sy = y0; sy <= y1; sy++) {
								int idx = chunk.getSectionIndexFromSectionY(sy);
								if (idx < 0 || idx >= chunk.getSections().length) {
									continue;
								}
								q.set(sx * 16, sy * 16, sz * 16);
								RenderSection s = va.getRenderSectionAt(q);
								if (s != null && !(chunk.getSections()[idx].hasOnlyAir() && !s.getSectionMesh().hasRenderableLayers())) {
									todo.add(s);
								}
							}
						}
					}
				}
				return audit(mc, todo, vOnly ? null : java.nio.file.Path.of(a[1]));
			}
			case "catchup" -> {
				// terrain catchup on|off: SectionCatchUp (the sections a strike changed, built again out of view), for measuring with and without it
				dev.orbital.client.warp.SectionCatchUp.setEnabled(a.length < 2 || !a[1].equals("off"));
				return "ok catchup " + (a.length < 2 || !a[1].equals("off") ? "on" : "off");
			}
			case "nbr" -> {
				// terrain nbr X Y Z: the game compiles a section it has never compiled only once all eight chunks round it are there and their light is
				// on (SectionUpdateTracker.hasAllNeighbors): which of them are not
				BlockPos p = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
				StringBuilder sb = new StringBuilder("ok nbr");
				int cx = SectionPos.blockToSectionCoord(p.getX()), cz = SectionPos.blockToSectionCoord(p.getZ());
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dz == 0) {
							continue;
						}
						var chunk = mc.level.getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
						boolean light = mc.level.getLightEngine().lightOnInColumn(SectionPos.asLong(cx + dx, 0, cz + dz));
						sb.append(String.format(Locale.ROOT, " %d,%d:%s%s", dx, dz, chunk != null ? "chunk" : "NOCHUNK", light ? "" : "+NOLIGHT"));
					}
				}
				return sb.toString();
			}
			case "at" -> {
				BlockPos p = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
				var lr = mc.levelRenderer;
				var va = lr.viewArea();
				RenderSection s = va == null ? null : va.getRenderSectionAt(p);
				if (s == null) {
					return "ok no section there (out of the view area)";
				}
				SectionMesh m = s.getSectionMesh();
				boolean vis = false;
				for (RenderSection v : lr.visibleSections()) {
					if (v == s) {
						vis = true;
						break;
					}
				}
				var node = lr.sectionOcclusionGraph().getNode(s);
				return String.format(Locale.ROOT, "ok section %d %d %d mesh %s renderable %s in graph %s visible %s", SectionPos.blockToSectionCoord(p.getX()),
						SectionPos.blockToSectionCoord(p.getY()), SectionPos.blockToSectionCoord(p.getZ()),
						m == CompiledSectionMesh.UNCOMPILED ? "UNCOMPILED" : m == CompiledSectionMesh.EMPTY ? "EMPTY" : "built", m.hasRenderableLayers(), node != null, vis);
			}
			case "loaded" -> {
				// (the chunks the client has within R blocks of X, Z: how many of the chunks in that circle, and how far from the player the nearest missing one and the farthest present one are)
				double x = Double.parseDouble(a[1]), z = Double.parseDouble(a[2]), r = Double.parseDouble(a[3]);
				double px = mc.player.getX(), pz = mc.player.getZ();
				int have = 0, total = 0;
				double missNear = 1e9, haveFar = 0;
				var cache = mc.level.getChunkSource();
				for (int cx = (int) Math.floor((x - r) / 16); cx <= (int) Math.floor((x + r) / 16); cx++) {
					for (int cz = (int) Math.floor((z - r) / 16); cz <= (int) Math.floor((z + r) / 16); cz++) {
						double mx = cx * 16 + 8, mz = cz * 16 + 8;
						if (Math.hypot(mx - x, mz - z) > r) {
							continue;
						}
						total++;
						double d = Math.hypot(mx - px, mz - pz);
						if (cache.hasChunk(cx, cz)) {
							have++;
							haveFar = Math.max(haveFar, d);
						} else {
							missNear = Math.min(missNear, d);
						}
					}
				}
				return String.format(Locale.ROOT, "ok client has %d of %d chunks within %.0f of %.0f %.0f; nearest missing %.0f from the player, farthest present %.0f; render distance %d",
						have, total, r, x, z, missNear, haveFar, mc.options.getEffectiveRenderDistance());
			}
			case "cray" -> {
				// (the same along a ray, but the client's own blocks: where they differ from the server's, the chunk has not been sent again yet)
				double x = Double.parseDouble(a[1]), y = Double.parseDouble(a[2]), z = Double.parseDouble(a[3]);
				double dx = Double.parseDouble(a[4]), dy = Double.parseDouble(a[5]), dz = Double.parseDouble(a[6]);
				int n = Integer.parseInt(a[7]);
				double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
				dx /= l;
				dy /= l;
				dz /= l;
				StringBuilder sb = new StringBuilder("ok");
				String last = null;
				int from = 0;
				BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
				for (int i = 0; i <= n; i++) {
					double t = i * 0.25;
					q.set(Math.floor(x + dx * t), Math.floor(y + dy * t), Math.floor(z + dz * t));
					String k;
					if (!mc.level.hasChunkAt(q)) {
						k = "unloaded";
					} else {
						BlockState b = mc.level.getBlockState(q);
						k = b.isAir() ? "air" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
					}
					if (!k.equals(last)) {
						if (last != null) {
							sb.append(String.format(Locale.ROOT, " %s@%.0f-%.0f", last, from * 0.25, (i - 1) * 0.25));
						}
						last = k;
						from = i;
					}
				}
				sb.append(String.format(Locale.ROOT, " %s@%.0f-%.0f", last, from * 0.25, n * 0.25));
				return sb.toString();
			}
			case "ray" -> {
				double x = Double.parseDouble(a[1]), y = Double.parseDouble(a[2]), z = Double.parseDouble(a[3]);
				double dx = Double.parseDouble(a[4]), dy = Double.parseDouble(a[5]), dz = Double.parseDouble(a[6]);
				int n = Integer.parseInt(a[7]);
				double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
				dx /= l;
				dy /= l;
				dz /= l;
				var server = mc.getSingleplayerServer();
				if (server == null) {
					return "error no integrated server";
				}
				final double fx = x, fy = y, fz = z, fdx = dx, fdy = dy, fdz = dz;
				return server.submit(() -> {
					var level = server.getLevel(mc.player.level().dimension());
					StringBuilder sb = new StringBuilder("ok");
					String last = null;
					int from = 0;
					BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
					for (int i = 0; i <= n; i++) {
						double t = i * 0.25;
						q.set(Math.floor(fx + fdx * t), Math.floor(fy + fdy * t), Math.floor(fz + fdz * t));
						String k;
						if (!level.hasChunkAt(q)) {
							k = "unloaded";
						} else {
							BlockState b = level.getBlockState(q);
							k = b.isAir() ? "air" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
							if (!b.getFluidState().isEmpty() && !b.isAir() && !k.contains("water") && !k.contains("lava")) {
								k = k + "+fluid";
							}
						}
						if (!k.equals(last)) {
							if (last != null) {
								sb.append(String.format(Locale.ROOT, " %s@%.0f-%.0f", last, from * 0.25, (i - 1) * 0.25));
							}
							last = k;
							from = i;
						}
					}
					sb.append(String.format(Locale.ROOT, " %s@%.0f-%.0f", last, from * 0.25, n * 0.25));
					return sb.toString();
				}).get(10, TimeUnit.SECONDS);
			}
			default -> {
				return "error terrain rebuild | sections | at X Y Z | ray X Y Z DX DY DZ N";
			}
		}
	}

	/** TerrainCtl's `audit`: see there. Writes the sections that are wrong (or whose faces see each other differently) to `file` unless null. */
	private static String audit(Minecraft mc, java.util.List<RenderSection> todo, java.nio.file.Path file) throws Exception {
		var lr = mc.levelRenderer;
		var disp = lr.sectionRenderDispatcher();
		java.lang.reflect.Field cf = disp.getClass().getDeclaredField("sectionCompiler");
		cf.setAccessible(true);
		var compiler = (net.minecraft.client.renderer.chunk.SectionCompiler) cf.get(disp);
		java.lang.reflect.Field bf = disp.getClass().getDeclaredField("fixedBuffers");
		bf.setAccessible(true);
		var pack = (net.minecraft.client.renderer.SectionBufferBuilderPack) bf.get(disp);
		var visible = new java.util.IdentityHashMap<RenderSection, Boolean>();
		for (RenderSection s : lr.visibleSections()) {
			visible.put(s, Boolean.TRUE);
		}
		var graph = lr.sectionOcclusionGraph();
		net.minecraft.client.SectionUpdateTracker tracker = null;
		try {
			java.lang.reflect.Field tf = mc.levelExtractor.getClass().getDeclaredField("sectionUpdateTracker");
			tf.setAccessible(true);
			tracker = (net.minecraft.client.SectionUpdateTracker) tf.get(mc.levelExtractor);
		} catch (Throwable t) {
			// (no dirty column)
		}
		var regions = new net.minecraft.client.renderer.chunk.RenderRegionCache();
		var dirs = net.minecraft.core.Direction.values();
		StringBuilder sb = new StringBuilder();
		int[][] counts = new int[4][8]; // class (ok, missing, ghost, stale), then: all, uncompiled, in graph, visible, dirty, vis differs, visible+dirty, visible+not dirty
		long nowNs = net.minecraft.util.Util.getNanos();
		for (RenderSection s : todo) {
			SectionMesh m = s.getSectionMesh();
			SectionPos sp = SectionPos.of(s.getSectionNode());
			long held = 0;
			for (var layer : net.minecraft.client.renderer.chunk.ChunkSectionLayer.values()) {
				var d = m.getSectionDraw(layer);
				held += d == null ? 0 : d.indexCount();
			}
			long fresh = 0;
			boolean visSame = true;
			var region = regions.createRegion(mc.level, s.getSectionNode());
			var results = compiler.compile(sp, region, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN, pack);
			try {
				for (var e : results.renderedLayers.entrySet()) {
					fresh += e.getValue().drawState().indexCount();
				}
				if (m != CompiledSectionMesh.UNCOMPILED && m != CompiledSectionMesh.EMPTY) { // (EMPTY, a section with nothing to draw, is see-through by the game's design)
					for (var d1 : dirs) {
						for (var d2 : dirs) {
							if (d1.ordinal() < d2.ordinal() && m.facesCanSeeEachother(d1, d2) != results.visibilitySet.visibilityBetween(d1, d2)) {
								visSame = false;
							}
						}
					}
				}
			} finally {
				results.release();
				pack.clearAll();
			}
			int cls = held == 0 && fresh == 0 ? 0 : held == 0 ? 1 : fresh == 0 ? 2 : held == fresh ? 0 : 3;
			char st = m == CompiledSectionMesh.UNCOMPILED ? 'u' : m.hasRenderableLayers() ? 'b' : 'n';
			boolean g = graph.getNode(s) != null, v = visible.containsKey(s);
			var ds = tracker == null ? null : tracker.getDirtyState(s.getSectionNode());
			boolean dirty = ds != null && ds.isDirty();
			int[] c = counts[cls];
			c[0]++;
			c[1] += st == 'u' ? 1 : 0;
			c[2] += g ? 1 : 0;
			c[3] += v ? 1 : 0;
			c[4] += dirty ? 1 : 0;
			c[5] += visSame ? 0 : 1;
			c[6] += v && dirty ? 1 : 0;
			c[7] += v && !dirty ? 1 : 0;
			long t0 = m.getCompileTaskStartTime();
			if (file != null && (cls != 0 || !visSame)) {
				sb.append(sp.x()).append(' ').append(sp.y()).append(' ').append(sp.z()).append(' ').append(st).append(' ').append(g ? 1 : 0).append(' ')
						.append(v ? 1 : 0).append(' ').append(dirty ? 1 : 0).append(' ').append(held).append(' ').append(fresh).append(' ')
						.append(visSame ? 1 : 0).append(' ').append(t0 == 0 ? -1 : (nowNs - t0) / 1_000_000L).append(' ')
						.append(new String[] {"ok", "missing", "ghost", "stale"}[cls]).append('\n');
			}
		}
		if (file != null) {
			java.nio.file.Files.writeString(file, sb.toString());
		}
		StringBuilder out = new StringBuilder("ok audit " + todo.size() + " sections (all/uncompiled/graph/visible/dirty/visdiffers/visible+dirty/visible+clean):");
		String[] names = {"ok", "missing", "ghost", "stale"};
		for (int i = 0; i < 4; i++) {
			out.append(' ').append(names[i]).append(java.util.Arrays.toString(counts[i]));
		}
		return out.toString();
	}
}
