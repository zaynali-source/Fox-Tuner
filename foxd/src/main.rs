//! foxd - Fox Tuner drift watcher. std-only, no allocations in the steady state beyond
//! a few small reads. Wakes every TICK seconds, compares the applied state
//! ($DATA/expected) with sysfs and asks the shell engine to re-apply on drift.
use std::env;
use std::fs::{self, OpenOptions};
use std::io::Write;
use std::path::Path;
use std::process::{Command, Stdio};
use std::thread::sleep;
use std::time::Duration;

const TICK: Duration = Duration::from_secs(5);

struct Cfg {
    data: String,
    cpufreq: String,
    gpudev: String,
    csroot: String,
    dir: String,
}

fn rd(p: &str) -> Option<String> {
    fs::read_to_string(p).ok().map(|s| s.lines().next().unwrap_or("").trim().to_string())
}

fn log(c: &Cfg, msg: &str) {
    if let Ok(mut f) = OpenOptions::new().create(true).append(true).open(format!("{}/apply.log", c.data)) {
        let _ = writeln!(f, "foxd {}", msg);
    }
}

/// Returns a description of the first mismatch, if any.
fn drift(c: &Cfg) -> Option<String> {
    let exp = fs::read_to_string(format!("{}/expected", c.data)).ok()?;
    for line in exp.lines() {
        let (k, v) = match line.split_once('=') {
            Some(x) => x,
            None => continue,
        };
        let cur = if k == "gpu" {
            if c.gpudev.is_empty() { continue; }
            rd(&format!("{}/max_freq", c.gpudev))
        } else if let Some(g) = k.strip_prefix("cs.") {
            if c.csroot.is_empty() { continue; }
            let mut p = format!("{}/{}/cpus", c.csroot, g);
            if !Path::new(&p).exists() { p = format!("{}/{}/cpuset.cpus", c.csroot, g); }
            if !Path::new(&p).exists() { continue; }
            rd(&p)
        } else {
            rd(&format!("{}/{}/scaling_max_freq", c.cpufreq, k))
        };
        if let Some(cur) = cur {
            if cur != v { return Some(format!("{} now={} want={}", k, cur, v)); }
        }
    }
    None
}

/// Cheap /proc scan: true if a process called ulquiorrad is running (no fork).
fn ulq_running() -> bool {
    let rd = match fs::read_dir("/proc") { Ok(r) => r, Err(_) => return true };
    for e in rd.flatten() {
        let name = e.file_name();
        let n = name.to_string_lossy();
        if !n.bytes().all(|b| b.is_ascii_digit()) { continue; }
        if let Ok(comm) = fs::read_to_string(format!("/proc/{}/comm", n)) {
            if comm.contains("ulquiorrad") { return true; }
        }
    }
    false
}

/// "Take over from ROM" switch (opt.takeover in profiles.conf, default on).
fn takeover_on(c: &Cfg) -> bool {
    match fs::read_to_string(format!("{}/profiles.conf", c.data)) {
        Ok(t) => !t.lines().any(|l| l.trim() == "opt.takeover=0"),
        Err(_) => true,
    }
}

fn sh(c: &Cfg, body: &str) {
    let script = format!(". '{}/ptlib.sh'; {}", c.dir, body);
    let _ = Command::new("sh").arg("-c").arg(script)
        .stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::null()).status();
}

fn main() {
    let g = |k: &str| env::var(k).unwrap_or_default();
    let c = Cfg { data: g("DATA"), cpufreq: g("CPUFREQ"), gpudev: g("GPUDEV"), csroot: g("CSROOT"), dir: g("DIR") };
    if c.data.is_empty() || c.dir.is_empty() { std::process::exit(2); }
    log(&c, "started (rust)");
    let (mut n, mut nd) = (0u32, 0u32);
    loop {
        sleep(TICK);
        if Path::new(&format!("{}/disabled", c.data)).exists() { continue; }
        n = n.wrapping_add(1);
        if n % 12 == 0 && takeover_on(&c) && ulq_running() { sh(&c, "takeover"); }
        if let Some(why) = drift(&c) {
            nd += 1;
            log(&c, &format!("drift detected ({}), re-applying", why));
            sh(&c, "apply_mode \"$(active_mode)\"");
            if nd >= 5 {
                log(&c, "something keeps overwriting these values; backing off 60 s");
                sleep(Duration::from_secs(60));
                nd = 0;
            }
        } else {
            nd = 0;
        }
    }
}
