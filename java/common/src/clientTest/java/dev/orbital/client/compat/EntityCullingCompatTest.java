package dev.orbital.client.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.orbital.client.warp.OrEntityWarp;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** EntityCulling is told to show everything exactly while a strike moves the land (a stand-in with its 1.11 and 1.12 shape). */
class EntityCullingCompatTest {
	public static class Base {
		public static Base instance;
		final List<Function<Object, Boolean>> entities = new ArrayList<>(), blocks = new ArrayList<>();

		public void addDynamicEntityWhitelist(Function<Object, Boolean> f) {
			entities.add(f);
		}

		public void addDynamicBlockEntityWhitelist(Function<Object, Boolean> f) {
			blocks.add(f);
		}
	}

	@AfterEach
	void reset() {
		OrEntityWarp.live = false;
		Base.instance = null;
	}

	@Test
	void everythingShowsWhileTheLandMoves() throws Exception {
		Base.instance = new Base();
		EntityCullingCompat.tell(Base.class);
		Function<Object, Boolean> e = Base.instance.entities.getFirst(), b = Base.instance.blocks.getFirst();
		for (boolean live : new boolean[] {false, true, false}) {
			OrEntityWarp.live = live;
			assertEquals(live, e.apply("a cow"));
			assertEquals(live, b.apply("a chest"));
		}
	}

	@Test
	void notStartedIsSaid() {
		assertThrows(IllegalStateException.class, () -> EntityCullingCompat.tell(Base.class));
	}
}
