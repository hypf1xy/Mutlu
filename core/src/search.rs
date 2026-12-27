use nucleo_matcher::pattern::{CaseMatching, Normalization, Pattern};
use nucleo_matcher::{Config, Matcher, Utf32Str};

use crate::catalog::display_label;
use crate::model::{CalcResult, LauncherState, SearchHit, SearchMatchKind, SearchResponse};
use crate::ranking;

const MAX_QUERY_CHARS: usize = 128;
const MAX_CALC_DEPTH: usize = 32;

/// Türkçe karakter ve aksan katlama: `İ/ı/I/i -> i`, `ş/ğ/ü/ö/ç -> s/g/u/o/c`, `U+0307` atılır.
pub fn fold_turkish(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for ch in input.chars() {
        match ch {
            'İ' | 'I' | 'ı' | 'i' => out.push('i'),
            '\u{0307}' => {} // ayrışık nokta (I + U+0307)
            'Ş' | 'ş' => out.push('s'),
            'Ğ' | 'ğ' => out.push('g'),
            'Ü' | 'ü' => out.push('u'),
            'Ö' | 'ö' => out.push('o'),
            'Ç' | 'ç' => out.push('c'),
            _ => {
                for lower in ch.to_lowercase() {
                    out.push(lower);
                }
            }
        }
    }
    out
}

/// Kelime başlangıçları ve CamelCase geçişlerinden kısaltma çıkarır (`Hesap Makinesi -> hm`, `YouTube -> yt`).
fn fold_turkish_char_into(ch: char, out: &mut String) {
    match ch {
        'İ' | 'I' | 'ı' | 'i' => out.push('i'),
        '\u{0307}' => {}
        'Ş' | 'ş' => out.push('s'),
        'Ğ' | 'ğ' => out.push('g'),
        'Ü' | 'ü' => out.push('u'),
        'Ö' | 'ö' => out.push('o'),
        'Ç' | 'ç' => out.push('c'),
        _ => {
            for lower in ch.to_lowercase() {
                out.push(lower);
            }
        }
    }
}

fn build_acronym(label: &str) -> String {
    let mut out = String::with_capacity(8);
    let mut prev_is_sep = true;
    let mut prev_is_lower = false;
    for ch in label.chars() {
        if !ch.is_alphanumeric() {
            prev_is_sep = true;
            prev_is_lower = false;
            continue;
        }
        let is_upper = ch.is_uppercase();
        if prev_is_sep || (is_upper && prev_is_lower) {
            fold_turkish_char_into(ch, &mut out);
        }
        prev_is_sep = false;
        prev_is_lower = ch.is_lowercase();
    }
    out
}

struct IndexedApp {
    key: crate::model::AppKey,
    folded_label: String,
    folded_pkg: String,
    acronym: String,
    label_chars: Vec<char>,
    word_chars: Vec<Vec<char>>,
}

/// Katalog degisince bir kez olusturulan onbellekli Turkce arama indeksi.
pub struct SearchIndex {
    entries: Vec<IndexedApp>,
}

impl SearchIndex {
    pub fn build(state: &LauncherState) -> Self {
        let mut entries = Vec::with_capacity(state.apps.len());
        for app in &state.apps {
            if app.is_hidden {
                continue;
            }
            let label = display_label(app);
            let folded_label = fold_turkish(label);
            let label_chars: Vec<char> = folded_label
                .chars()
                .filter(|c| !c.is_whitespace())
                .collect();
            let word_chars: Vec<Vec<char>> = folded_label
                .split(|c: char| !c.is_alphanumeric())
                .filter(|w| w.chars().count() >= 4)
                .map(|w| w.chars().collect())
                .collect();
            entries.push(IndexedApp {
                key: app.key.clone(),
                folded_label,
                folded_pkg: fold_turkish(&app.key.package_name),
                acronym: build_acronym(label),
                label_chars,
                word_chars,
            });
        }
        Self { entries }
    }
}

