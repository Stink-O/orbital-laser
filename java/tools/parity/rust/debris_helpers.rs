#![allow(dead_code)]
fn pcg(x: u32) -> u32 {
    let s = x.wrapping_mul(747_796_405).wrapping_add(2_891_336_453);
    let w = ((s >> ((s >> 28) + 4)) ^ s).wrapping_mul(277_803_737);
    (w >> 22) ^ w
}
pub fn or_h(seed: u32, x: i32, z: i32, k: u32) -> f32 {
    (pcg((x as u32) ^ pcg((z as u32) ^ pcg(seed ^ k.wrapping_mul(0x9E37_79B9)))) >> 8) as f32 * (1.0 / 16_777_216.0)
}
pub const PALETTE: [(&str, u32); 21] = [
    ("minecraft:dirt", 0),
    ("minecraft:stone", 0),
    ("minecraft:grass_block", 0x91BD59),
    ("minecraft:cobblestone", 0),
    ("minecraft:coarse_dirt", 0),
    ("minecraft:deepslate", 0),
    ("minecraft:magma_block", 0),
    ("minecraft:blackstone", 0),
    ("minecraft:oak_leaves", 0x77AB2F),
    ("minecraft:oak_log", 0),
    ("minecraft:water", 0x3F76E4),
    ("minecraft:sand", 0),
    ("minecraft:sandstone", 0),
    ("minecraft:snow_block", 0),
    ("minecraft:gravel", 0),
    ("minecraft:andesite", 0),
    ("minecraft:terracotta", 0),
    ("minecraft:spruce_log", 0),
    ("minecraft:spruce_leaves", 0x619961),
    ("minecraft:birch_log", 0),
    ("minecraft:birch_leaves", 0x80A755),
];
const DIRT: u32 = 0;
const STONE: u32 = 1;
const GRASS: u32 = 2;
const COBBLE: u32 = 3;
const COARSE: u32 = 4;
const SLATE: u32 = 5;
const MAGMA: u32 = 6;
const BLACK: u32 = 7;
const LEAVES: u32 = 8;
const LOG: u32 = 9;
pub const WATER: u32 = 10;
const SAND: u32 = 11;
const SANDSTONE: u32 = 12;
const SNOW: u32 = 13;
const GRAVEL: u32 = 14;
const ANDESITE: u32 = 15;
const TERRACOTTA: u32 = 16;
const SPRUCE_LOG: u32 = 17;
const SPRUCE_LEAVES: u32 = 18;
const BIRCH_LOG: u32 = 19;
const BIRCH_LEAVES: u32 = 20;

/// What a block of the standing land is: nothing, ground, a tree's leaves or wood, water, something growing.
pub const K_AIR: u8 = 0;
pub const K_GROUND: u8 = 1;
pub const K_LEAF: u8 = 2;
pub const K_LOG: u8 = 3;
pub const K_WATER: u8 = 4;
const K_PLANT: u8 = 5;
/// What the ground is made of.
pub const SOIL: u8 = 0;
const SANDY: u8 = 1;
const ROCKY: u8 = 2;
const SNOWY: u8 = 3;
/// The pit's floor.
pub const ROCK: u8 = 4;
const CLAY: u8 = 5;

/// A block name's kind and, for ground what it is made of, for a tree which wood (0 oak and the rest, 1 spruce,
/// 2 birch).
pub fn kind_of(name: &str) -> (u8, u8) {
    let n = name.strip_prefix("minecraft:").unwrap_or(name);
    let n = n.split('[').next().unwrap_or(n);
    let wood = if n.starts_with("spruce") { 1 } else if n.starts_with("birch") { 2 } else { 0 };
    if matches!(n, "air" | "cave_air" | "void_air") {
        (K_AIR, 0)
    } else if n.ends_with("_leaves") {
        (K_LEAF, wood)
    } else if n.ends_with("_log") || n.ends_with("_wood") || n.ends_with("_stem") || n.ends_with("_hyphae") {
        (K_LOG, wood)
    } else if matches!(n, "water" | "seagrass" | "tall_seagrass" | "kelp" | "kelp_plant" | "bubble_column") {
        (K_WATER, 0)
    } else if matches!(n, "short_grass" | "tall_grass" | "short_dry_grass" | "tall_dry_grass" | "fern" | "large_fern" | "bush" | "firefly_bush" | "dead_bush" | "snow" | "vine" | "bamboo" | "sugar_cane" | "cactus" | "lily_pad" | "leaf_litter" | "pink_petals" | "wildflowers" | "sweet_berry_bush" | "dandelion" | "poppy" | "blue_orchid" | "allium" | "azure_bluet" | "oxeye_daisy" | "cornflower" | "lily_of_the_valley" | "sunflower" | "lilac" | "rose_bush" | "peony" | "red_mushroom" | "brown_mushroom")
        || n.ends_with("_tulip")
        || n.ends_with("_sapling")
    {
        (K_PLANT, 0)
    } else if n.contains("terracotta") || n.starts_with("red_sand") {
        (K_GROUND, CLAY)
    } else if n.contains("sand") {
        (K_GROUND, SANDY)
    } else if n.contains("snow") || n.contains("ice") {
        (K_GROUND, SNOWY)
    } else if matches!(n, "grass_block" | "dirt" | "coarse_dirt" | "rooted_dirt" | "podzol" | "mud" | "farmland" | "dirt_path" | "moss_block" | "pale_moss_block" | "mycelium" | "clay") {
        (K_GROUND, SOIL)
    } else {
        (K_GROUND, ROCKY)
    }
}

