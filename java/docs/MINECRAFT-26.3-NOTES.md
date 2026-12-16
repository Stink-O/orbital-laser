# Minecraft 26.3: what the port relies on

Facts about the game (and its loaders) that the port's code depends on and that are easy to get wrong coming from older
versions or from the Horizon side. Each names the code that relies on it, so a change in a later game version can be traced.

## Names and build

- **The game ships unobfuscated.** The names in the code are Mojang's own, with no mappings layer: Loom and ModDevGradle compile
  against the game's classes as they are. A resource name is an `Identifier` (`net.minecraft.resources.Identifier`).
- **Java 25.** The game runs on it and the mod is compiled for it (`options.release = 25`).
- **Two private fields** the common code needs are widened by `common/orbital.accesswidener` (Fabric) and
  `META-INF/accesstransformer.cfg` (NeoForge); keep the two in step.

## Drawing

- **The GPU API is `com.mojang.renderpearl`**: `GpuDevice`, `RenderPipeline` (built from a `RenderPipelines` snippet), a
  `BindGroupLayout` naming each sampler and uniform block, `RenderPass` from the command encoder, `GpuBufferSlice`. The strike
  passes are pipelines of the mod's own drawn into the main render target (`client/StrikeShader`).
- **A `MappableRingBuffer` has three slots** and a strike uses one a frame; a fourth draw in the same frame would land on a slot
  still in use. Every strike drawn in a frame has a ring buffer of its own (`StrikeDraw.ring`).
- **Depth is reversed:** 1 at the near plane, 0 at the far. `Projection.getMatrix` is JOML's zero-to-one perspective with near and
  far swapped. The depth merges (`StrikeShader.mergeDh`, `mergeGround`) and every pass's "far" (`RAY_DEPTH`) work that way round.
- **Two backends.** OpenGL is the default; Vulkan is under Video Settings > Graphics API (on a Mac through MoltenVK). The port's
  pipeline building and timings talk to OpenGL; under Vulkan it says so on the wheel (`client/GraphicsApi`).
- **The shaders go through two compilers.** A pipeline's GLSL is compiled to SPIR-V with shaderc, and for the OpenGL backend
  SPIR-V is turned back into GLSL 330 with SPIRV-Cross, which is what the driver compiles. So a pass may only use what survives
  that trip and GLSL 3.30 (the half-float packing functions do not). `tools/ShaderCheck.java --gl` runs the same two steps.
- **A pipeline is compiled on the render thread the first time it is drawn**, and the driver takes seconds to a minute on a big
  pass. The port catches the GLSL as the game's builder makes it and has it built elsewhere (`mixin/GlPipelineRecompilerMixin`,
  `client/ShaderWarmup`, `GlPrograms`, `ShaderProc`).
- **The level's projection is made in a local** inside `GameRenderer.renderLevel`, with the view bob, the hurt tilt and the nausea
  wobble on it, and only handed to the projection buffer. The camera's own projection has none of them. `mixin/GameRendererMixin`
  copies it on its way to the buffer; the shake goes onto the `PoseStack` handed to `bobHurt`.
- **The end of the level's main pass** is where the passes draw: Fabric API's `END_MAIN` level render event. NeoForge's
  `RenderLevelStageEvent.AfterLevel` comes later, after the weather, the clouds and the game's post passes, so NeoForge has a mixin
  of its own at that point (`neoforge/.../mixin/LevelRendererEndMainMixin`).
- **The HUD draws through `GuiGraphicsExtractor`** and layers registered with the loader (Fabric API's `HudElementRegistry`;
  `client/platform/ClientEvents.HUD_FIRST` and the rest).

## Other mods' drawing

- **Iris** lays its shader pack's finished picture over the screen at the end of the level, over anything drawn there. With a pack
  on, the passes draw at the start of `GameRenderer.render3dHud` instead, before the depth is cleared for the hand. Whether a pack
  is on is asked of Iris's API by reflection (`StrikeShader.shaderPackActive`); the port compiles without Iris.
- **Sodium** draws the terrain itself; the world warp has mixins into its renderer as well as the game's (`mixin/warp/Sodium*`).
- **Distant Horizons** draws the land past the render distance into a depth of its own, which the game's depth knows nothing of.
  With Iris installed it draws through its own OpenGL renderer and hands out only an OpenGL texture number (`client/DhDepth`).

## Items

- **An item's properties carry its key** (`Item.Properties.setId`): register it with the same key (`OrbitalItems.register`).
- **Item models** are chosen by `assets/<namespace>/items/<item>.json` (`"model": {"type": "minecraft:model", ...}` and the other
  model types), not by a model of the item's name alone.
- **`CUSTOM_MODEL_DATA`** is a component with four lists (floats, flags, strings, colours), which the item's model file can tint
  and switch on. The Orbital Override puts the loaded laser's colour and two flags on its stack (`DesignatorItem.inventoryTick`).
- **Holding to use:** `ItemUtils.startUsingInstantly` in `use`, a long `getUseDuration`, and `onUseTick` counts down on both
  sides; `getUseAnimation` returns an `ItemUseAnimation`.

## The world

- **Chunk tickets** are registry entries (`BuiltInRegistries.TICKET_TYPE`): a `TicketType` has a timeout and flags (loading,
  simulation, keeping the dimension active, saved with the world). The tickets `/forceload` makes are saved; the port's own are
  not (`Strike.registerTickets`).
- **Heightmaps**: `MOTION_BLOCKING_NO_LEAVES` for the ground under a point, `WORLD_SURFACE` for the top of a
  column with its trees and snow (`world/Columns`).
- **Permissions** are a permission set, not a number: a command source run at full power is
  `withPermission(LevelBasedPermissionSet.OWNER)`.
- **`playsound`** sends a sound only to players within its range of where it is played (16 blocks, or 16 x the volume when the
  volume is over 1), except that a player outside it hears the sound from their own spot at the least volume given, however far
  off. A sound meant to fade with distance goes as a packet instead (PARITY.md, Sounds).
- **The sound engine has 8 channels for streamed sounds**; a streamed sound with no channel free is not heard, so the port plays
  such a sound from memory instead (`NetClient.FromMemory`).