#[optimize(speed)]
pub fn search_apps_indexed(
    state: &LauncherState,
    index: &SearchIndex,
    query: &str,
    now_ms: u64,
    limit: usize,
) -> SearchResponse {
    let trimmed: String = query.trim().chars().take(MAX_QUERY_CHARS).collect();
    let calc = eval_calc(&trimmed);
    if trimmed.is_empty() || limit == 0 {
        return SearchResponse {
            hits: Vec::new(),
            calc,
        };
    }

    let folded_query = fold_turkish(&trimmed);
    let compact_query: String = folded_query
        .chars()
        .filter(|c| !c.is_whitespace())
        .collect();
    let usage_scores = ranking::score_map(&state.usage, now_ms);

    let mut matcher = Matcher::new(Config::DEFAULT);
    let pattern = Pattern::parse(&folded_query, CaseMatching::Ignore, Normalization::Never);
    let compact_chars: Vec<char> = compact_query.chars().collect();
    let max_typo_dist = match compact_chars.len() {
        0..=3 => 0,
        4..=6 => 1,
        _ => 2,
    };
    let mut utf32_buf = Vec::new();
    let mut hits = Vec::new();

    for entry in &index.entries {
        let frecency = usage_scores.get(&entry.key).copied().unwrap_or(0.0);
        let frecency_bonus = (frecency.min(20.0) * 12.0) as u32;

        let candidate = if entry.folded_label == folded_query {
            Some((10_000_u32, SearchMatchKind::ExactOrPrefix))
        } else if entry.folded_label.starts_with(&folded_query) {
            Some((
                8_500_u32.saturating_sub(entry.folded_label.len().min(500) as u32),
                SearchMatchKind::ExactOrPrefix,
            ))
        } else if !compact_query.is_empty()
            && compact_query.len() >= 2
            && entry.acronym.starts_with(&compact_query)
        {
            Some((
                6_500_u32.saturating_sub(entry.acronym.len().min(200) as u32),
                SearchMatchKind::Acronym,
            ))
        } else {
            utf32_buf.clear();
            let label_score = pattern.score(
                Utf32Str::new(&entry.folded_label, &mut utf32_buf),
                &mut matcher,
            );
            if let Some(s) = label_score {
                let kind = if entry.folded_label.contains(&folded_query) {
                    SearchMatchKind::ExactOrPrefix
                } else {
                    SearchMatchKind::FuzzyLabel
                };
                Some((3_000_u32.saturating_add(s), kind))
            } else {
                utf32_buf.clear();
                let pkg_hit = pattern
                    .score(
                        Utf32Str::new(&entry.folded_pkg, &mut utf32_buf),
                        &mut matcher,
                    )
                    .map(|s| (1_500_u32.saturating_add(s), SearchMatchKind::Package));
                if pkg_hit.is_some() || max_typo_dist == 0 {
                    pkg_hit
                } else {
                    let mut best = crate::settings_search::damerau_levenshtein_bounded(
                        &compact_chars,
                        &entry.label_chars,
                        max_typo_dist,
                    );
                    for word in &entry.word_chars {
                        if let Some(d) = crate::settings_search::damerau_levenshtein_bounded(
                            &compact_chars,
                            word,
                            max_typo_dist,
                        ) {
                            best = Some(best.map_or(d, |prev| prev.min(d)));
                        }
                    }
                    best.map(|d| {
                        let penalty = (d as u32).saturating_mul(300);
                        (
                            2_600_u32.saturating_sub(penalty),
                            SearchMatchKind::FuzzyLabel,
                        )
                    })
                }
            }
        };

        if let Some((base, match_kind)) = candidate {
            hits.push(SearchHit {
                key: entry.key.clone(),
                score: base.saturating_add(frecency_bonus),
                match_kind,
            });
        }
    }

    hits.sort_by_key(|a| std::cmp::Reverse(a.score));
    hits.truncate(limit);
    SearchResponse { hits, calc }
}

pub fn search_apps(
    state: &LauncherState,
    query: &str,
    now_ms: u64,
    limit: usize,
) -> SearchResponse {
    let index = SearchIndex::build(state);
    search_apps_indexed(state, &index, query, now_ms, limit)
}

