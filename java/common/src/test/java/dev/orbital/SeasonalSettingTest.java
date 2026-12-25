package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import org.junit.jupiter.api.Test;

/** `/orbital seasonal on|off` (SEASONAL EVENTS): off unless set, and its two words offered in the chat. */
class SeasonalSettingTest {
	@Test
	void offUnlessSetAndItsWordsAreOffered() {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
		OrbitalCommands.register(d, null, null);
		assertEquals(List.of("off", "on"), d.getRoot().getChild("orbital").getChild("seasonal").getChildren().stream().map(c -> c.getName()).sorted().toList());
		assertFalse(new Settings.Player().seasonal);
	}
}
