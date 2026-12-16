//! wgsl2glsl: one entry point of a WGSL file written out as desktop GLSL, with naga (the WGSL front end and GLSL back
//! end Horizon's own renderer uses). tools/build_shader.py and tools/build_warp.py run it once per program; what it
//! writes is naga's GLSL as it is, which the scripts then fit to Minecraft's shader conventions.
//!
//!     wgsl2glsl IN.wgsl OUT.glsl ENTRY [VERSION] [fragment|vertex]
//!
//! VERSION is the GLSL version, 330 by default (`310es` for OpenGL ES); the stage is the fragment stage unless told
//! otherwise. On success it prints one line about the program (its size, the textures and uniform blocks naga
//! named) and exits 0. A WGSL error is printed with its place in the source, as naga reports it, and exits 1; bad
//! arguments exit 2.

use naga::{back::glsl, valid::{Capabilities, ValidationFlags, Validator}};
use std::{path::Path, process::ExitCode};

struct Job {
    input: String,
    output: String,
    entry: String,
    version: glsl::Version,
    stage: naga::ShaderStage,
}

fn parse_args(args: &[String]) -> Result<Job, String> {
    if args.len() < 4 || args.len() > 6 {
        return Err("expected IN.wgsl OUT.glsl ENTRY [VERSION] [fragment|vertex]".into());
    }
    let version = match args.get(4).map(String::as_str) {
        None => glsl::Version::Desktop(330),
        Some(v) => match v.strip_suffix("es") {
            Some(n) => glsl::Version::new_gles(n.parse().map_err(|_| format!("not a GLSL version: {v}"))?),
            None => glsl::Version::Desktop(v.parse().map_err(|_| format!("not a GLSL version: {v}"))?),
        },
    };
    let stage = match args.get(5).map(String::as_str) {
        None | Some("fragment") => naga::ShaderStage::Fragment,
        Some("vertex") => naga::ShaderStage::Vertex,
        Some(s) => return Err(format!("unknown stage {s:?} (fragment or vertex)")),
    };
    Ok(Job { input: args[1].clone(), output: args[2].clone(), entry: args[3].clone(), version, stage })
}

fn convert(job: &Job) -> Result<String, String> {
    let source = std::fs::read_to_string(&job.input).map_err(|e| format!("{}: {e}", job.input))?;
    let module = naga::front::wgsl::parse_str(&source).map_err(|e| e.emit_to_string_with_path(&source, &job.input))?;
    let info = Validator::new(ValidationFlags::all(), Capabilities::all())
        .validate(&module)
        .map_err(|e| e.emit_to_string_with_path(&source, &job.input))?;
    if !module.entry_points.iter().any(|ep| ep.name == job.entry && ep.stage == job.stage) {
        let found: Vec<String> = module.entry_points.iter().map(|ep| format!("{} ({:?})", ep.name, ep.stage)).collect();
        return Err(format!("{}: no {:?} entry point `{}`; it has: {}", job.input, job.stage, job.entry, found.join(", ")));
    }
    let options = glsl::Options { version: job.version, ..glsl::Options::default() };
    let pipeline = glsl::PipelineOptions { shader_stage: job.stage, entry_point: job.entry.clone(), multiview: None };
    let mut text = String::new();
    let mut writer = glsl::Writer::new(&mut text, &module, &info, &options, &pipeline, naga::proc::BoundsCheckPolicies::default())
        .map_err(|e| format!("{}: GLSL writer: {e}", job.input))?;
    let reflection = writer.write().map_err(|e| format!("{}: GLSL writer: {e}", job.input))?;
    let mut textures: Vec<&String> = reflection.texture_mapping.keys().collect();
    textures.sort();
    let mut blocks: Vec<&String> = reflection.uniforms.values().collect();
    blocks.sort();
    println!("{} -> {} ({} bytes): textures {:?}, uniform blocks {:?}", job.entry,
        Path::new(&job.output).display(), text.len(), textures, blocks);
    Ok(text)
}

fn main() -> ExitCode {
    let argv: Vec<String> = std::env::args().collect();
    // (exit 2: the arguments; 1: the source or the writer)
    let outcome = parse_args(&argv).map_err(|why| (2, format!("wgsl2glsl: {why}"))).and_then(|job| {
        convert(&job)
            .and_then(|text| std::fs::write(&job.output, text).map_err(|why| format!("{}: {why}", job.output)))
            .map_err(|why| (1, why))
    });
    outcome.map_or_else(|(code, why)| { eprintln!("{why}"); ExitCode::from(code) }, |()| ExitCode::SUCCESS)
}