/// Çevrimdışı, özyineleme sınırı korumalı güvenli aritmetik ifade değerlendirici (`+ - * / % ()`).
#[optimize(size)]
fn eval_unit_conversion(raw: &str) -> Option<CalcResult> {
    let folded = fold_turkish(raw).replace(',', ".");
    let trimmed = folded.trim();
    if trimmed.is_empty() || trimmed.len() > 64 {
        return None;
    }
    let parts: Vec<&str> = trimmed.split_whitespace().collect();
    if parts.len() < 3 || parts.len() > 4 {
        return None;
    }
    let value = parts[0].parse::<f64>().ok()?;
    if !value.is_finite() {
        return None;
    }
    let from = parts[1].trim_start_matches('\u{00B0}');
    let to = if parts.len() == 4 {
        if !matches!(parts[2], "to" | "in" | "=>" | "->") {
            return None;
        }
        parts[3]
    } else {
        parts[2]
    }
    .trim_start_matches('\u{00B0}');

    let (converted, out_unit) = match (from, to) {
        ("c", "f") => (value * 9.0 / 5.0 + 32.0, "°F"),
        ("f", "c") => ((value - 32.0) * 5.0 / 9.0, "°C"),
        ("c", "k") => (value + 273.15, "K"),
        ("k", "c") => (value - 273.15, "°C"),
        ("f", "k") => ((value - 32.0) * 5.0 / 9.0 + 273.15, "K"),
        ("k", "f") => ((value - 273.15) * 9.0 / 5.0 + 32.0, "°F"),
        _ => {
            let length = |u: &str| match u {
                "mm" => Some((0.001_f64, "mm")),
                "cm" => Some((0.01, "cm")),
                "m" => Some((1.0, "m")),
                "km" => Some((1000.0, "km")),
                "in" => Some((0.0254, "in")),
                "ft" => Some((0.3048, "ft")),
                "yd" => Some((0.9144, "yd")),
                "mi" => Some((1609.344, "mi")),
                _ => None,
            };
            let mass = |u: &str| match u {
                "mg" => Some((0.000_001_f64, "mg")),
                "g" => Some((0.001, "g")),
                "kg" => Some((1.0, "kg")),
                "t" => Some((1000.0, "t")),
                "oz" => Some((0.028_349_523_125, "oz")),
                "lb" | "lbs" => Some((0.453_592_37, "lb")),
                _ => None,
            };
            let volume = |u: &str| match u {
                "ml" => Some((0.001_f64, "ml")),
                "l" | "lt" => Some((1.0, "L")),
                "gal" => Some((3.785_411_784, "gal")),
                "floz" => Some((0.029_573_529_562_5, "fl oz")),
                _ => None,
            };
            let data = |u: &str| match u {
                "b" => Some((1.0_f64, "B")),
                "kb" => Some((1024.0, "KB")),
                "mb" => Some((1_048_576.0, "MB")),
                "gb" => Some((1_073_741_824.0, "GB")),
                "tb" => Some((1_099_511_627_776.0, "TB")),
                _ => None,
            };
            if let (Some((f, _)), Some((tu, label))) = (length(from), length(to)) {
                (value * f / tu, label)
            } else if let (Some((f, _)), Some((tu, label))) = (mass(from), mass(to)) {
                (value * f / tu, label)
            } else if let (Some((f, _)), Some((tu, label))) = (volume(from), volume(to)) {
                (value * f / tu, label)
            } else if let (Some((f, _)), Some((tu, label))) = (data(from), data(to)) {
                (value * f / tu, label)
            } else {
                return None;
            }
        }
    };

    if !converted.is_finite() {
        return None;
    }
    let clean_val = if converted == 0.0 { 0.0 } else { converted };
    Some(CalcResult {
        expression: raw.trim().to_owned(),
        value: clean_val,
        formatted: format!("{} {out_unit}", format_number(clean_val)),
    })
}

#[optimize(size)]
fn eval_percent_expr(raw: &str) -> Option<CalcResult> {
    let cleaned = raw
        .trim()
        .replace(['×', 'x', 'X'], "*")
        .replace('÷', "/")
        .replace(',', ".");
    if cleaned.len() > 64 || !cleaned.contains('%') {
        return None;
    }
    let compact: String = cleaned.chars().filter(|c| !c.is_whitespace()).collect();
    let op_idx = compact.find(['+', '-', '*', '/'])?;
    let lhs_str = &compact[..op_idx];
    let op = compact.as_bytes()[op_idx];
    let rhs_str = &compact[op_idx + 1..];
    let rhs_num_str = rhs_str
        .strip_prefix('%')
        .or_else(|| rhs_str.strip_suffix('%'))?;
    let lhs = lhs_str.parse::<f64>().ok()?;
    let pct = rhs_num_str.parse::<f64>().ok()?;
    if !lhs.is_finite() || !pct.is_finite() {
        return None;
    }
    let ratio = pct / 100.0;
    let val = match op {
        b'*' => lhs * ratio,
        b'+' => lhs * (1.0 + ratio),
        b'-' => lhs * (1.0 - ratio),
        b'/' => {
            if ratio.abs() < f64::EPSILON {
                return None;
            }
            lhs / ratio
        }
        _ => return None,
    };
    if !val.is_finite() {
        return None;
    }
    let clean_val = if val == 0.0 { 0.0 } else { val };
    Some(CalcResult {
        expression: raw.trim().to_owned(),
        value: clean_val,
        formatted: format_number(clean_val),
    })
}

