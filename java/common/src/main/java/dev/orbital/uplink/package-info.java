/**
 * The laser wheel (the Uplink) and what shows over the game while playing: Horizon 0.5.19's `mod/src/uplink/` with `catalog.rs`,
 * `diagram.rs` and `wheel.rs`, ported whole as plain Java (no game classes: the unit tests run every frame of it). The wheel
 * makes a list of {@link dev.orbital.uplink.Shape}s each frame, in GUI pixels from the screen's middle; the client draws them
 * (client/wheel/UplinkPaint) and feeds it input (client/wheel/WheelScreen). The owner signed the wheel off: change its look only in the
 * Rust's terms, and run the tests.
 *
 * <h2>Where things are</h2>
 * <ul>
 * <li>State, motion and input (mod.rs): {@link dev.orbital.uplink.UplinkState}. Entry points the client calls:
 * {@code Uplink.open}, {@code frame} (a frame's motion and shapes), {@code click}, {@code scroll}, {@code keyTurn},
 * {@code enter}, {@code leave}, the [warn] card's {@code warnMove}/{@code warnPress}/{@code escape}. A click answers an
 * {@code Act} (what the client should change); {@code Hit} is what it landed on; {@code Row} a laser's own setting.
 * <li>Drawing (draw.rs): {@link dev.orbital.uplink.Uplink} draws the wheel itself (draw.rs's {@code paint}) and hands each panel
 * to its class: {@code LaserPlate} (the plate under the wheel), {@code HubBand} (the shown laser's settings in the hub),
 * {@code TargetView} (the hub's to-scale view of the land), {@code SettingsPage}, {@code WarnCard} (the port's own) and
 * {@code Controls} (the segmented choices, buttons and fields they share).
 * <li>The target view's shapes: {@link dev.orbital.uplink.Diagram} (diagram.rs: each laser's footprint, from
 * {@code assets/orbitallaser/uplink/footprints-measured.txt}), projected by {@link dev.orbital.uplink.Proj}.
 * <li>Each laser's plate facts and class: {@link dev.orbital.uplink.Catalog} (catalog.rs, held to the Rust's table).
 * <li>Each laser's wheel facts (its own rows, blast sound, reference frame time, half stage, bent land):
 * {@link dev.orbital.uplink.LaserUi}, one line a laser. The port's own.
 * <li>Where each blade's icon and name sit: {@link dev.orbital.uplink.BladeLayout} (the port's own since 2026-12-12: one block
 * centred on the blade's centroid along its bisector, every class's blades at one size, on whole screen pixels; Horizon's
 * {@code Geo.place} only for the goldens, {@code Uplink.HORIZON_BLADES}).
 * <li>Measures, fonts, label placement: {@link dev.orbital.uplink.Geo} (geo.rs); the pen that turns parts into shapes:
 * {@link dev.orbital.uplink.Pen}; the shapes: {@link dev.orbital.uplink.Shape}.
 * <li>Over the game (the loaded laser's mark, the charge ring, the countdown, LOADING): {@link dev.orbital.uplink.Overlay}
 * (overlay.rs), driven by client/StatusPanel.
 * <li>The flying speed's bar and field, the seed's field, the rows' choice names: {@link dev.orbital.uplink.Wheel} (wheel.rs).
 * <li>The settings the wheel shows, as the client holds them: {@link dev.orbital.uplink.Ctx} (mod.rs's {@code Ctx}).
 * <li>The port's own: this PC's fit and the plate's notes ({@link dev.orbital.uplink.PcFit}), the warning card's words
 * ({@link dev.orbital.uplink.Warn}).
 * </ul>
 *
 * <h2>Adding a laser to the wheel</h2>
 * A line in {@code LaserUi.ALL} (its rows and reference frame time), a line in {@code Catalog.entry} and {@code Catalog.marks}
 * (its class and plate), its footprint ({@code tools/uplink/footprint/regen.sh}), its plate picture
 * ({@code textures/gui/uplink/KEY.png}, 384 x 216) and blade icon ({@code textures/item/KEY_icon.png}). {@code LaserUiTest}
 * fails while any is missing.
 *
 * <h2>Tests</h2>
 * {@code UplinkGoldenTest} (every shape of 80 frames (the 26-laser wheel) and 21 overlay frames against Horizon's own output,
 * {@code test/resources/uplink/}, tools/uplink/README.md), {@code UplinkLayoutTest} (every label at every GUI size, the port's
 * settings page, warning card and plate notes; {@code everyBladeKeepsTheRule}: BladeLayout's rule at 1280 x 720 to 3840 x 2160,
 * GUI scales 1 to 4), {@code UplinkShotTest} (run by hand: the wheel drawn offscreen with the game's own font and icons, every
 * class at those screens, and a table of every blade's placement; its class says how), {@code GeoTest} (placement against the Rust's), {@code CatalogTest},
 * {@code OverlayTest}, {@code OverlayKeyHintTest}, {@code PcFitTest}, {@code FootprintMeasuredTest},
 * {@code LaserUiTest}; {@code Kit} is their harness (a stand-in font six font pixels a character, as the Rust's tests).
 */
package dev.orbital.uplink;
