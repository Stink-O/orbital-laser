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
 * `/orbital farland on|off|auto|always` (the far land, client/farland): the four words and nothing else parse, and each is offered in
 * the chat as it is typed. What each does on the client (FarLand.Mode, kept as `farland=`) is FarLandModeTest's.
 */
class FarLandSettingTest {
	private static CommandDispatcher<CommandSourceStack> dispatcher() {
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
	void theCommandTakesOnOffAutoAndAlways() {
		CommandDispatcher<CommandSourceStack> d = dispatcher();
		for (String ok : List.of("orbital farland on", "orbital farland off", "orbital farland auto", "orbital farland always")) {
			assertTrue(accepted(d, ok), ok);
		}
		for (String bad : List.of("orbital farland", "orbital farland sometimes", "orbital farland always on", "orbital farland strikes")) {
			assertFalse(accepted(d, bad), bad + " is refused");
		}
		assertEquals(List.of("always", "auto", "off", "on"),
				d.getRoot().getChild("orbital").getChild("farland").getChildren().stream().map(c -> c.getName()).sorted().toList());
	}
}