pub fn eval_calc(input: &str) -> Option<CalcResult> {
    if let Some(conv) = eval_unit_conversion(input) {
        return Some(conv);
    }
    if let Some(pct) = eval_percent_expr(input) {
        return Some(pct);
    }
    let normalized = input
        .trim()
        .replace(['×', 'x', 'X'], "*")
        .replace('÷', "/")
        .replace(',', ".");
    if normalized.is_empty() || normalized.len() > 96 {
        return None;
    }
    let has_operator = normalized
        .chars()
        .any(|c| matches!(c, '+' | '-' | '*' | '/' | '%'));
    if !has_operator {
        return None;
    }
    let allowed = normalized.chars().all(|c| {
        c.is_ascii_digit() || matches!(c, '.' | '+' | '-' | '*' | '/' | '%' | '(' | ')' | ' ')
    });
    if !allowed {
        return None;
    }

    let mut parser = CalcParser::new(normalized.as_bytes());
    let value = parser.parse_expr(0)?;
    parser.skip_ws();
    if parser.pos != parser.bytes.len() || !value.is_finite() {
        return None;
    }

    let clean_val = if value == 0.0 { 0.0 } else { value };
    Some(CalcResult {
        expression: input.trim().to_owned(),
        value: clean_val,
        formatted: format_number(clean_val),
    })
}

fn format_number(value: f64) -> String {
    if (value.fract()).abs() < 1e-9 && value.abs() < 1e15 {
        format!("{value:.0}")
    } else {
        let s = format!("{value:.4}");
        s.trim_end_matches('0').trim_end_matches('.').to_owned()
    }
}

struct CalcParser<'a> {
    bytes: &'a [u8],
    pos: usize,
}

impl<'a> CalcParser<'a> {
    fn new(bytes: &'a [u8]) -> Self {
        Self { bytes, pos: 0 }
    }

    fn skip_ws(&mut self) {
        while self.pos < self.bytes.len() && self.bytes[self.pos] == b' ' {
            self.pos += 1;
        }
    }

    fn peek(&mut self) -> Option<u8> {
        self.skip_ws();
        self.bytes.get(self.pos).copied()
    }

    fn parse_expr(&mut self, depth: usize) -> Option<f64> {
        if depth > MAX_CALC_DEPTH {
            return None;
        }
        let mut lhs = self.parse_term(depth + 1)?;
        while let Some(op) = self.peek() {
            match op {
                b'+' => {
                    self.pos += 1;
                    lhs += self.parse_term(depth + 1)?;
                }
                b'-' => {
                    self.pos += 1;
                    lhs -= self.parse_term(depth + 1)?;
                }
                _ => break,
            }
        }
        Some(lhs)
    }

    fn parse_term(&mut self, depth: usize) -> Option<f64> {
        if depth > MAX_CALC_DEPTH {
            return None;
        }
        let mut lhs = self.parse_factor(depth + 1)?;
        while let Some(op) = self.peek() {
            match op {
                b'*' => {
                    self.pos += 1;
                    lhs *= self.parse_factor(depth + 1)?;
                }
                b'/' => {
                    self.pos += 1;
                    let rhs = self.parse_factor(depth + 1)?;
                    if rhs.abs() < f64::EPSILON {
                        return None;
                    }
                    lhs /= rhs;
                }
                b'%' => {
                    self.pos += 1;
                    let rhs = self.parse_factor(depth + 1)?;
                    if rhs.abs() < f64::EPSILON {
                        return None;
                    }
                    lhs %= rhs;
                }
                _ => break,
            }
        }
        Some(lhs)
    }

    fn parse_factor(&mut self, depth: usize) -> Option<f64> {
        if depth > MAX_CALC_DEPTH {
            return None;
        }
        match self.peek()? {
            b'+' => {
                self.pos += 1;
                self.parse_factor(depth + 1)
            }
            b'-' => {
                self.pos += 1;
                Some(-self.parse_factor(depth + 1)?)
            }
            b'(' => {
                self.pos += 1;
                let inner = self.parse_expr(depth + 1)?;
                if self.peek() != Some(b')') {
                    return None;
                }
                self.pos += 1;
                Some(inner)
            }
            _ => self.parse_number(),
        }
    }

