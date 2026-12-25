//! Reads the entries of an APK, which is a ZIP file. Everything in it is untrusted.
//! The file stays open and only the parts that are needed are read, because apps can be large.
use std::collections::HashMap;
use std::fs::File;
use std::os::unix::fs::{FileExt, MetadataExt};
use std::path::PathBuf;

pub struct Zip { /** Where it was read from. */ pub path: PathBuf, file: File, len: u64, entries: HashMap<String, Entry> }
struct Entry { method: u16, packed: usize, size: usize, at: usize }

/// No single file in an app is allowed to unpack to more than this.
const LIMIT: usize = 256 << 20;
/// What is said about a file that is no ZIP file, or only the first part of one.
pub const BROKEN: &str = "This file is damaged, or not completely downloaded.";

fn u16_at(d: &[u8], o: usize) -> Option<usize> { Some(u16::from_le_bytes(d.get(o..o.checked_add(2)?)?.try_into().ok()?) as usize) }
fn u32_at(d: &[u8], o: usize) -> Option<usize> { Some(u32::from_le_bytes(d.get(o..o.checked_add(4)?)?.try_into().ok()?) as usize) }

impl Zip {
    pub fn open(path: &str) -> Result<Zip, String> {
        let bad = |e: std::io::Error| format!("{path}: {e}");
        let file = File::open(path).map_err(bad)?;
        let len = file.metadata().map_err(bad)?.len();
        let mut z = Zip { path: path.into(), file, len, entries: HashMap::new() };
        z.entries = z.directory().ok_or(BROKEN)?;
        Ok(z)
    }
    /// `n` bytes from the place `at`, or nothing if the file is shorter.
    fn part(&self, at: usize, n: usize) -> Option<Vec<u8>> {
        if (at as u64).checked_add(n as u64)? > self.len { return None }
        let mut b = vec![0; n];
        self.file.read_exact_at(&mut b, at as u64).ok()?;
        Some(b)
    }

    fn directory(&self) -> Option<HashMap<String, Entry>> {
        let low = self.len.saturating_sub(22 + 65535) as usize;
        let tail = self.part(low, self.len as usize - low)?;
        let end = (0..=tail.len().checked_sub(22)?).rev().find(|o| tail[*o..].starts_with(b"PK\x05\x06"))?;
        let (count, from) = (u16_at(&tail, end + 10)?, u32_at(&tail, end + 16)?);
        let d = self.part(from, (low + end).checked_sub(from)?.min(64 << 20))?;
        let (mut out, mut at) = (HashMap::new(), 0);
        for _ in 0..count {
            if !d.get(at..)?.starts_with(b"PK\x01\x02") { return None }
            let (n, x, c) = (u16_at(&d, at + 28)?, u16_at(&d, at + 30)?, u16_at(&d, at + 32)?);
            let name = String::from_utf8_lossy(d.get(at + 46..at + 46 + n)?).into_owned();
            out.insert(name, Entry { method: u16_at(&d, at + 10)? as u16, packed: u32_at(&d, at + 20)?, size: u32_at(&d, at + 24)?, at: u32_at(&d, at + 42)? });
            at += 46 + n + x + c;
        }
        Some(out)
    }

    pub fn names(&self) -> impl Iterator<Item = &str> { self.entries.keys().map(|s| s.as_str()) }
    pub fn has(&self, name: &str) -> bool { self.entries.contains_key(name) }

    /// Where the bytes of an entry begin.
    fn start(&self, e: &Entry) -> Option<usize> {
        let head = self.part(e.at, 30)?;
        e.at.checked_add(30)?.checked_add(u16_at(&head, 26)?)?.checked_add(u16_at(&head, 28)?)
    }
    /// An entry that is not packed: the file, opened once more so that it has a place of its own, and where the entry begins and how long it is.
    pub fn stored(&self, name: &str) -> Option<(File, u64, u64)> {
        let e = self.entries.get(name).filter(|e| e.method == 0)?;
        let at = self.start(e)? as u64;
        let f = File::open(&self.path).ok()?;
        // There may be another file by this name now, after an update.
        let (a, b) = (f.metadata().ok()?, self.file.metadata().ok()?);
        ((a.dev(), a.ino()) == (b.dev(), b.ino()) && at.checked_add(e.packed as u64)? <= self.len).then_some((f, at, e.packed as u64))
    }
    pub fn read(&self, name: &str) -> Option<Vec<u8>> {
        let e = self.entries.get(name)?;
        let raw = self.part(self.start(e)?, e.packed)?;
        match e.method {
            0 => Some(raw),
            8 if e.size <= LIMIT => miniz_oxide::inflate::decompress_to_vec_with_limit(&raw, e.size.max(1)).ok(),
            _ => None,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn reads_an_app_and_refuses_half_of_it() {
        let apk = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/apps/out/counter.apk");
        let Ok(b) = std::fs::read(apk) else { return };
        let z = Zip::open(apk).unwrap();
        assert!(z.has("classes.dex") && z.read("classes.dex").unwrap().starts_with(b"dex\n") && z.read("nothing").is_none());
        let half = std::env::temp_dir().join(format!("azzroid-half-{}.apk", std::process::id()));
        for part in [&b[..b.len() / 2], &b[..10], &[], &b[b.len() - 100..]] {
            std::fs::write(&half, part).unwrap();
            assert_eq!(Zip::open(half.to_str().unwrap()).err().as_deref(), Some(BROKEN));
        }
        std::fs::remove_file(half).unwrap();
    }
}
