package dev.orbital.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A channel's OpenAL source (fx/InStep moves it on to where its strike is). */
@Mixin(Channel.class)
public interface ChannelAccessor {
	@Accessor("source")
	int orbital$source();
}
