//! What apps are told about the network: the facts are in `azz.Status`, on which the Java classes of android.net and android.net.wifi stand.
use super::*;
use crate::ui::app;

/// A small file of the system, line by line, each in words.
fn table(path: &str) -> Vec<Vec<String>> { std::fs::read_to_string(path).unwrap_or_default().lines().map(|l| l.split_whitespace().map(String::from).collect()).collect() }
fn hex(s: &str) -> Vec<u8> { s.as_bytes().chunks(2).filter_map(|p| u8::from_str_radix(std::str::from_utf8(p).ok()?, 16).ok()).collect() }

/// The address with which this computer talks to the rest of the world. Asking for it sends nothing.
fn from(v6: bool) -> Option<Vec<u8>> {
    // These addresses are for examples in books, so nobody has them.
    let (here, there) = if v6 { ("[::]:0", "[2001:db8::1]:9") } else { ("0.0.0.0:0", "192.0.2.1:9") };
    let s = std::net::UdpSocket::bind(here).ok()?;
    s.connect(there).ok()?;
    Some(match s.local_addr().ok()?.ip() { IpAddr::V4(a) => a.octets().to_vec(), IpAddr::V6(a) => a.octets().to_vec() })
}
/// Where packets go that leave through this interface, the way that Linux prefers first.
fn gateways(on: &str) -> Vec<Vec<u8>> {
    let mut found = vec![];
    // Interface, destination, gateway, flags, two counters, metric and mask. An address is a number as it lies in memory.
    for l in table("/proc/net/route") {
        if l.len() < 8 || l[0] != on || l[1] != "00000000" || l[7] != "00000000" { continue }
        if let Ok(a) = u32::from_str_radix(&l[2], 16) { if a != 0 { found.push((l[6].parse::<u32>().unwrap_or(0), a.to_ne_bytes().to_vec())) } }
    }
    // Destination and its length, source and its length, gateway, metric, two counters, flags and interface.
    for l in table("/proc/net/ipv6_route") {
        if l.len() < 10 || l[9] != on || l[1] != "00" { continue }
        let a = hex(&l[4]);
        if a.len() == 16 && a.iter().any(|b| *b != 0) { found.push((u32::from_str_radix(&l[5], 16).unwrap_or(0), a)) }
    }
    found.sort_by_key(|x| (x.1.len(), x.0));
    found.dedup();
    found.into_iter().map(|x| x.1).collect()
}
/// Who is asked for names.
fn servers() -> Vec<Vec<u8>> {
    table("/etc/resolv.conf").iter().filter(|l| l.len() > 1 && l[0] == "nameserver").filter_map(|l| Some(match l[1].split('%').next()?.parse().ok()? { IpAddr::V4(a) => a.octets().to_vec(), IpAddr::V6(a) => a.octets().to_vec() })).collect()
}
/// Bytes received and sent and packets received and sent since the computer was started, through one interface or through all but the loopback.
fn traffic(on: Option<&str>) -> Option<[i64; 4]> {
    let mut sum = None;
    for l in std::fs::read_to_string("/proc/net/dev").ok()?.lines() {
        let Some((name, rest)) = l.split_once(':') else { continue };
        let name = name.trim();
        if on.map_or(name == "lo", |o| o != name) { continue }
        let v: Vec<i64> = rest.split_whitespace().map(|x| x.parse().unwrap_or(0)).collect();
        if v.len() > 9 { for (s, x) in sum.get_or_insert([0; 4]).iter_mut().zip([v[0], v[8], v[1], v[9]]) { *s += x } }
    }
    sum
}
/// A socket on which the system tells what changes with the network.
fn news() -> Result<OwnedFd, i32> {
    // SAFETY: ordinary system calls on a number that is ours from here on.
    unsafe {
        #[cfg(target_os = "linux")] let s = libc::socket(libc::AF_NETLINK, libc::SOCK_RAW, libc::NETLINK_ROUTE);
        #[cfg(not(target_os = "linux"))] let s = libc::socket(libc::PF_ROUTE, libc::SOCK_RAW, 0);
        if s < 0 { return Err(errno()) }
        let s = ours(s);
        #[cfg(target_os = "linux")] {
            let mut a: libc::sockaddr_nl = std::mem::zeroed();
            a.nl_family = libc::AF_NETLINK as _;
            a.nl_groups = (libc::RTMGRP_LINK | libc::RTMGRP_IPV4_IFADDR | libc::RTMGRP_IPV6_IFADDR | libc::RTMGRP_IPV4_ROUTE | libc::RTMGRP_IPV6_ROUTE) as u32;
            if libc::bind(s.as_raw_fd(), (&raw const a).cast(), size_of_val(&a) as _) < 0 { return Err(errno()) }
        }
        Ok(s)
    }
}

