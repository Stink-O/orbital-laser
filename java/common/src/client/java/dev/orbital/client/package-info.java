/**
 * The client: everything the mod does in the player's game (Fabric and NeoForge alike: each loader's client layer calls
 * {@code OrbitalClient.init} and reaches the loader only through {@code client.platform}). The server tells it of a strike; it
 * draws the strike's screen pass, bends the world's land for the lasers that do, plays the strike's sounds in the player's ears,
 * shakes and tints the screen, carries and pushes the player, draws the wheel and what shows over the game, and keeps the player's
 * own settings. The Rust's counterpart is the client half of Horizon's fork (its mod pass, its world warp, render.set-data,
 * play-sound, push-player, carry-player) and the parts of lib.rs that run in its frame.
 *
 * <p><b>Start and packets</b>: {@code OrbitalClient} (init: settings, the wheel's key, every tick, frame and HUD hook, in an order
 * that matters), {@code NetClient} (every packet the client takes), {@code ClientState} (the kept settings, config/orbital.txt),
 * {@code PackRules} (the server's pack rules), {@code OrbitalCtl} (tools/mcctl.py's control channel, off unless -Dorbital.ctl).
 *
 * <p><b>Strike drawing</b> (the look descriptor is {@code client.fx}): {@code StrikeShader} (the public face: live strikes, the
 * frame loop), {@code LiveStrike} (one strike: clock, table, its texture), {@code StrikePasses} (the pipelines, QUALITY FAST,
 * what is built), {@code StrikeDraw} (one strike's draw), {@code StrikeFrame} (the Frame block), {@code StrikeDepth} (the depth
 * and projection; the Distant Horizons and far-ground merges), {@code StrikePrime} (each pipeline drawn once ahead),
 * {@code BlockAtlas} (the game's block sprites in the tables of the passes that draw blocks), {@code DhDepth} (Distant Horizons'
 * depth), {@code ExactSampler}. Life of a pass: docs/round-2026-12-04-refactor/fx.md, section 2.
 *
 * <p><b>Building the programs</b>: {@code ShaderWarmup} (the background queue, FireHold.Built), {@code GlPrograms} (a program from
 * the disk cache, the builder, or the driver), {@code GlBuilder} and {@code ShaderProc} (the builder process), {@code BakeAhead}
 * (every laser baked to disk while idle), {@code LaserResidency} (what stays built), {@code SafeMode} (the session marker after a
 * crash in the driver), {@code GraphicsApi} (OpenGL or Vulkan), {@code GlDiag}.
 *
 * <p><b>The world warp's lasers</b> (the warp itself is {@code client.warp}): {@code FoldWarp} (the Fold's warp and hold by its
 * clock), {@code EqClient} (the Earthquake's frame: warp, hold, the walk on a plate, the trees' copy), {@code OrClient} (the Orrery's:
 * its islands rebuilt from the announcement and the server's facts, warp, hold, rider, boxes and rubble; its renderer {@code render.OrGpuRender};
 * the map is {@code dev.orbital.orrery}'s package-info).
 *
 * <p><b>The player</b>: {@code ClientFx} (camera shake and screen tints), {@code CarryClient} (the carries, in the player's own
 * travel; {@code CarryTrace} measures one), {@code FollowCam} (the follow camera round the Nuke's and the Payload's bomb),
 * {@code FramePace} (the frame time the block edits are paced by, single player).
 *
 * <p><b>The wheel and over the game</b> (the wheel itself is plain Java in {@code dev.orbital.uplink}; its client side is
 * {@code client.wheel}, with its screen {@code wheel/WheelScreen}): {@code StatusPanel} (the loaded laser's mark, the charge ring,
 * LOADING), {@code LodTip} (the view settings' line), {@code PcCheck} (this PC's test).
 *
 * <p><b>Measuring only</b> (off unless asked): {@code GpuFrames}, {@code GpuSpans}, {@code Prof}, {@code PassDump},
 * {@code MixinReport} (one WARN naming features whose mixins did not take).
 *
 * <p>Sub-packages: {@code fx} (the look descriptor, one entry a laser), {@code warp} (the world warp and terrain hold),
 * {@code wheel} (the wheel's screen, settings, script hooks, drawing, packets), {@code item} (the Orbital Override in the hand),
 * {@code debris} (instanced debris), {@code mixin} (the hooks in the game, Sodium and Iris), {@code platform} (the loader's road).
 *
 * <p><b>The mixins</b> ({@code mixin}, {@code mixin.warp}; orbitallaser.client.mixins.json, not required: dev.orbital.MixinAudit
 * watches each as it applies and MixinReport names in the log the features whose hooks did not take; a mixin package may hold
 * nothing but mixins, so this map is here, not in a package-info there): the strike passes in the frame (GameRendererMixin: the
 * level's projection, the camera shake, the passes under an Iris pack); building programs in the background, for ShaderWarmup
 * (GlPipelineRecompilerMixin, GlProgramInvoker, PipelineCacheAccessor, RenderSystemAccessor; GlTextureInvoker and
 * GlTextureViewInvoker hand DhDepth Distant Horizons' depth as a texture of the game's); the Orbital Override (ItemModelsAccessor,
 * ItemTintSourcesAccessor, ItemStackRenderStateAccessor, Override*Mixin); the carries (PlayerTravelMixin); the Plasma's
 * sounds kept in step with its picture (SoundManagerAccessor, SoundEngineAccessor, ChannelAccessor: fx/InStep); instanced
 * debris (DebrisSolidMixin); and in {@code mixin.warp} the world warp and terrain hold: the terrain shader source
 * (ShaderConfigsMixin), each layer's pipeline and numbers (ChunkSectionsDrawMixin, ChunkSectionsToRenderMixin), culling under a
 * warp (CameraMixin, OcclusionGraphMixin, OctreeBranchMixin, OctreeLeafMixin), the meshes the hold keeps (SectionHoldMixin,
 * SectionRenderDispatcherAccessor), the atlas's sprites (TextureAtlasAccessor), the Orrery's entities and block entities carried with their islands
 * (OrEntityDispatcherMixin, OrBlockEntityDispatcherMixin, OrEntityStateMixin, OrBlockEntityStateMixin, OrRendererInvoker, OrNameTagMixin), and Sodium's drawing, culling and uploads
 * (Sodium*Mixin, each {@code @Pseudo}). Never {@code @Redirect} a call Iris also redirects (AGENTS.md). Tests: MixinAuditTest,
 * MixinTargetsTest (src/clientTest), MixinPackageTest (src/test). NeoForge's LevelRendererEndMainMixin is in neoforge/.
 *
 * <p>Tests: src/clientTest (LooksTest, PassListsTest, BlockAtlasTest, FollowCamTest, InlineAllTest, the mixin audit), run by
 * {@code ./gradlew check}; mesaCheck links every program on Mesa as a Mac's GL 4.1; in the game, tools/ctest.sh and
 * tools/playtest.sh (docs/TESTING.md).
 */
package dev.orbital.client;
