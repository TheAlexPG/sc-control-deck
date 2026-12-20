//! Who may connect, and which of this PC's addresses a device at home can open.

use serde::Serialize;
use std::net::{IpAddr, Ipv4Addr};
use windows::Win32::{
    Foundation::{ERROR_BUFFER_OVERFLOW, ERROR_SUCCESS},
    NetworkManagement::{
        IpHelper::{
            GetAdaptersAddresses, GAA_FLAG_INCLUDE_GATEWAYS, GAA_FLAG_SKIP_ANYCAST, GAA_FLAG_SKIP_DNS_SERVER,
            GAA_FLAG_SKIP_MULTICAST, IP_ADAPTER_ADDRESSES_LH,
        },
        Ndis::IfOperStatusUp,
    },
    Networking::WinSock::{AF_INET, SOCKADDR_IN},
};

const ETHERNET: u32 = 6;
const WIFI: u32 = 71;
/// Parts of the names of adapters from Hyper-V, WSL, Docker, VPN programs and other things that rarely
/// lead to the home network.
const VIRTUAL: [&str; 15] = [
    "virtual", "vethernet", "hyper-v", "wsl", "docker", "vmware", "vpn", "tap-", "tunnel", "wintun", "wireguard",
    "zerotier", "tailscale", "hamachi", "bluetooth",
];

#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Address {
    pub ip: Ipv4Addr,
    /// What Windows calls the adapter.
    pub name: String,
}

#[derive(Default)]
struct Adapter {
    name: String,
    description: String,
    kind: u32,
    gateway: bool,
    metric: u32,
    ips: Vec<Ipv4Addr>,
}

impl Adapter {
    fn is_virtual(&self) -> bool {
        let text = format!("{} {}", self.name, self.description).to_lowercase();
        !matches!(self.kind, ETHERNET | WIFI) || VIRTUAL.iter().any(|word| text.contains(word))
    }
}

pub fn at_home(ip: IpAddr) -> bool {
    match ip.to_canonical() {
        IpAddr::V4(ip) => ip.is_loopback() || ip.is_private() || ip.is_link_local(),
        IpAddr::V6(ip) => ip.is_loopback() || ip.is_unique_local() || ip.is_unicast_link_local(),
    }
}

/// The private addresses of this PC, the most likely one first.
pub fn addresses() -> Vec<Address> {
    rank(adapters())
}

/// Real adapters go before virtual ones, then the one with the default gateway. Virtual ones stay
/// in the list, because a hotspot or a Hyper-V switch can be the right choice.
fn rank(mut adapters: Vec<Adapter>) -> Vec<Address> {
    adapters.sort_by_key(|a| (a.is_virtual(), !a.gateway, a.metric));
    let private = |a: Adapter| {
        let name = a.name;
        a.ips.into_iter().filter(Ipv4Addr::is_private).map(move |ip| Address { ip, name: name.clone() })
    };
    adapters.into_iter().flat_map(private).collect()
}

fn adapters() -> Vec<Adapter> {
    let flags = GAA_FLAG_INCLUDE_GATEWAYS | GAA_FLAG_SKIP_ANYCAST | GAA_FLAG_SKIP_MULTICAST | GAA_FLAG_SKIP_DNS_SERVER;
    let mut size = 16 * 1024u32;
    loop {
        // u64 keeps the list aligned as Windows expects.
        let mut buffer = vec![0u64; size.div_ceil(8) as usize];
        let first: *mut IP_ADAPTER_ADDRESSES_LH = buffer.as_mut_ptr().cast();
        // SAFETY: the buffer has `size` bytes, and Windows fills it with a list that points into itself.
        let result = unsafe { GetAdaptersAddresses(AF_INET.0.into(), flags, None, Some(first), &mut size) };
        if result == ERROR_BUFFER_OVERFLOW.0 {
            continue;
        }
        return if result == ERROR_SUCCESS.0 { unsafe { read(first) } } else { Vec::new() };
    }
}