/// A piece of ground of this kind, thrown.
pub fn mat_block(mat: u8, d: &mut Dice) -> u32 {
    let n = (d.f() * 10.0) as u32;
    match mat {
        SANDY => if n < 7 { SAND } else { SANDSTONE },
        ROCKY => [STONE, STONE, STONE, STONE, COBBLE, COBBLE, ANDESITE, ANDESITE, GRAVEL, GRAVEL][n.min(9) as usize],
        SNOWY => if n < 6 { SNOW } else if n < 8 { STONE } else { DIRT },
        ROCK => [SLATE, SLATE, SLATE, STONE, STONE, COBBLE, GRAVEL, GRAVEL, BLACK, DIRT][n.min(9) as usize],
        CLAY => if n < 7 { TERRACOTTA } else { SAND },
        _ => [DIRT, DIRT, DIRT, DIRT, GRASS, GRASS, GRASS, COARSE, STONE, COBBLE][n.min(9) as usize],
    }
}

/// A tree's wood or leaves, thrown.
pub fn wood_block(wood: u8, leaf: bool) -> u32 {
    match (wood, leaf) {
        (1, false) => SPRUCE_LOG,
        (1, true) => SPRUCE_LEAVES,
        (2, false) => BIRCH_LOG,
        (2, true) => BIRCH_LEAVES,
        (_, false) => LOG,
        (_, true) => LEAVES,
    }
}

/// A block broken off an island, thrown as itself or the nearest the set has.
pub fn block_of(name: &str) -> u32 {
    let (kind, what) = kind_of(name);
    let n = name.strip_prefix("minecraft:").unwrap_or(name);
    match kind {
        K_LEAF => wood_block(what, true),
        K_LOG => wood_block(what, false),
        K_WATER => WATER,
        _ if n.starts_with("grass_block") => GRASS,
        _ if n == "coarse_dirt" => COARSE,
        _ if n.contains("deepslate") || n.starts_with("tuff") => SLATE,
        _ if n.starts_with("cobblestone") => COBBLE,
        _ if n == "gravel" => GRAVEL,
        _ if n == "andesite" => ANDESITE,
        _ if n.starts_with("sandstone") => SANDSTONE,
        _ if what == SANDY && kind == K_GROUND => SAND,
        _ if what == SNOWY && kind == K_GROUND => SNOW,
        _ if what == CLAY && kind == K_GROUND => TERRACOTTA,
        _ if what == SOIL && kind == K_GROUND => DIRT,
        _ if kind == K_PLANT => LEAVES,
        _ => STONE,
    }
}

/// The broken ground left where something ploughed: `n` 0 to 1 picks among them, `deep` how far under the old ground.
pub fn skin_block(mat: u8, n: f32, deep: i32) -> &'static str {
    let k = (n * 8.0).clamp(0.0, 7.0) as usize;
    match mat {
        SANDY => ["minecraft:sand", "minecraft:sand", "minecraft:sand", "minecraft:sandstone", "minecraft:sandstone", "minecraft:smooth_sandstone", "minecraft:sand", "minecraft:sandstone"][k],
        ROCKY => ["minecraft:cobblestone", "minecraft:stone", "minecraft:stone", "minecraft:gravel", "minecraft:andesite", "minecraft:cobblestone", "minecraft:tuff", "minecraft:andesite"][k],
        SNOWY if deep < 3 => ["minecraft:snow_block", "minecraft:snow_block", "minecraft:snow_block", "minecraft:coarse_dirt", "minecraft:snow_block", "minecraft:stone", "minecraft:gravel", "minecraft:snow_block"][k],
        ROCK => ["minecraft:cobbled_deepslate", "minecraft:tuff", "minecraft:gravel", "minecraft:cobbled_deepslate", "minecraft:stone", "minecraft:blackstone", "minecraft:tuff", "minecraft:cobblestone"][k],
        CLAY => ["minecraft:terracotta", "minecraft:terracotta", "minecraft:orange_terracotta", "minecraft:red_sand", "minecraft:terracotta", "minecraft:brown_terracotta", "minecraft:red_sand", "minecraft:terracotta"][k],
        _ if deep < 4 => ["minecraft:coarse_dirt", "minecraft:coarse_dirt", "minecraft:dirt", "minecraft:dirt", "minecraft:rooted_dirt", "minecraft:gravel", "minecraft:coarse_dirt", "minecraft:dirt"][k],
        _ => ["minecraft:stone", "minecraft:coarse_dirt", "minecraft:gravel", "minecraft:cobblestone", "minecraft:stone", "minecraft:andesite", "minecraft:dirt", "minecraft:tuff"][k],
    }
}

