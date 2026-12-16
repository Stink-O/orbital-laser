import dev.orbital.client.warp.WarpShaders;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Distant Horizons' terrain program with each world warp joined, as DhWarp hands it to the driver (WarpShaders.dhVertex and
 * dhFragment over its jar's shaders and the warp's GLSL), written as dh_WARP.vert and dh_WARP.frag for tools/maccheck/run.sh.
 *
 *   java -cp CLASSES DhJoin DH_SHADERS(terrain/gl) WARP_DIR OUT
 */
public class DhJoin {
	public static void main(String[] args) throws Exception {
		Path dh = Path.of(args[0]), warps = Path.of(args[1]), out = Path.of(args[2]);
		Files.createDirectories(out);
		String vert = Files.readString(dh.resolve("vert.vert")), frag = Files.readString(dh.resolve("frag.frag"));
		for (String warp : new String[] {"fold", "worldeater", "earthquake", "foldripple", "foldfar", "foldswell", "foldslam", "foldshut", "foldback", "foldafter"}) {
			Path wv = warps.resolve(warp + "_vertex.glsl"), wf = warps.resolve(warp + "_fragment.glsl");
			if (!Files.exists(wv)) {
				continue;
			}
			Files.writeString(out.resolve("dh_" + warp + ".vert"), WarpShaders.dhVertex(vert, Files.readString(wv)));
			Files.writeString(out.resolve("dh_" + warp + ".frag"), WarpShaders.dhFragment(frag,
					Files.readString(Files.exists(wf) ? wf : warps.resolve("fold_fragment.glsl")), warp.equals("foldripple") || warp.equals("foldfar") || warp.equals("foldafter")));
			System.out.println("dh_" + warp);
		}
	}
}
