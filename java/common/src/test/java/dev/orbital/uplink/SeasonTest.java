package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Season;
import dev.orbital.Settings;
import java.util.List;
import java.util.Set;
import net.minecraft.util.SpecialDates;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The seasonal lasers (dev.orbital.Season): who may load them when, and the wheel with and without them. */
class SeasonTest {
	@AfterEach
	void back() {
		System.clearProperty("orbital.season");
		Catalog.hide(Set.of());
	}

	@Test
	void theDayIsTheGamesOwnChristmas() {
		assertEquals(SpecialDates.isExtendedChristmas(), Season.today());
		assertEquals(List.of("--12-24", "--12-25", "--12-26"), SpecialDates.CHRISTMAS_RANGE.stream().map(Object::toString).toList(), "Season.closed says these days");
		for (String k : Season.KEYS) {
			assertTrue(Laser.byKey(k) != null, k);
		}
	}

	@Test
	void outOfSeasonOnlyForThoseWhoAskedForIt() {
		System.setProperty("orbital.season", "off");
		Settings.Player s = new Settings.Player();
		assertFalse(Season.open("naughtylist", s), "by the date unless set");
		assertTrue(Season.open("nuke", s));
		s.seasonal = true;
		assertTrue(Season.open("naughtylist", s), "SEASONAL EVENTS on");
		s.seasonal = false;
		s.season = true;
		assertTrue(Season.open("naughtylist", s), "in season by the player's own clock");
		s.season = false;
		System.setProperty("orbital.season", "on");
		assertTrue(Season.open("naughtylist", s), "in season by the server's");
	}

	@Test
	void theWheelListsItOnlyInSeason() {
		int i = Catalog.indexOf("naughtylist");
		int all = Catalog.members(Catalog.BOMBS).size();
		assertTrue(Catalog.members(Catalog.BOMBS).contains(i));
		Catalog.hide(Season.KEYS);
		assertEquals(all - 1, Catalog.members(Catalog.BOMBS).size());
		assertFalse(Catalog.members(Catalog.BOMBS).contains(i));
		assertEquals(i, Catalog.indexOf("naughtylist"), "no laser's place moves");
		Catalog.hide(Set.of());
		assertEquals(all, Catalog.members(Catalog.BOMBS).size());
	}

	@Test
	void anOpenWheelTakesItInAndLetsItGo() {
		for (float[] size : Kit.SIZES) {
			Catalog.hide(Season.KEYS);
			Geo.Map m = Kit.gui(size);
			Ctx c = Kit.ctx(Kit.key("nuke"));
			UplinkLayoutTest.weakPc(c);
			Uplink u = Uplink.open(c, m, Kit.FONT);
			Kit.settle(u, c, m, Kit.NONE);
			int off = u.blades.size();
			// (from the settings page, as the row does it)
			Kit.clickOn(u, c, UplinkState.H_SETTINGS);
			Kit.settle(u, c, m, Kit.NONE);
			assertEquals(new UplinkState.Act.Seasonal(1), Kit.clickOn(u, c, new UplinkState.Hit.SheetSeasonal(1)));
			Catalog.hide(Set.of());
			u.relist();
			Kit.settle(u, c, m, Kit.NONE);
			u.shutSheet();
			Kit.settle(u, c, m, Kit.NONE);
			assertEquals(off + 1, u.blades.size());
			int i = Kit.key("naughtylist");
			float[] at = Kit.atBlade(u, i);
			Kit.settle(u, c, m, at);
			assertEquals(i, u.focus, "its blade can be pointed at");
			assertTrue(u.blades.stream().allMatch(b -> b.o > 0.98f && Math.abs(b.a) < 1f && b.s > 0.98f), "every blade out again");
			// (and gone as it is pointed at, midnight passing)
			Catalog.hide(Season.KEYS);
			u.relist();
			assertEquals(-1, u.focus);
			Kit.settle(u, c, m, Kit.NONE);
			assertEquals(off, u.blades.size());
			assertTrue(u.blades.stream().allMatch(b -> b.o > 0.98f));
		}
	}
}