/// Floats a piece (the fork's layout): start, born, velocity, gravity, size, spin, block, rest height, life, drag.
pub const STRIDE: usize = 14;

pub struct Dice {
    seed: u32,
    n: i32,
}
impl Dice {
    pub fn new(seed: u32) -> Self {
        Dice { seed, n: 0 }
    }
    pub fn f(&mut self) -> f32 {
        self.n += 1;
        or_h(self.seed, self.n, 11, 77)
    }
    pub fn range(&mut self, a: f32, b: f32) -> f32 {
        a + (b - a) * self.f()
    }
}


const NAMES: &[&str] = &[
 "air","cave_air","void_air","minecraft:air","oak_leaves","spruce_leaves","birch_leaves","minecraft:jungle_leaves","azalea_leaves","cherry_leaves","mangrove_leaves",
 "oak_log","spruce_log","birch_log","stripped_oak_log","stripped_spruce_wood","birch_wood","acacia_wood","crimson_stem","warped_hyphae","dark_oak_log[axis=y]","spruce_planks","oak_planks","mushroom_stem",
 "water","seagrass","tall_seagrass","kelp","kelp_plant","bubble_column","minecraft:water[level=0]","lava","ice","packed_ice","blue_ice","snow","snow_block","powder_snow",
 "short_grass","tall_grass","short_dry_grass","tall_dry_grass","fern","large_fern","bush","firefly_bush","dead_bush","vine","bamboo","sugar_cane","cactus","lily_pad","leaf_litter","pink_petals","wildflowers","sweet_berry_bush",
 "dandelion","poppy","blue_orchid","allium","azure_bluet","oxeye_daisy","cornflower","lily_of_the_valley","sunflower","lilac","rose_bush","peony","red_mushroom","brown_mushroom","red_tulip","white_tulip","oak_sapling","birch_sapling","spruce_sapling","cherry_sapling",
 "terracotta","red_terracotta","orange_terracotta","white_terracotta","glazed_terracotta","red_sand","red_sandstone","sand","sandstone","smooth_sandstone","cut_sandstone","chiseled_sandstone","suspicious_sand","soul_sand","sandstone_stairs","red_sandstone_wall",
 "snow_layer","snowy_x","glacier_ice","iced","spice",
 "grass_block","grass_block[snowy=true]","dirt","coarse_dirt","rooted_dirt","podzol","mud","farmland","dirt_path","moss_block","pale_moss_block","mycelium","clay","mud_bricks","moss_carpet","muddy_mangrove_roots",
 "stone","cobblestone","mossy_cobblestone","cobblestone_slab","andesite","polished_andesite","diorite","granite","gravel","deepslate","cobbled_deepslate","deepslate_bricks","tuff","tuff_bricks","blackstone","basalt","magma_block","bedrock","obsidian","netherrack","end_stone","stone_bricks","calcite","dripstone_block","amethyst_block","iron_ore","coal_ore","copper_ore","lapis_ore","gold_block",
 "prismarine","sea_lantern","glass","cobweb","spawner","bookshelf","chest","oak_fence","torch","rail","stone_button","oak_slab"
];
fn main() {
    for n in NAMES {
        let (k, w) = kind_of(n);
        println!("kind {} {} {}", n, k, w);
        println!("block {} {}", n, block_of(n));
    }
    for wood in 0..3u8 {
        for leaf in [false, true] {
            println!("wood {} {} {}", wood, leaf as u8, wood_block(wood, leaf));
        }
    }
    let ns = [-0.5f32, 0.0, 0.1, 0.1249, 0.125, 0.3, 0.5, 0.75, 0.875, 0.9999, 1.0, 1.2];
    for mat in 0..6u8 {
        for deep in [-1, 0, 2, 3, 4, 9] {
            for n in ns {
                println!("skin {} {} {:08x} {}", mat, deep, n.to_bits(), skin_block(mat, n, deep));
            }
        }
    }
    for seed in [0u32, 1, 37, 911, 0xdead_beef] {
        let mut d = Dice::new(seed);
        let mut line = format!("dice {}", seed);
        for _ in 0..12 {
            line += &format!(" {:08x}", d.f().to_bits());
        }
        println!("{}", line);
        let mut d = Dice::new(seed);
        line = format!("range {}", seed);
        for _ in 0..6 {
            line += &format!(" {:08x}", d.range(-3.0, 7.5).to_bits());
        }
        println!("{}", line);
        for mat in 0..6u8 {
            let mut d = Dice::new(seed);
            let mut line = format!("mat {} {}", seed, mat);
            for _ in 0..60 {
                line += &format!(" {}", mat_block(mat, &mut d));
            }
            println!("{}", line);
        }
    }
}