    fn parse_number(&mut self) -> Option<f64> {
        self.skip_ws();
        let start = self.pos;
        let mut seen_dot = false;
        let mut seen_digit = false;
        while let Some(&b) = self.bytes.get(self.pos) {
            if b.is_ascii_digit() {
                seen_digit = true;
                self.pos += 1;
            } else if b == b'.' && !seen_dot {
                seen_dot = true;
                self.pos += 1;
            } else {
                break;
            }
        }
        if !seen_digit {
            return None;
        }
        let s = std::str::from_utf8(&self.bytes[start..self.pos]).ok()?;
        s.parse::<f64>().ok()
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use crate::catalog::sync_catalog;
    use crate::model::AppEntry;

    fn test_state() -> LauncherState {
        let mut s = LauncherState::default();
        sync_catalog(
            &mut s,
            &[
                AppEntry {
                    package_name: "com.whatsapp".to_owned(),
                    activity_name: ".Main".to_owned(),
                    label: "WhatsApp".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "com.google.android.youtube".to_owned(),
                    activity_name: ".Home".to_owned(),
                    label: "YouTube".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "tr.gov.iletisim".to_owned(),
                    activity_name: ".Main".to_owned(),
                    label: "İletişim Çağrı Işık".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "com.android.calculator2".to_owned(),
                    activity_name: ".Calc".to_owned(),
                    label: "Hesap Makinesi".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
            ],
            1,
        );
        s
    }

    #[test]
    fn turkish_case_folding_is_consistent() {
        assert_eq!(fold_turkish("İletişim ŞĞÜÖÇ Iı"), "iletisim sguoc ii");
        assert_eq!(fold_turkish("I\u{0307}stanbul"), "istanbul");
    }

    #[test]
    fn matches_turkish_acronyms_and_wp_fuzzy() {
        let state = test_state();

        let r_tr = search_apps(&state, "iletisim", 10, 10);
        assert_eq!(r_tr.hits[0].key.package_name, "tr.gov.iletisim");

        let r_tr_upper = search_apps(&state, "İLETİŞİM", 10, 10);
        assert_eq!(r_tr_upper.hits[0].key.package_name, "tr.gov.iletisim");

        let r_isik = search_apps(&state, "isik", 10, 10);
        assert_eq!(r_isik.hits[0].key.package_name, "tr.gov.iletisim");

        let r_wp = search_apps(&state, "wp", 10, 10);
        assert!(
            r_wp.hits
                .iter()
                .any(|h| h.key.package_name == "com.whatsapp")
        );

        let r_yt = search_apps(&state, "yt", 10, 10);
        assert_eq!(r_yt.hits[0].key.package_name, "com.google.android.youtube");

        let r_hm = search_apps(&state, "hm", 10, 10);
        assert_eq!(r_hm.hits[0].key.package_name, "com.android.calculator2");
    }

    #[test]
    fn calculator_handles_precedence_comma_and_rejects_bad_input() {
        assert_eq!(eval_calc("2 + 3 * 4").unwrap().formatted, "14");
        assert_eq!(eval_calc("(10,5 + 1,5) / 3").unwrap().formatted, "4");
        assert_eq!(eval_calc("10 ÷ 4").unwrap().formatted, "2.5");
        assert!(eval_calc("10 / 0").is_none());
        assert!(eval_calc("2027").is_none());
        assert!(eval_calc("whatsapp").is_none());
    }

    #[test]
    fn cached_index_search_500_apps_stays_fast() {
        let mut s = LauncherState::default();
        let apps: Vec<AppEntry> = (0..500u32)
            .map(|i| AppEntry {
                package_name: format!("com.ornek.uygulama{i}.app"),
                activity_name: ".Main".to_owned(),
                label: if i % 5 == 0 {
                    format!("İletişim Çağrı {i}")
                } else {
                    format!("Uygulama Deneme {i}")
                },
                user_serial: 0,
                is_archived: false,
            })
            .collect();
        sync_catalog(&mut s, &apps, 1);
        let idx = SearchIndex::build(&s);
        let queries = [
            "iletisim",
            "cagri",
            "ud",
            "ic",
            "uyg250",
            "ornek",
            "den",
            "il",
            "İLETİŞİM",
            "wp",
        ];
        let mut times_us = Vec::new();
        for _ in 0..3 {
            for q in queries {
                let t0 = std::time::Instant::now();
                let resp = search_apps_indexed(&s, &idx, q, 100, 24);
                times_us.push(t0.elapsed().as_micros());
                assert!(!resp.hits.is_empty() || q == "wp", "eslesme yok: {q}");
            }
        }
        times_us.sort_unstable();
        let p50 = times_us[times_us.len() / 2];
        let p95 = times_us[(times_us.len() * 95) / 100];
        println!("500-app cached search: p50={p50}us p95={p95}us");
        let max_us = if cfg!(debug_assertions) {
            100_000
        } else {
            16_000
        };
        assert!(p95 < max_us, "p95={p95}us limit={max_us}us");
    }

    #[test]
    fn turkish_full_corpus_custom_label_package_and_typos() {
        let mut s = test_state();
        sync_catalog(
            &mut s,
            &[
                AppEntry {
                    package_name: "com.whatsapp".to_owned(),
                    activity_name: ".Main".to_owned(),
                    label: "WhatsApp".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "com.google.android.youtube".to_owned(),
                    activity_name: ".Home".to_owned(),
                    label: "YouTube".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "tr.gov.iletisim".to_owned(),
                    activity_name: ".Main".to_owned(),
                    label: "İletişim Çağrı Işık".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "com.android.settings".to_owned(),
                    activity_name: ".Settings".to_owned(),
                    label: "Ayarlar".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
                AppEntry {
                    package_name: "org.ornek.muzik".to_owned(),
                    activity_name: ".Main".to_owned(),
                    label: "Şarkı Çalar Öğüt Üst".to_owned(),
                    user_serial: 0,
                    is_archived: false,
                },
            ],
            10,
        );
        let key = crate::model::AppKey {
            package_name: "org.ornek.muzik".to_owned(),
            activity_name: ".Main".to_owned(),
            user_serial: 0,
        };
        crate::catalog::set_custom_label(&mut s, &key, Some("Gönül Şarkıları".to_owned())).unwrap();
        let idx = SearchIndex::build(&s);

        assert_eq!(
            search_apps_indexed(&s, &idx, "gonul", 20, 10).hits[0]
                .key
                .package_name,
            "org.ornek.muzik"
        );
        assert_eq!(
            search_apps_indexed(&s, &idx, "sarkilari", 20, 10).hits[0]
                .key
                .package_name,
            "org.ornek.muzik"
        );
        assert_eq!(
            search_apps_indexed(&s, &idx, "cagri", 20, 10).hits[0]
                .key
                .package_name,
            "tr.gov.iletisim"
        );
        assert_eq!(
            search_apps_indexed(&s, &idx, "tr.gov", 20, 10).hits[0]
                .key
                .package_name,
            "tr.gov.iletisim"
        );
        assert_eq!(
            search_apps_indexed(&s, &idx, "whtasapp", 20, 10).hits[0]
                .key
                .package_name,
            "com.whatsapp"
        );
        assert_eq!(
            search_apps_indexed(&s, &idx, "ayaralr", 20, 10).hits[0]
                .key
                .package_name,
            "com.android.settings"
        );
        assert_eq!(
            search_apps_indexed(&s, &idx, "I\u{0307}letisim", 20, 10).hits[0]
                .key
                .package_name,
            "tr.gov.iletisim"
        );
    }

    #[test]
    fn unit_and_percent_converters_work_and_guard_bad_inputs() {
        assert_eq!(eval_calc("50 km mi").unwrap().formatted, "31.0686 mi");
        assert_eq!(eval_calc("50 km to mi").unwrap().formatted, "31.0686 mi");
        assert_eq!(eval_calc("100 c f").unwrap().formatted, "212 °F");
        assert_eq!(eval_calc("32 f c").unwrap().formatted, "0 °C");
        assert_eq!(eval_calc("2,5 kg lb").unwrap().formatted, "5.5116 lb");
        assert_eq!(eval_calc("2 gb mb").unwrap().formatted, "2048 MB");
        assert_eq!(eval_calc("2500 * %18").unwrap().formatted, "450");
        assert_eq!(eval_calc("2500 * 18%").unwrap().formatted, "450");
        assert_eq!(eval_calc("1000 + %18").unwrap().formatted, "1180");
        assert_eq!(eval_calc("1000 - %20").unwrap().formatted, "800");
        assert_eq!(eval_calc("10 % 3").unwrap().formatted, "1");
        assert!(eval_calc("2500 / %0").is_none());
        assert!(eval_calc("100 kg km").is_none());
        assert!(eval_calc("1e308 km mi").is_none());
        assert!(eval_calc(&"1".repeat(120)).is_none());
    }
}
