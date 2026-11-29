//! The laser wheel's helpers that lib.rs, the tests and the docs name: the flying speed's bar and field, the seed's
//! field, and the blast sounds. The wheel itself is the Uplink (`uplink/`).

/// The bar's top speed and the highest a typed one may be, in times vanilla's.
pub const BAR_MAX: f32 = 40.0;
pub const FLY_MAX: f32 = 1000.0;
/// Characters the speed's field holds, and the seed's (seeds run 1 to 997).
const FIELD_CHARS: usize = 6;
const SEED_CHARS: usize = 3;

/// The lasers with a choice of blast sound: (laser, its setting and command, its name in the replies).
pub const SOUND_LASERS: [(&str, &str, &str); 2] = [("payload", "payloadsound", "Payload"), ("nuke", "nukesound", "Nuke")];
/// Which of SOUND_LASERS laser `key` is, if it has a choice of blast.
pub fn sound_of(key: &str) -> Option<usize> {
    SOUND_LASERS.iter().position(|s| s.0 == key)
}
/// The blast sound's choices.
pub const SOUNDS: [&str; 2] = ["MAIN", "ALT"];

/// The speed `t` of the way along the bar gives: 1x to 40x in even ratios, so the low end has room, rounded to a half
/// under 10x and to whole ones over it.
pub fn bar_speed(t: f32) -> f32 {
    let m = BAR_MAX.powf(t.clamp(0.0, 1.0));
    if m < 10.0 { (m * 2.0).round() / 2.0 } else { m.round() }
}
/// How far along the bar speed `m` sits (a typed speed past its end at the end).
pub fn bar_place(m: f32) -> f32 {
    (m.max(1.0).ln() / BAR_MAX.ln()).min(1.0)
}
/// A typed speed: any number over 0 (an `x` after it is fine), up to 1000x.
pub fn parse_speed(s: &str) -> Option<f32> {
    let v: f32 = s.trim().trim_end_matches(['x', 'X']).parse().ok()?;
    (v.is_finite() && v > 0.0).then(|| v.min(FLY_MAX))
}
/// A speed as the wheel shows it: `12x`, `2.5x`, `0.25x`.
pub fn speed_label(m: f32) -> String {
    let s = format!("{m:.2}");
    format!("{}x", s.trim_end_matches('0').trim_end_matches('.'))
}
/// What typing adds to the seed's field: digits, up to its length.
pub fn type_seed(field: &mut String, text: &str) {
    for c in text.chars() {
        if c.is_ascii_digit() && field.len() < SEED_CHARS {
            field.push(c);
        }
    }
}
/// What typing adds to the speed's field: digits and a point, up to its length.
pub fn type_into(field: &mut String, text: &str) {
    for c in text.chars() {
        if (c.is_ascii_digit() || c == '.') && field.len() < FIELD_CHARS {
            field.push(c);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn flying_speed_and_seed_fields() {
        // 1x at the left end, 40x at the right, rising all the way, with room at the low end
        assert_eq!(bar_speed(-0.1), 1.0);
        assert_eq!(bar_speed(1.1), BAR_MAX);
        let speeds: Vec<f32> = (0..=100).map(|k| bar_speed(k as f32 / 100.0)).collect();
        assert!(speeds.windows(2).all(|w| w[1] >= w[0]));
        assert!(bar_speed(0.25) <= 3.0);
        for m in [1.0, 2.0, 5.0, 10.0, 20.0, 40.0] {
            assert_eq!(bar_speed(bar_place(m)), m);
        }
        assert_eq!(bar_place(500.0), 1.0);
        assert_eq!(parse_speed("12"), Some(12.0));
        assert_eq!(parse_speed("2.5x"), Some(2.5));
        assert_eq!(parse_speed(" 0.25 "), Some(0.25));
        assert_eq!(parse_speed("5000"), Some(FLY_MAX));
        for bad in ["", ".", "0", "-3", "abc", "NaN", "inf"] {
            assert_eq!(parse_speed(bad), None, "{bad}");
        }
        assert_eq!(speed_label(12.0), "12x");
        assert_eq!(speed_label(2.5), "2.5x");
        assert_eq!(speed_label(0.25), "0.25x");
        assert_eq!(speed_label(1000.0), "1000x");
        let mut field = String::new();
        type_into(&mut field, "1a2.5x");
        assert_eq!(field, "12.5");
        type_into(&mut field, "123456");
        assert_eq!(field.len(), FIELD_CHARS);
        let mut seed = String::new();
        type_seed(&mut seed, "4a.5678");
        assert_eq!(seed, "456");
        assert_eq!(sound_of("nuke"), Some(1));
        assert_eq!(sound_of("rod"), None);
    }
}
