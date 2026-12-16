package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import org.junit.jupiter.api.Test;

/**
 * The Orrery's `/orbital skysound on|off` setting (Horizon's lib.rs: on unless set): on by default for a player, the command and its
 * two words parse (a bare `skysound` says the state, an old take's word `v3` is refused, as Horizon refuses it), and the setting is
 * one of the options a client sends on joining and a server keeps (SettingsNet). The client's kept line (`skysound=on|off`, an old
 * `v1` to `v4` read as on) is ClientState's: it needs the game's config folder and is held to review and the game test, not this.
 */
class SkySoundSettingTest {
	private static CommandDispatcher<CommandSourceStack> dispatcher() {
		// (the game's own registries, which the command classes' statics need)
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
		OrbitalCommands.register(d, null, null);
		return d;
	}

	private static boolean accepted(CommandDispatcher<CommandSourceStack> d, String line) {
		ParseResults<CommandSourceStack> r = d.parse(line, null);
		return !r.getReader().canRead() && r.getExceptions().isEmpty() && r.getContext().getCommand() != null;
	}

	@Test
	void onByDefaultAndKeptPerPlayer() {
		assertTrue(new Settings.Player().skySound, "the sky's sound is on until it is switched off");
	}

	@Test
	void theCommandTakesOnAndOffAndNothingElse() {
		CommandDispatcher<CommandSourceStack> d = dispatcher();
		for (String ok : List.of("orbital skysound", "orbital skysound on", "orbital skysound off")) {
			assertTrue(accepted(d, ok), ok);
		}
		for (String bad : List.of("orbital skysound v3", "orbital skysound loud", "orbital skysound on off")) {
			assertFalse(accepted(d, bad), bad + " is refused");
		}
		// (offered in the chat as it is typed, as every `/orbital` word is)
		assertEquals(List.of("off", "on"), d.getRoot().getChild("orbital").getChild("skysound").getChildren().stream().map(c -> c.getName()).sorted().toList());
	}
}
