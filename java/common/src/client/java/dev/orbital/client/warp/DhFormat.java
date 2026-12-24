package dev.orbital.client.warp;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import java.util.List;

/**
 * How many bytes a vertex of Distant Horizons' land takes: 16 (its place and light, its colour, its material, face and tile) up to 3.3,
 * and from 3.4 either that or 24, the same 16 and then a model's offset inside its block and its texture's place (its
 * EDhApiTerrainVertexFormat). Asked by name, so the mod is built against 3.3 and runs with both.
 */
final class DhFormat {
	private DhFormat() {}

	static final int PLAIN = 16, OFFSETS = 24;

	private static boolean looked;
	private static java.lang.reflect.Field definition, bytes;
	private static java.lang.reflect.Method format;

	/** Under its OpenGL renderer: what the frame's render definition says. */
	static int stride(DhApiRenderParam p) {
		try {
			if (!looked) {
				looked = true;
				java.lang.reflect.Field d = DhApiRenderParam.class.getField("renderDefinition");
				java.lang.reflect.Method f = d.getType().getMethod("getTerrainVertexFormat");
				bytes = f.getReturnType().getField("bytesPerVertex");
				format = f;
				definition = d;
			}
			if (definition == null) {
				return PLAIN;
			}
			return bytes.getInt(format.invoke(definition.get(p)));
		} catch (NoSuchFieldException | NoSuchMethodException before34) {
			return PLAIN;
		} catch (Throwable t) {
			definition = null;
			WorldWarp.failed("dh:format", "Distant Horizons' vertex format could not be read: taken as 16 bytes", t);
			return PLAIN;
		}
	}

	/** Under its Blaze renderer: its terrain pipeline's own vertex size. */
	static int stride(RenderPipeline p) {
		List<VertexFormat> f = p == null ? List.of() : p.getVertexFormatBindings();
		return f.isEmpty() || f.get(0) == null ? PLAIN : f.get(0).getVertexSize();
	}
}
