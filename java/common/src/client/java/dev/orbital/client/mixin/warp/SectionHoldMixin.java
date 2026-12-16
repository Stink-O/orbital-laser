package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.HeldSection;

import dev.orbital.client.warp.WarpGame;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The terrain hold on the game's sections: a section takes a new mesh in `setSectionMesh` (when a compile with nothing to draw is
 * done, and when the last of its buffers has been uploaded); while a hold is on there the mesh waits (WarpGame) and the section
 * keeps its old one, which `setSectionMesh` is made to say it replaced with the game's empty mesh, which releasing frees nothing of.
 */
@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection")
public abstract class SectionHoldMixin implements HeldSection {
	@Shadow
	@Final
	private SectionRenderDispatcher this$0;

	@Shadow
	protected abstract SectionMesh setSectionMesh(SectionMesh mesh);

	@Shadow
	protected abstract void releaseSectionMesh(SectionMesh mesh);

	@Shadow
	public abstract net.minecraft.core.BlockPos getRenderOrigin();

	@Inject(method = "setSectionMesh", at = @At("HEAD"), cancellable = true)
	private void orbital$hold(SectionMesh mesh, CallbackInfoReturnable<SectionMesh> cir) {
		net.minecraft.core.BlockPos o = this.getRenderOrigin();
		if (WarpGame.defer(this, o.getX(), o.getZ(), mesh)) {
			cir.setReturnValue(CompiledSectionMesh.EMPTY);
		}
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void orbital$forget(CallbackInfo ci) {
		WarpGame.forget(this);
	}

	@Override
	public void orbital$apply(SectionMesh mesh) {
		SectionMesh old = this.setSectionMesh(mesh);
		this.orbital$free(old);
	}

	@Override
	public void orbital$free(SectionMesh mesh) {
		java.util.concurrent.locks.ReentrantLock lock = ((SectionRenderDispatcherAccessor) this.this$0).orbital$copyLock();
		lock.lock();
		try {
			this.releaseSectionMesh(mesh);
		} finally {
			lock.unlock();
		}
	}
}
