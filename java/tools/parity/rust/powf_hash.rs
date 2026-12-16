// Horizon's f32::powf over the rubble's own bases and exponents: a hash of 200,000 results (the Java OrPow must give the same bits).
fn main() {
    let mut state: u32 = 12345;
    let mut next = || {
        state = state.wrapping_mul(1664525).wrapping_add(1013904223);
        (state >> 8) as f32 / 16_777_216.0
    };
    let ys = [1.3f32, 1.5, 2.2, 1.4];
    let mut h: u64 = 0xcbf29ce484222325;
    let mut first = Vec::new();
    for n in 0..200_000usize {
        let x = next() * 4.0;
        let y = ys[n % 4];
        let r = x.powf(y);
        for b in r.to_bits().to_le_bytes() {
            h = (h ^ u64::from(b)).wrapping_mul(0x100000001b3);
        }
        if n < 6 {
            first.push((x.to_bits(), y.to_bits(), r.to_bits()));
        }
    }
    println!("powf 200000 hash {:016x}", h);
    for (x, y, r) in first {
        println!("first {:08x} {:08x} {:08x}", x, y, r);
    }
}