/// SAFETY: `next` must start a list filled by GetAdaptersAddresses that is still in memory.
unsafe fn read(mut next: *const IP_ADAPTER_ADDRESSES_LH) -> Vec<Adapter> {
    let mut found = Vec::new();
    while let Some(adapter) = next.as_ref() {
        next = adapter.Next;
        if adapter.OperStatus != IfOperStatusUp {
            continue;
        }
        let mut ips = Vec::new();
        let mut address = adapter.FirstUnicastAddress;
        while let Some(one) = address.as_ref() {
            address = one.Next;
            // Only IPv4 was asked for.
            if let Some(socket) = one.Address.lpSockaddr.cast::<SOCKADDR_IN>().as_ref() {
                ips.push(Ipv4Addr::from(u32::from_be(socket.sin_addr.S_un.S_addr)));
            }
        }
        found.push(Adapter {
            name: adapter.FriendlyName.to_string().unwrap_or_default(),
            description: adapter.Description.to_string().unwrap_or_default(),
            kind: adapter.IfType,
            gateway: !adapter.FirstGatewayAddress.is_null(),
            metric: adapter.Ipv4Metric,
            ips,
        });
    }
    found
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_devices_at_home_may_connect() {
        for ip in ["127.0.0.1", "10.1.2.3", "172.16.0.9", "192.168.0.7", "169.254.3.4", "::1", "fd12::7", "fe80::1", "::ffff:192.168.0.7"] {
            assert!(at_home(ip.parse().unwrap()), "{ip}");
        }
        for ip in ["8.8.8.8", "172.32.0.1", "100.64.0.1", "192.169.0.1", "0.0.0.0", "2001:4860::8888", "::ffff:8.8.8.8"] {
            assert!(!at_home(ip.parse().unwrap()), "{ip}");
        }
    }

    fn adapter(name: &str, description: &str, kind: u32, gateway: bool, metric: u32, ip: [u8; 4]) -> Adapter {
        Adapter { name: name.into(), description: description.into(), kind, gateway, metric, ips: vec![ip.into()] }
    }

    #[test]
    fn the_home_network_comes_before_virtual_adapters() {
        let ranked = rank(vec![
            adapter("vEthernet (WSL)", "Hyper-V Virtual Ethernet Adapter", ETHERNET, false, 15, [172, 17, 64, 1]),
            adapter("Work VPN", "TAP-Windows Adapter V9", ETHERNET, true, 1, [10, 8, 0, 2]),
            adapter("Ethernet 2", "Intel(R) Ethernet Controller", ETHERNET, false, 5, [192, 168, 7, 1]),
            adapter("Wi-Fi", "Wireless LAN Card", WIFI, true, 40, [192, 168, 0, 11]),
            adapter("Ethernet", "Realtek PCIe Controller", ETHERNET, true, 25, [192, 168, 0, 10]),
            adapter("Wi-Fi 2", "Wireless LAN Card", WIFI, false, 1, [169, 254, 14, 2]),
        ]);
        let names: Vec<_> = ranked.iter().map(|a| a.name.as_str()).collect();
        assert_eq!(names, ["Ethernet", "Wi-Fi", "Ethernet 2", "Work VPN", "vEthernet (WSL)"]);
        assert_eq!(ranked[0].ip, Ipv4Addr::new(192, 168, 0, 10));
    }

    #[test]
    fn a_hyper_v_switch_that_carries_the_home_network_is_used() {
        let ranked = rank(vec![
            adapter("vEthernet (WSL)", "Hyper-V Virtual Ethernet Adapter", ETHERNET, false, 15, [172, 17, 64, 1]),
            adapter("vEthernet (External)", "Hyper-V Virtual Ethernet Adapter #2", ETHERNET, true, 25, [192, 168, 0, 10]),
        ]);
        assert_eq!(ranked[0].name, "vEthernet (External)");
    }

    #[test]
    fn windows_lists_its_adapters() {
        assert!(adapters().iter().any(|a| a.ips.contains(&Ipv4Addr::LOCALHOST)));
        assert!(addresses().iter().all(|a| a.ip.is_private()));
    }
}
