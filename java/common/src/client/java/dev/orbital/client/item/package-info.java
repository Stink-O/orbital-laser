/**
 * The Orbital Override in the hand (the port's own: Horizon has no item model): the SPARK GAP, an item model type of the mod's own
 * whose parts get their own transform every frame, a motion state a holder stepped once a tick, its glow in the loaded laser's
 * colour, its sounds. (A second look, the REMOTE, was removed on 2026-12-06.)
 *
 * <ul>
 * <li>The spark gap: {@link dev.orbital.client.item.OverrideModel} (the parts drawn, models/item/override/*.json from
 * tools/item/override_fork.py), {@link dev.orbital.client.item.OverrideAnim} (one holder's springs), {@link dev.orbital.client.item.OverrideSwap}
 * (the re-arm as the loaded laser changes), {@link dev.orbital.client.item.OverrideFx} (the tick for every holder, the first-person
 * hand, the glow's tint source, the dust).</li>
 * <li>{@link dev.orbital.client.item.OverrideSounds}: its own sounds.</li>
 * </ul>
 *
 * <p>The hooks in the game are client.mixin's Override*Mixin, ItemModelsAccessor, ItemTintSourcesAccessor and
 * ItemStackRenderStateAccessor; the item itself is dev.orbital.DesignatorItem. Checks: {@code python3 tools/item/zfight_check.py}
 * must say "none" after any change to a part or a motion (keep its pose() and swap() in step with OverrideAnim and OverrideSwap);
 * OverrideSoundsTest; pictures with {@code tools/ctest.sh plasma items=1}.
 */
package dev.orbital.client.item;
