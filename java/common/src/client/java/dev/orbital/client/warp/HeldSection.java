package dev.orbital.client.warp;

import net.minecraft.client.renderer.chunk.SectionMesh;

/** What the game's section (SectionRenderDispatcher.RenderSection) lets the hold do: give it a mesh it was kept from, free one. */
public interface HeldSection {
	/** Takes the mesh in the old one's place and frees the old, as the section would have when the mesh was ready. */
	void orbital$apply(SectionMesh mesh);

	/** Frees a mesh that was kept waiting and will not be shown. */
	void orbital$free(SectionMesh mesh);
}
