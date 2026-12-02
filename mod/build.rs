//! Builds every post pass ahead of time (src/passbuild.rs) into OUT_DIR, and `passes.rs` there naming them, for lib.rs
//! to `include!`: the game is handed a ready-made `&'static str`, so switching QUALITY costs the mod nothing.
#[path = "src/passbuild.rs"]
mod passbuild;
#[path = "src/strike/we_path.rs"]
mod we_path;

use std::fmt::Write as _;
use std::path::PathBuf;

fn main() {
    let root = PathBuf::from(std::env::var("CARGO_MANIFEST_DIR").unwrap());
    let out = PathBuf::from(std::env::var("OUT_DIR").unwrap());
    let shaders = root.join("shaders");
    println!("cargo:rerun-if-changed=src/passbuild.rs");
    println!("cargo:rerun-if-changed=src/strike/we_path.rs");
    println!("cargo:rerun-if-changed=shaders");
    let read = |name: &str| {
        let p = shaders.join(name);
        println!("cargo:rerun-if-changed={}", p.display());
        std::fs::read_to_string(&p).unwrap_or_else(|e| panic!("{}: {e}", p.display()))
    };
    let shader = read("strike.wgsl");
    let mut rs = String::new();
    let write = |name: String, text: String| -> String {
        let p = out.join(&name);
        std::fs::write(&p, text).unwrap();
        format!("include_str!({:?})", p.display().to_string())
    };
    // 0 the other lasers' (strike.wgsl itself), then the downfall's, the planet killer's, the crystal bloom's, the
    // sinkhole's
    let mut others = vec![format!("include_str!({:?})", shaders.join("strike.wgsl").display().to_string())];
    for own in ["downfall", "planetkiller", "crystalbloom", "sinkhole"] {
        others.push(write(format!("pass_{own}.wgsl"), passbuild::own_pass(&shader, &read(&format!("{own}.wgsl")))));
    }
    writeln!(rs, "/// The other lasers' pass, then the downfall's, the planet killer's, the crystal bloom's and the sinkhole's.").unwrap();
    writeln!(rs, "const PASS_OWN: [&str; 5] = [{}];", others.join(", ")).unwrap();
    let payload = read("payload.wgsl");
    let p: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_payload_{f}.wgsl"), passbuild::split_pass(&shader, &payload, f))).collect();
    writeln!(rs, "/// The Payload's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_PAYLOAD: [&str; 2] = [{}];", p.join(", ")).unwrap();
    let nuke = read("nuke.wgsl");
    let n: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_nuke_{f}.wgsl"), passbuild::split_pass(&shader, &nuke, f))).collect();
    writeln!(rs, "/// The Nuke's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_NUKE: [&str; 2] = [{}];", n.join(", ")).unwrap();
    let rod = read("rod.wgsl");
    let r: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_rod_{f}.wgsl"), passbuild::split_pass(&shader, &rod, f))).collect();
    writeln!(rs, "/// The Rod from God's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_ROD: [&str; 2] = [{}];", r.join(", ")).unwrap();
    let sc = read("supercell.wgsl");
    let c: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_supercell_{f}.wgsl"), passbuild::split_pass(&shader, &sc, f))).collect();
    writeln!(rs, "/// The Supercell's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_SUPERCELL: [&str; 2] = [{}];", c.join(", ")).unwrap();
    let hu = read("hurricane.wgsl");
    let h: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_hurricane_{f}.wgsl"), passbuild::split_pass(&shader, &hu, f))).collect();
    writeln!(rs, "/// The Hurricane's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_HURRICANE: [&str; 2] = [{}];", h.join(", ")).unwrap();
    let vc = read("volcano.wgsl") + &read("volcano_mount.wgsl");
    let v: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_volcano_{f}.wgsl"), passbuild::split_pass(&shader, &vc, f))).collect();
    writeln!(rs, "/// The Supervolcano's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_VOLCANO: [&str; 2] = [{}];", v.join(", ")).unwrap();
    let ts = read("tsunami.wgsl");
    let t: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_tsunami_{f}.wgsl"), passbuild::split_pass(&shader, &ts, f))).collect();
    writeln!(rs, "/// The Tsunami's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_TSUNAMI: [&str; 2] = [{}];", t.join(", ")).unwrap();
    let cl = read("colossi.wgsl");
    let c: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_colossi_{f}.wgsl"), passbuild::split_pass(&shader, &cl, f))).collect();
    writeln!(rs, "/// The Colossi's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_COLOSSI: [&str; 2] = [{}];", c.join(", ")).unwrap();
    let sb = read("skybreak.wgsl");
    let k: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_skybreak_{f}.wgsl"), passbuild::split_pass(&shader, &sb, f))).collect();
    writeln!(rs, "/// The Sky Breaks' at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_SKYBREAK: [&str; 2] = [{}];", k.join(", ")).unwrap();
    let cp = read("carpetbomb.wgsl");
    let c: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_carpet_{f}.wgsl"), passbuild::split_pass(&shader, &cp, f))).collect();
    writeln!(rs, "/// The Carpet Bomb's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_CARPET: [&str; 2] = [{}];", c.join(", ")).unwrap();
    // (its own file up to `[cv stages]`, then its sky side, its ground side, then the rest of its own: the stages)
    let cv_own = read("convergence.wgsl");
    let at = cv_own.find("// ==== [cv stages]").expect("convergence.wgsl's [cv stages]");
    let cv = cv_own[..at].to_string() + &read("convergence_sky.wgsl") + &read("convergence_ground.wgsl") + &read("convergence_cracks.wgsl") + &cv_own[at..];
    let c: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_convergence_{f}.wgsl"), passbuild::split_pass(&shader, &cv, f))).collect();
    writeln!(rs, "/// The Convergence's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_CONVERGENCE: [&str; 2] = [{}];", c.join(", ")).unwrap();
    let ss = read("sixstars.wgsl");
    let s6: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_sixstars_{f}.wgsl"), passbuild::split_pass(&shader, &ss, f))).collect();
    writeln!(rs, "/// The Six Stars' at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_SIXSTARS: [&str; 2] = [{}];", s6.join(", ")).unwrap();
    // the World Eater's: its path (its constants spliced in from strike/we_path.rs), its body, its own; and its world warp
    // (what of the path is marked `[warp too]`, then worldeater_warp.wgsl)
    let we_path_src = we_path::we_splice_consts(&read("worldeater_path.wgsl"));
    // (the fx's stand-in mound is for the preview, which has no world warp: in the game the warp lifts the land itself)
    let we_own = read("worldeater.wgsl");
    const STANDIN: &str = "const WE_STANDIN_MOUND: bool = true;";
    if !we_own.contains(STANDIN) {
        println!("cargo:warning=worldeater.wgsl has no `{STANDIN}` line to turn off for the game");
    }
    let we = we_path_src.clone() + &read("worldeater_body.wgsl") + &we_own.replace(STANDIN, "const WE_STANDIN_MOUND: bool = false;");
    let w: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_worldeater_{f}.wgsl"), passbuild::split_pass(&shader, &we, f))).collect();
    writeln!(rs, "/// The World Eater's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_WORLDEATER: [&str; 2] = [{}];", w.join(", ")).unwrap();
    let warp = write("we_warp.wgsl".into(), passbuild::marked(&we_path_src, "warp too") + &read("worldeater_warp.wgsl"));
    writeln!(rs, "/// The World Eater's world warp (the wormsign and the dome).").unwrap();
    writeln!(rs, "const PASS_WE_WARP: &str = {warp};").unwrap();
    // the Earthquake's: its plates (earthquake_plates.wgsl, shared with its world warp) before its own; and the warp
    let eq_plates = read("earthquake_plates.wgsl");
    // (its own file up to `[eq stages]`, its dust, then its stages)
    let eq_own = read("earthquake.wgsl");
    let at = eq_own.find("// ==== [eq stages]").expect("earthquake.wgsl's [eq stages]");
    let eq = eq_plates.clone() + &eq_own[..at] + &read("earthquake_dust.wgsl") + &eq_own[at..];
    let e: Vec<String> = [false, true].iter().map(|&f| write(format!("pass_earthquake_{f}.wgsl"), passbuild::split_pass(&shader, &eq, f))).collect();
    writeln!(rs, "/// The Earthquake's at QUALITY FULL and FAST.").unwrap();
    writeln!(rs, "const PASS_EARTHQUAKE: [&str; 2] = [{}];", e.join(", ")).unwrap();
    let eq_warp = write("eq_warp.wgsl".into(), eq_plates + &read("earthquake_warp.wgsl"));
    writeln!(rs, "/// The Earthquake's world warp (the plates moved, the faults' faces painted).").unwrap();
    writeln!(rs, "const PASS_EQ_WARP: &str = {eq_warp};").unwrap();
    let fold = write("pass_fold.wgsl".into(), passbuild::own_pass(&shader, &(passbuild::warp_shared(&read("fold_warp.wgsl")) + &read("fold.wgsl"))));
    writeln!(rs, "/// The Fold's (no half-size stage: its cost is the warp, drawn whole).").unwrap();
    writeln!(rs, "const PASS_FOLD: &str = {fold};").unwrap();
    // (its own file up to [ul stages], its void, its falling land, then its stages)
    let ul_own = read("unloading.wgsl");
    let at = ul_own.find("// ==== [ul stages]").expect("unloading.wgsl's [ul stages]");
    let ul_all = ul_own[..at].to_string() + &read("unloading_void.wgsl") + &read("unloading_fall.wgsl") + &ul_own[at..];
    let ul = write("pass_unloading.wgsl".into(), passbuild::own_pass(&shader, &ul_all));
    writeln!(rs, "/// The Unloading's (no half-size stage).").unwrap();
    writeln!(rs, "const PASS_UNLOADING: &str = {ul};").unwrap();
    std::fs::write(out.join("passes.rs"), rs).unwrap();
}
