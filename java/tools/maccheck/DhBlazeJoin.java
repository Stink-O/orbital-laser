import dev.orbital.client.warp.DhBlazeShaders;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Distant Horizons' Blaze terrain shader with each world warp joined, as DhBlazeWarp hands it to the game (DhBlazeShaders over its jar's
 * terrain/blaze shaders and the warp's GLSL), written as dhb_WARP.vert and dhb_WARP.frag for tools/maccheck/dhblaze-check.sh.
 *
 *   java -cp CLASSES DhBlazeJoin DH_SHADERS(terrain/blaze) WARP_DIR OUT
 */
public class DhBlazeJoin {
	public static void main(String[] args) throws Exception {
		Path dh = Path.of(args[0]), warps = Path.of(args[1]), out = Path.of(args[2]);
		Files.createDirectories(out);
		String vert = Files.readString(dh.resolve("vert.vsh")), frag = Files.readString(dh.resolve("frag.fsh"));
		for (String warp : new String[] {"fold", "worldeater", "earthquake", "foldripple", "foldfar", "foldswell", "foldslam", "foldshut", "foldback", "foldafter"}) {
			Files.writeString(out.resolve("dhb_" + warp + ".vert"), DhBlazeShaders.vertex(vert, Files.readString(warps.resolve(warp + "_vertex.glsl"))));
			Files.writeString(out.resolve("dhb_" + warp + ".frag"), DhBlazeShaders.fragment(frag, Files.readString(warps.resolve(warp + "_fragment.glsl")),
					warp.equals("foldripple") || warp.equals("foldfar") || warp.equals("foldafter")));
			System.out.println("dhb_" + warp);
		}
	}
}
