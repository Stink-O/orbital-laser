package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.Net;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A strike being drawn on this client (StrikeShader's registry holds them): what the server said of it (Net.StrikeFx), its look
 * (client/fx/Looks), its clock kept to the server's ticks, and its table (`mod_data`: Plan.Words sent as Net.StrikeData and
 * StrikeWords) as an R32_UINT texture on the card, of which only the changed rows go up. The Rust keeps the same in lib.rs's
 * strike state and hands `mod_data` to the fork as a storage buffer.
 */
final class LiveStrike implements Look.Table {
	/** The table texture's width in words (a row). */
	static final int DATA_WIDTH = 4096;

	final Net.StrikeFx fx;
	final Look look;
	/** Its clock: the server's ticks (Net.StrikeClock) and the picture's (StrikeClock). */
	final StrikeClock time;
	int[] words;           // the table, as far as it has arrived (null until the first words)
	boolean dirty;         // words changed since the last upload
	int dirtyLo = Integer.MAX_VALUE, dirtyHi; // which words changed since then ([lo, hi)): only their rows are uploaded
	int rows;              // the texture's rows
	GpuTexture texture;
	GpuTextureView view;
	/** Whether its first frame was said in the log. */
	boolean logged;
	/** The tick its look's TableWriter last ran at (the World Eater's pieces, once a tick). */
	int writtenTick = -1;
	/** The length the pass reads as its table's (Look.Table.length: the Orrery's, whose table holds more than its pass reads); under 0: the words'. */
	int passLength = -1;
	// the World Eater's warp's params kept between frames (lib.rs keeps them in the strike's params: the mound's x, z and the angle it
	// goes under the land at, which the next frame's warp reads when it has none)
	float weX = Float.NaN, weZ, weAng;
	boolean weWarp;
	/** The Earthquake's sixteen params this frame (EqClient.frame), null for every other laser. */
	float[] eq;
	/** Frames in a row that failed to draw. */
	int errors;
	/**
	 * The Orrery only: its frame was taken at the start of this frame ({@link StrikeShader#frameStart}: the picture's clock moved on and
	 * the islands' work done at it), so the passes' loop must not move the clock on again or take the frame again. {@code startedFrame} is
	 * set at the start, and the passes' loop turns it into {@code passFramed} for that loop's use.
	 */
	boolean startedFrame, passFramed;

	LiveStrike(Net.StrikeFx fx, int[] words) {
		this.fx = fx;
		this.look = Looks.of(fx.laser());
		this.words = words;
		this.dirty = words != null;
		if (words != null) {
			changed(0, words.length);
		}
		this.time = new StrikeClock(Math.round(fx.offset() * 20f), System.nanoTime());
	}

	/** Its look's world warp (NONE for a laser this client does not know). */
	Look.Warp warp() {
		return look == null ? Look.Warp.NONE : look.warp();
	}

	/** The pass it draws with now (Looks.passOf). */
	String passName() {
		return Looks.passOf(fx.laser());
	}

	/**
	 * The strike's time as its picture shows it (StrikeClock: by default the wall clock steered to the server's ticks; with
	 * `-Dorbital.clock=server` the server's last tick and the part of a tick since it came, never more than a tick past it).
	 */
	float clock() {
		if (!Float.isNaN(StrikeShader.heldClock)) {
			return StrikeShader.heldClock; // (measuring only: `mcctl foldcull hold T`)
		}
		return time.shown(System.nanoTime());
	}

	/** The picture's clock in whole ticks (the Rust's params[3] before the part of a tick). */
	int shownTick() {
		if (!Float.isNaN(StrikeShader.heldClock)) {
			return (int) Math.floor(StrikeShader.heldClock * 20f);
		}
		return time.shownTick(System.nanoTime());
	}

	/** Once a frame, before it is drawn: the picture's clock moved on (`paused`: the game is). */
	void frame(long now, boolean paused) {
		float shown = time.frame(now, paused);
		StrikeClock.traceFrame(now, fx.id(), time.serverClock(now), shown);
	}

	@Override
	public void changed(int lo, int hi) {
		dirty = true;
		dirtyLo = Math.min(dirtyLo, lo);
		dirtyHi = Math.max(dirtyHi, hi);
	}

	@Override
	public int[] words() {
		return words;
	}

	@Override
	public void words(int[] w) {
		words = w;
	}

	@Override
	public void length(int n) {
		if (n != passLength) {
			passLength = n;
			dirty = true; // (the length texel goes up with the next upload, whether or not a word changed)
		}
	}

	@Override
	public int tick() {
		return shownTick();
	}

	@Override
	public int writtenTick() {
		return writtenTick;
	}

	@Override
	public void writtenTick(int t) {
		writtenTick = t;
	}

