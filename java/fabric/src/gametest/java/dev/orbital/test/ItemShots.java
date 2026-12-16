package dev.orbital.test;

import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * TEST ONLY. Pictures of the Orbital Override for judging its look (tools/ctest.sh LASER items=1 [looks=new,old,var_b,...]):
 * the hotbar beside vanilla items, the hand from first person idle and charging, and from third person as another player sees
 * it (a camera of its own about four blocks off, front and three-quarters on, idle and charging). `looks`: new (the item as
 * wired), old (the first flat sprite), or any item definition under orbitaltest: (the test's variants and transform tries),
 * put on the item through the item_model component. Nothing is fired: each charge is let go before it would fire.
 */
public final class ItemShots {
	/** The local player drawn while the camera is another entity (ShowSelfMixin). */
	public static volatile boolean showSelf;

	/** Ticks the use button is held before a charging picture: under DesignatorItem.HOLD_TICKS, so nothing fires. */
	private static final int CHARGE = 8;

	private static final String NEW = "orbitallaser:orbital_override";

	/** The player faces +x (yaw -90), looking a little down; their right hand is on the +z side. */
	private static final float YAW = -90f, PITCH = 12f;

	private ItemShots() {}

	static void run(ClientGameTestContext ctx, TestServerContext server, Path out, double ex, int py, double ez) {
		if ("1".equals(System.getProperty("orbital.ctest.keyhint"))) {
			keyHint(ctx, server, out, ex, py, ez);
			return;
		}
		if ("1".equals(System.getProperty("orbital.ctest.clips"))) {
			clips(ctx, server, out, ex, py, ez);
			return;
		}
		// (light and sound only, should a charge ever run to the end)
		server.runOnServer(s -> {
			for (var pl : s.getPlayerList().getPlayers()) {
				dev.orbital.Settings.of(pl.getUUID()).terrain = false;
			}
		});
		server.runCommand("clear @a");
		// (every recipe known first, so none is unlocked, with its toast, as the items go in)
		server.runCommand("recipe give @a *");
		// (vanilla items beside it in the hotbar, to judge its place and size among them)
		server.runCommand("item replace entity @a hotbar.1 with minecraft:spyglass");
		server.runCommand("item replace entity @a hotbar.2 with minecraft:iron_sword");
		server.runCommand("item replace entity @a hotbar.3 with minecraft:torch");
		server.runCommand("item replace entity @a hotbar.4 with minecraft:compass");
		// (a look: new, old or a test item definition's name, then @-separated options: night (midnight), laser=KEY (that laser
		// loaded: the stack takes its colour, DesignatorItem.inventoryTick), norays (the god rays off, -Dorbital.godrays=off))
		for (String look : System.getProperty("orbital.ctest.looks", "new,old").split(",")) {
			String[] o = look.split("@");
			String base = o[0];
			String model = base.equals("new") ? null : base.equals("old") ? "orbitaltest:old_designator" : "orbitaltest:" + base;
			boolean night = false, norays = false;
			String laser = "plasma";
			for (int k = 1; k < o.length; k++) {
				night |= o[k].equals("night");
				norays |= o[k].equals("norays");
				if (o[k].startsWith("laser=")) {
					laser = o[k].substring(6);
				}
			}
			String key = laser;
			System.setProperty("orbital.godrays", norays ? "off" : "on");
			server.runOnServer(s -> {
				for (var pl : s.getPlayerList().getPlayers()) {
					dev.orbital.Settings.of(pl.getUUID()).laser = key;
				}
			});
			server.runCommand(night ? "time set 18000" : "time set 6000");
			server.runCommand("item replace entity @a hotbar.0 with " + NEW + (model == null ? "" : "[minecraft:item_model=\"" + model + "\"]"));
			views(ctx, server, out, ex, py, ez, look.replace("@", "-").replace("=", ""));
		}
		System.clearProperty("orbital.godrays");
		server.runCommand("time set 6000");
	}

	private static void face(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			var p = mc.player;
			p.setYRot(YAW);
			p.yRotO = YAW;
			p.setXRot(PITCH);
			p.xRotO = PITCH;
			p.yHeadRot = YAW;
			p.yHeadRotO = YAW;
			p.yBodyRot = YAW;
			p.yBodyRotO = YAW;
		});
	}

	private static void views(ClientGameTestContext ctx, TestServerContext server, Path out, double ex, int py, double ez, String look) {
		String pre = "item-" + look + "-";
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.1f %.1f", ex, py, ez, YAW, PITCH));
		ctx.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			mc.options.guiScale().set(4);
			mc.options.fov().set(90);
			mc.options.bobView().set(false);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			showSelf = false;
			mc.setCameraEntity(mc.player);
			if (mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		ctx.waitTicks(20);
		face(ctx);
		ctx.waitTicks(20);

		// first person, as the player sees it: the hotbar and the hand, idle and charging (FOV 90, as the owner plays)
		shot(ctx, out, pre + "fp-idle");
		charge(ctx, out, pre + "fp-charging");

		// as another player sees it: a camera of its own (an invisible marker armour stand) about four blocks off, no HUD
		double ey = py + 1.62;
		double a = Math.toRadians(40);
		double[][] cams = {
				// camera offset from the eye (x ahead of the player, z to their right hand), where it looks (offset from the eye)
				{4.0, -0.25, 0.25, 0, -0.45, 0.15},
				{4.0 * Math.cos(a), -0.25, 4.0 * Math.sin(a), 0, -0.45, 0.15},
		};
		String[] names = {"front", "threequarter"};
		ctx.runOnClient(mc -> {
			mc.options.fov().set(40);
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		for (int i = 0; i < cams.length; i++) {
			double[] v = cams[i];
			double cx = ex + v[0], cy = ey + v[1], cz = ez + v[2];
			double dx = ex + v[3] - cx, dy = ey + v[4] - cy, dz = ez + v[5] - cz;
			float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
			float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
			server.runCommand("kill @e[type=minecraft:armor_stand,tag=orbital_cam]");
			server.runCommand(String.format(Locale.ROOT,
					"summon minecraft:armor_stand %.3f %.3f %.3f {Tags:[\"orbital_cam\"],Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[%.2ff,%.2ff]}",
					cx, cy, cz, yaw, pitch));
			ctx.waitTicks(5);
			boolean found = ctx.computeOnClient(mc -> {
				Entity cam = null;
				for (Entity e : mc.level.entitiesForRendering()) {
					if (e instanceof ArmorStand && e.distanceToSqr(cx, cy, cz) < 0.01) {
						cam = e;
					}
				}
				if (cam == null) {
					return false;
				}
				cam.setYRot(yaw);
				cam.yRotO = yaw;
				cam.setXRot(pitch);
				cam.xRotO = pitch;
				// (a living entity's view turns with its head)
				if (cam instanceof LivingEntity le) {
					le.yHeadRot = yaw;
					le.yHeadRotO = yaw;
					le.yBodyRot = yaw;
					le.yBodyRotO = yaw;
				}
				mc.setCameraEntity(cam);
				showSelf = true;
				return true;
			});
			if (!found) {
				throw new AssertionError("ItemShots: the camera stand for the " + names[i] + " view did not reach the client");
			}
			face(ctx);
			ctx.waitTicks(2);
			shot(ctx, out, pre + "tp-" + names[i] + "-idle");
			charge(ctx, out, pre + "tp-" + names[i] + "-charging");
		}
		ctx.runOnClient(mc -> {
			showSelf = false;
			mc.setCameraEntity(mc.player);
			if (mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		server.runCommand("kill @e[type=minecraft:armor_stand,tag=orbital_cam]");
		ctx.waitTicks(2);
	}

	/**
	 * Short clips, a picture every tick (20 a second; tools turn them into video): clip-fp (first person, the charge and the
	 * fire), clip-wheel (two lasers picked on the wheel, the glow sweeping to each colour), clip-tp (charging as another player
	 * sees it, three-quarters on).
	 */
	private static void clips(ClientGameTestContext ctx, TestServerContext server, Path out, double ex, int py, double ez) {
		server.runOnServer(s -> {
			for (var pl : s.getPlayerList().getPlayers()) {
				dev.orbital.Settings.of(pl.getUUID()).terrain = false;
				dev.orbital.Settings.of(pl.getUUID()).laser = "plasma";
			}
		});
		server.runCommand("clear @a");
		server.runCommand("recipe give @a *");
		server.runCommand("item replace entity @a hotbar.0 with " + NEW);
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.1f %.1f", ex, py, ez, YAW, PITCH));
		ctx.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(0);
			mc.options.guiScale().set(3);
			mc.options.fov().set(90);
			mc.options.bobView().set(false);
			mc.options.setCameraType(CameraType.FIRST_PERSON);
		});
		ctx.waitTicks(30);
		face(ctx);
		// 1: first person, the charge and the fire
		int[] f = {0};
		for (int i = 0; i < 8; i++) {
			frame(ctx, out, "clip-fp", f);
		}
		// (let go half way first: it sinks back, nothing fires; a picture takes about two ticks)
		ctx.getInput().holdKey(o -> o.keyUse);
		for (int i = 0; i < 4; i++) {
			frame(ctx, out, "clip-fp", f);
		}
		ctx.getInput().releaseKey(o -> o.keyUse);
		for (int i = 0; i < 14; i++) {
			frame(ctx, out, "clip-fp", f);
		}
		ctx.getInput().holdKey(o -> o.keyUse);
		for (int i = 0; i < 22; i++) {
			frame(ctx, out, "clip-fp", f);
		}
		ctx.getInput().releaseKey(o -> o.keyUse);
		for (int i = 0; i < 16; i++) {
			frame(ctx, out, "clip-fp", f);
		}
		server.runOnServer(dev.orbital.Strike::stopAll);
		ctx.waitTicks(40);
		// 2: two lasers picked on the wheel
		f[0] = 0;
		for (String key : new String[] {"downfall", "godly"}) {
			ctx.runOnClient(mc -> dev.orbital.client.OrbitalClient.openWheel());
			for (int i = 0; i < 10; i++) {
				frame(ctx, out, "clip-wheel", f);
			}
			ctx.runOnClient(mc -> {
				// (as the wheel's own pick does: WheelChoices and its sound)
				dev.orbital.client.ClientState.laser = key;
				dev.orbital.client.platform.ClientPlatform.CLIENT.send(new dev.orbital.Net.SelectLaser(key));
				mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, 1.6f, 0.5f));
				mc.gui.setScreen(null);
			});
			for (int i = 0; i < 22; i++) {
				frame(ctx, out, "clip-wheel", f);
			}
		}
		// 3: charging as another player sees it
		server.runOnServer(s -> {
			for (var pl : s.getPlayerList().getPlayers()) {
				dev.orbital.Settings.of(pl.getUUID()).laser = "plasma";
			}
		});
		ctx.runOnClient(mc -> dev.orbital.client.ClientState.laser = "plasma");
		ctx.waitTicks(10);
		double ey = py + 1.62, a = Math.toRadians(40);
		double cx = ex + 3.2 * Math.cos(a), cy = ey - 0.25, cz = ez + 3.2 * Math.sin(a);
		double dx = ex - cx, dy = ey - 0.35 - cy, dz = ez + 0.15 - cz;
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		server.runCommand(String.format(Locale.ROOT,
				"summon minecraft:armor_stand %.3f %.3f %.3f {Tags:[\"orbital_cam\"],Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[%.2ff,%.2ff]}", cx, cy, cz, yaw, pitch));
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> {
			for (Entity e : mc.level.entitiesForRendering()) {
				if (e instanceof ArmorStand && e.distanceToSqr(cx, cy, cz) < 0.01) {
					e.setYRot(yaw);
					e.yRotO = yaw;
					e.setXRot(pitch);
					e.xRotO = pitch;
					if (e instanceof LivingEntity le) {
						le.yHeadRot = yaw;
						le.yHeadRotO = yaw;
						le.yBodyRot = yaw;
						le.yBodyRotO = yaw;
					}
					mc.setCameraEntity(e);
					showSelf = true;
				}
			}
			mc.options.fov().set(40);
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		face(ctx);
		f[0] = 0;
		for (int i = 0; i < 8; i++) {
			frame(ctx, out, "clip-tp", f);
		}
		ctx.getInput().holdKey(o -> o.keyUse);
		for (int i = 0; i < 26; i++) {
			face(ctx);
			frame(ctx, out, "clip-tp", f);
		}
		ctx.getInput().releaseKey(o -> o.keyUse);
		for (int i = 0; i < 24; i++) {
			frame(ctx, out, "clip-tp", f);
		}
		server.runOnServer(dev.orbital.Strike::stopAll);
		ctx.waitTicks(40);
		// 4: from further off and lower, looking up past the holder: the line into the sky
		{
			double bx = ex + 6.5, by = ey - 0.9, bz = ez + 4.5;
			double ddx = ex - bx, ddy = ey + 2.6 - by, ddz = ez - bz;
			float byaw = (float) Math.toDegrees(Math.atan2(-ddx, ddz)), bpitch = (float) -Math.toDegrees(Math.atan2(ddy, Math.hypot(ddx, ddz)));
			server.runCommand("kill @e[type=minecraft:armor_stand,tag=orbital_cam]");
			server.runCommand(String.format(Locale.ROOT,
					"summon minecraft:armor_stand %.3f %.3f %.3f {Tags:[\"orbital_cam\"],Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[%.2ff,%.2ff]}", bx, by, bz, byaw, bpitch));
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				for (Entity e : mc.level.entitiesForRendering()) {
					if (e instanceof ArmorStand && e.distanceToSqr(bx, by, bz) < 0.01) {
						e.setYRot(byaw);
						e.yRotO = byaw;
						e.setXRot(bpitch);
						e.xRotO = bpitch;
						if (e instanceof LivingEntity le) {
							le.yHeadRot = byaw;
							le.yHeadRotO = byaw;
							le.yBodyRot = byaw;
							le.yBodyRotO = byaw;
						}
						mc.setCameraEntity(e);
						showSelf = true;
					}
				}
				mc.options.fov().set(70);
			});
			face(ctx);
			f[0] = 0;
			for (int i = 0; i < 6; i++) {
				frame(ctx, out, "clip-sky", f);
			}
			ctx.getInput().holdKey(o -> o.keyUse);
			for (int i = 0; i < 24; i++) {
				face(ctx);
				frame(ctx, out, "clip-sky", f);
			}
			ctx.getInput().releaseKey(o -> o.keyUse);
			for (int i = 0; i < 20; i++) {
				frame(ctx, out, "clip-sky", f);
			}
			server.runOnServer(dev.orbital.Strike::stopAll);
		}
		ctx.runOnClient(mc -> {
			showSelf = false;
			mc.setCameraEntity(mc.player);
			if (mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		server.runCommand("kill @e[type=minecraft:armor_stand,tag=orbital_cam]");
	}

	/**
	 * keyhint=1: the mark over the hotbar with its key hint (Overlay.keyHint), first person: the wheel's key as bound (R), while
	 * charging, rebound to G, unbound, and back to R, at GUI scales 2 and 3. The key is set in the test's own game folder only.
	 */
	private static void keyHint(ClientGameTestContext ctx, TestServerContext server, Path out, double ex, int py, double ez) {
		server.runOnServer(s -> {
			for (var pl : s.getPlayerList().getPlayers()) {
				dev.orbital.Settings.of(pl.getUUID()).terrain = false;
				dev.orbital.Settings.of(pl.getUUID()).laser = "plasma";
			}
		});
		server.runCommand("clear @a");
		server.runCommand("recipe give @a *");
		server.runCommand("time set 6000");
		server.runCommand("item replace entity @a hotbar.0 with " + NEW);
		server.runCommand("item replace entity @a hotbar.1 with minecraft:spyglass");
		server.runCommand("item replace entity @a hotbar.2 with minecraft:iron_sword");
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.1f %.1f", ex, py, ez, YAW, PITCH));
		for (int scale : new int[] {2, 3}) {
			ctx.runOnClient(mc -> {
				dev.orbital.client.ClientState.laser = "plasma";
				dev.orbital.client.ClientState.terrain = false;
				dev.orbital.client.ClientState.hud = true;
				mc.player.getInventory().setSelectedSlot(0);
				mc.options.guiScale().set(scale);
				mc.options.fov().set(90);
				mc.options.bobView().set(false);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.setCameraEntity(mc.player);
				if (mc.gui.hud.isHidden()) {
					mc.gui.hud.toggle();
				}
				bind(mc, com.mojang.blaze3d.platform.InputConstants.KEY_R);
			});
			ctx.waitTicks(40);
			face(ctx);
			ctx.waitTicks(10);
			String pre = "keyhint-gui" + scale + "-";
			shot(ctx, out, pre + "R");
			charge(ctx, out, pre + "R-charging");
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> bind(mc, com.mojang.blaze3d.platform.InputConstants.KEY_G));
			ctx.waitTicks(5);
			shot(ctx, out, pre + "G-rebound");
			ctx.runOnClient(mc -> bind(mc, -1));
			ctx.waitTicks(20);
			shot(ctx, out, pre + "unbound");
			ctx.runOnClient(mc -> bind(mc, com.mojang.blaze3d.platform.InputConstants.KEY_R));
			ctx.waitTicks(20);
			// (the Nuke loaded: a longer name, the plate in its colour)
			server.runOnServer(s -> {
				for (var pl : s.getPlayerList().getPlayers()) {
					dev.orbital.Settings.of(pl.getUUID()).laser = "nuke";
				}
			});
			ctx.runOnClient(mc -> dev.orbital.client.ClientState.laser = "nuke");
			ctx.waitTicks(40);
			shot(ctx, out, pre + "nuke-R");
			server.runOnServer(s -> {
				for (var pl : s.getPlayerList().getPlayers()) {
					dev.orbital.Settings.of(pl.getUUID()).laser = "plasma";
				}
			});
		}
	}

	/** The wheel's key bound to a GLFW key (-1: unbound), as Controls does. */
	private static void bind(net.minecraft.client.Minecraft mc, int glfw) {
		for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) {
			if (k.getName().equals("key.orbitallaser.wheel")) {
				k.setKey(glfw < 0 ? com.mojang.blaze3d.platform.InputConstants.UNKNOWN : com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(glfw));
			}
		}
		net.minecraft.client.KeyMapping.resetMapping();
	}

	/** One tick on, then its picture (NAME-NNN). */
	private static void frame(ClientGameTestContext ctx, Path out, String name, int[] n) {
		ctx.waitTick();
		ctx.runOnClient(mc -> mc.gui.toastManager().clear());
		ctx.takeScreenshot(TestScreenshotOptions.of(String.format(Locale.ROOT, "%s-%03d", name, n[0]++)).withDestinationDir(out).disableCounterPrefix());
	}

	/** The use button held CHARGE ticks, a picture, then let go (and a pause, so the next charge starts afresh). */
	private static void charge(ClientGameTestContext ctx, Path out, String name) {
		ctx.getInput().holdKey(o -> o.keyUse);
		ctx.waitTicks(CHARGE);
		face(ctx);
		boolean using = ctx.computeOnClient(mc -> mc.player.isUsingItem());
		shot(ctx, out, name);
		ctx.getInput().releaseKey(o -> o.keyUse);
		ctx.waitTicks(10);
		if (!using) {
			System.out.println("[orbital-ctest] ItemShots: " + name + ": the player was not using the item");
		}
	}

	private static void shot(ClientGameTestContext ctx, Path out, String name) {
		// (no toasts over the picture: "New Recipe(s) Unlocked" and the like)
		ctx.runOnClient(mc -> mc.gui.toastManager().clear());
		Path f = ctx.takeScreenshot(TestScreenshotOptions.of(name).withDestinationDir(out).disableCounterPrefix());
		System.out.println("[orbital-ctest] screenshot " + f);
	}
}
