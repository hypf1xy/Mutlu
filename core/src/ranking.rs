use std::collections::HashMap;

use crate::model::{AppKey, LauncherState, UsageStat};

/// 7 günlük yarı ömür: sık ve yakın zamanda açılan uygulamalar doğal olarak öne çıkar.
const HALF_LIFE_MS: f64 = 7.0 * 86_400_000.0;
const MAX_SCORE: f64 = 10_000.0;

pub fn decayed_score(stat: &UsageStat, now_ms: u64) -> f64 {
    if !stat.score.is_finite() || stat.score <= 0.0 {
        return 0.0;
    }
    let elapsed_ms = now_ms.saturating_sub(stat.last_launch_ms) as f64;
    let factor = 0.5_f64.powf(elapsed_ms / HALF_LIFE_MS);
    (stat.score * factor).max(0.0)
}

pub fn record_launch(usage: &mut Vec<UsageStat>, key: &AppKey, now_ms: u64) {
    if let Some(stat) = usage.iter_mut().find(|u| &u.key == key) {
        let base = decayed_score(stat, now_ms);
        stat.score = (base + 1.0).min(MAX_SCORE);
        stat.last_launch_ms = stat.last_launch_ms.max(now_ms);
    } else {
        usage.push(UsageStat {
            key: key.clone(),
            score: 1.0,
            last_launch_ms: now_ms,
        });
    }
}

pub fn score_map(usage: &[UsageStat], now_ms: u64) -> HashMap<&AppKey, f64> {
    usage
        .iter()
        .map(|s| (&s.key, decayed_score(s, now_ms)))
        .collect()
}

pub fn top_apps(state: &LauncherState, now_ms: u64, limit: usize) -> Vec<AppKey> {
    let mut ranked: Vec<(&AppKey, f64)> = state
        .apps
        .iter()
        .filter(|a| !a.is_hidden)
        .map(|a| {
            let score = state
                .usage
                .iter()
                .find(|u| u.key == a.key)
                .map_or(0.0, |u| decayed_score(u, now_ms));
            (&a.key, score)
        })
        .filter(|(_, score)| *score > 0.0)
        .collect();

    ranked.sort_by(|a, b| b.1.total_cmp(&a.1));
    ranked
        .into_iter()
        .take(limit)
        .map(|(k, _)| k.clone())
        .collect()
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;

    fn key(pkg: &str) -> AppKey {
        AppKey {
            package_name: pkg.to_owned(),
            activity_name: ".Main".to_owned(),
            user_serial: 0,
        }
    }

    #[test]
    fn seven_day_half_life_decays_score_by_half() {
        let mut usage = Vec::new();
        let k = key("com.app");
        record_launch(&mut usage, &k, 0);
        let half_life = 7 * 86_400_000;
        let after = decayed_score(&usage[0], half_life);
        assert!((after - 0.5).abs() < 1e-6);
    }

    #[test]
    fn recent_launches_outrank_stale_launches() {
        let mut usage = Vec::new();
        let old = key("com.old");
        let fresh = key("com.fresh");
        let day = 86_400_000_u64;
        for _ in 0..4 {
            record_launch(&mut usage, &old, 0);
        }
        record_launch(&mut usage, &fresh, 21 * day);
        let s_old = decayed_score(&usage[0], 21 * day);
        let s_fresh = decayed_score(&usage[1], 21 * day);
        assert!(s_fresh > s_old);
    }
}