/// Intents about the network that stay: whoever registers for them gets them at once.
const STICKY: [&str; 3] = ["android.net.conn.CONNECTIVITY_CHANGE", "android.net.wifi.WIFI_STATE_CHANGED", "android.net.wifi.STATE_CHANGE"];
fn wants(vm: &mut Vm, filter: Ref, action: Ref) -> Result<bool, Stop> { Ok(filter != 0 && vm.call(filter, "hasAction(Ljava/lang/String;)Z", &[action as u64])? != 0) }
fn register_receiver(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let (receiver, filter) = (r(a[1]), r(a[2]));
    let mut stay = vec![];
    for s in STICKY {
        let action = vm.str(s);
        if !wants(vm, filter, action)? { continue }
        stay.push(vm.call_static("Landroid/net/ConnectivityManager;", "sticky$(Ljava/lang/String;)Landroid/content/Intent;", &[action as u64])?);
    }
    if receiver != 0 {
        vm.ui.receivers.push((receiver, filter));
        for x in &stay { app::later(vm, app::Job::Broadcast, [receiver as u64, *x, 1, 0], 0); }
    }
    Ok(stay.first().copied().unwrap_or(0))
}
/// Android has the last word on what an app may do that does not ask for it. The other permissions are always given, see src/ui/content.rs.
fn check_permission(vm: &mut Vm, name: u64) -> R { let p = vm.opt(r(name)).unwrap_or_default(); i(if NETWORK.iter().any(|n| p.strip_prefix("android.permission.") == Some(n)) && !vm.asks_for(&p) { -1 } else { 0 }) }
const NETWORK: [&str; 6] = ["INTERNET", "ACCESS_NETWORK_STATE", "CHANGE_NETWORK_STATE", "ACCESS_WIFI_STATE", "CHANGE_WIFI_STATE", "CHANGE_WIFI_MULTICAST_STATE"];

/// After the classes of src/ui, some of whose methods it replaces.
pub fn register(g: &mut Registry) {
    g.def("azz/Status", "java/lang/Object", "", "", &[
        ("offline", |vm, _, _| z(vm.ui.offline)),
        ("allowed", |vm, a, _| { let p = vm.s(r(a[0])); z(vm.asks_for(&p)) }),
        ("from", |vm, a, _| match from(a[0] != 0) { Some(b) => o(vm.new_bytes(&b)), None => NOTHING }),
        ("gateways", |vm, a, _| { let on = vm.s(r(a[0])); let v = gateways(&on).iter().map(|b| vm.new_bytes(b)).collect(); o(vm.array("[[B", v)) }),
        ("servers", |vm, _, _| { let v = servers().iter().map(|b| vm.new_bytes(b)).collect(); o(vm.array("[[B", v)) }),
        ("traffic", |vm, a, _| { let on = vm.opt(r(a[0])); let Some(t) = traffic(on.as_deref()) else { return NOTHING }; let c = vm.class("[J"); o(vm.new_of(c, Data::Longs(t.to_vec()))) }),
        ("own", |vm, _, _| { let c = vm.class("[J"); let t = vm.names.traffic.to_vec(); o(vm.new_of(c, Data::Longs(t))) }),
        ("open", |vm, _, _| match news() { Ok(file) => o(vm.new_fd(Fd { file, net: None })), Err(e) => { vm.report(format!("changes of the network: {}", std::io::Error::from_raw_os_error(e))); NOTHING } }),
        ("changed", |vm, a, _| {
            let Some(s) = vm.fd(r(a[0])).map(|f| f.file.as_raw_fd()) else { return z(false) };
            // What it says does not matter: whoever waits has a look for himself. If it was too much to keep, that is news as well.
            let (mut b, mut some) = ([0u8; 8192], false);
            loop {
                let k = unsafe { libc::recv(s, b.as_mut_ptr().cast(), b.len(), 0) };
                if k > 0 { some = true; continue }
                match errno() { libc::EAGAIN if k < 0 => break, libc::EINTR | libc::ENOBUFS if k < 0 => some = true, _ => return z(false) }
            }
            if some { return z(true) }
            vm.th.interrupted = false;
            vm.until_ready(r(a[0]), &[(s, libc::POLLIN)], None)?;
            z(true)
        }),
        ("heard", |vm, _, _| { for (_, f) in vm.ui.receivers.clone() { for s in STICKY { let action = vm.str(s); if wants(vm, f, action)? { return z(true) } } } z(false) }),
        ("tell", |vm, a, _| {
            let x = r(a[0]);
            let action = r(vm.get(x, "act"));
            for (receiver, f) in vm.ui.receivers.clone() { if wants(vm, f, action)? { app::later(vm, app::Job::Broadcast, [receiver as u64, x as u64, 1, 0], 0); } }
            NOTHING
        }),
    ]);
    for c in ["android/content/Context", "androidx/core/content/ContextCompat"] { g.add(c, &[("registerReceiver", register_receiver), ("checkSelfPermission", |vm, a, _| check_permission(vm, a[1]))]) }
    g.add("android/content/Context", &[("checkPermission", |vm, a, _| check_permission(vm, a[1])), ("checkCallingOrSelfPermission", |vm, a, _| check_permission(vm, a[1])), ("checkCallingPermission", |vm, a, _| check_permission(vm, a[1]))]);
    g.add("android/content/pm/PackageManager", &[("checkPermission", |vm, a, _| check_permission(vm, a[1]))]);
    g.add("android/text/format/Formatter", &[("formatIpAddress", |vm, a, _| { let s = std::net::Ipv4Addr::from((a[0] as u32).to_le_bytes()).to_string(); o(vm.str(&s)) })]);
    // A telephone without a card.
    g.add("android/telephony/TelephonyManager", &[("getDataNetworkType", |_, _, _| i(0)), ("getVoiceNetworkType", |_, _, _| i(0)), ("getDataActivity", |_, _, _| i(0)), ("isNetworkRoaming", |_, _, _| z(false)), ("isDataEnabled", |_, _, _| z(false)), ("isDataRoamingEnabled", |_, _, _| z(false)), ("hasIccCard", |_, _, _| z(false))]);
}