	/** The strike is over (or replaced, or stopped): its picture goes, and the Fold's or the Earthquake's world warp with it. */
	void drop() {
		release();
		NlClient.end(fx.id());
		if (warp() == Look.Warp.FOLD) {
			FoldWarp.end(fx.id());
		}
		if (warp() == Look.Warp.EARTHQUAKE) {
			EqClient.end(fx.id());
		}
		if (warp() == Look.Warp.ORRERY) {
			OrClient.end(fx.id());
		}
	}

	/** Its table's texture given back to the card. */
	void release() {
		if (texture != null) {
			view.close();
			texture.close();
			view = null;
			texture = null;
			rows = 0;
		}
	}

	// ---- the table on the card ----------------------------------------------------------------------------------------------

	/** The upload buffer (native, native byte order), and the length row's; shared by every strike, freed when none is on. */
	private static ByteBuffer uploadBuf;
	private static ByteBuffer lenBuf;

	/**
	 * The strike's table as an unsigned-integer texture, DATA_WIDTH words a row, zero past the words that have arrived. (The
	 * original's pass reads the table's exact length with arrayLength; here it reads the texture's, which is the table's rounded up
	 * to whole rows: every word past the arrived ones reads 0, as the original's reads of words past its end do.) Only the rows
	 * whose words changed since the last upload go up (a table that grows a piece at a time, or the World Eater's pieces each tick,
	 * was the whole table each time), through one native buffer kept for it, freed when no strike is on.
	 */
	void upload() {
		int[] words = this.words;
		dirty = false;
		int lo = Math.max(0, dirtyLo), hi = Math.min(words.length, dirtyHi);
		dirtyLo = Integer.MAX_VALUE;
		dirtyHi = 0;
		// (one row past the words: its first word is how many have arrived, which the pass reads as the table's length: md_len)
		int rows = Math.max(1, (words.length + DATA_WIDTH - 1) / DATA_WIDTH) + 1;
		int r0, r1; // the rows of words to upload, [r0, r1)
		if (texture == null || rows != this.rows) {
			release();
			texture = RenderSystem.getDevice().createTexture("orbital strike table", 1 | 4, GpuFormat.R32_UINT, DATA_WIDTH, rows, 1, 1);
			GlDiag.texture("the strike data table", GpuFormat.R32_UINT, DATA_WIDTH, rows);
			view = RenderSystem.getDevice().createTextureView(texture);
			this.rows = rows;
			r0 = 0;
			r1 = rows - 1; // (all of them, zeros past the words: a new texture's are undefined)
		} else if (lo < hi) {
			r0 = lo / DATA_WIDTH;
			r1 = (hi + DATA_WIDTH - 1) / DATA_WIDTH;
		} else {
			r0 = r1 = 0;
		}
		CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
		if (r1 > r0) {
			ByteBuffer buf = uploadBuffer((r1 - r0) * DATA_WIDTH * 4);
			int from = r0 * DATA_WIDTH, to = Math.min(words.length, r1 * DATA_WIDTH);
			buf.asIntBuffer().put(words, from, to - from);
			// (the rest of the last row is zero: past the words)
			org.lwjgl.system.MemoryUtil.memSet(org.lwjgl.system.MemoryUtil.memAddress(buf) + (long) (to - from) * 4, 0, (long) (r1 * DATA_WIDTH - to) * 4);
			enc.writeToTexture(texture, buf, 0, 0, 0, r0, DATA_WIDTH, r1 - r0);
		}
		// the length row: the count in its first word (the row is all zeros past it, from the texture's first upload)
		if (lenBuf == null) {
			lenBuf = org.lwjgl.system.MemoryUtil.memCalloc(DATA_WIDTH * 4); // (16 KB, kept: zeros past its first word)
		}
		ByteBuffer len = lenBuf;
		len.putInt(0, passLength >= 0 ? passLength : words.length);
		enc.writeToTexture(texture, len, 0, 0, 0, rows - 1, r0 == 0 && r1 == rows - 1 ? DATA_WIDTH : 1, 1);
		GlDiag.after("the strike data table's first upload");
	}

	/** The upload buffer, at least `bytes` long, its position 0 and limit `bytes`. */
	private static ByteBuffer uploadBuffer(int bytes) {
		if (uploadBuf == null || uploadBuf.capacity() < bytes) {
			if (uploadBuf != null) {
				org.lwjgl.system.MemoryUtil.memFree(uploadBuf);
			}
			uploadBuf = org.lwjgl.system.MemoryUtil.memAlloc(Math.max(bytes, DATA_WIDTH * 16)).order(ByteOrder.nativeOrder());
		}
		uploadBuf.clear().limit(bytes);
		return uploadBuf;
	}

	/** No strike on: the upload buffer given back. */
	static void freeUpload() {
		if (uploadBuf != null) {
			org.lwjgl.system.MemoryUtil.memFree(uploadBuf);
			uploadBuf = null;
		}
	}
}
