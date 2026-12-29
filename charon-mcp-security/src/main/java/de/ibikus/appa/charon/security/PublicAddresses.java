package de.ibikus.appa.charon.security;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.List;

/** Tells addresses of the public internet from those with a special use (RFC 6890). */
final class PublicAddresses {

	private record Block(int network, int prefix) {

		static Block of(String cidr) {
			String[] parts = cidr.split("[./]");
			int network = 0;
			for (int i = 0; i < 4; i++) {
				network = network << 8 | Integer.parseInt(parts[i]);
			}
			return new Block(network, Integer.parseInt(parts[4]));
		}

		boolean contains(int address) {
			return (address ^ network) >>> 32 - prefix == 0;
		}
	}

	private static final List<Block> SPECIAL = List.of("0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8",
			"169.254.0.0/16", "172.16.0.0/12", "192.0.0.0/24", "192.0.2.0/24", "192.88.99.0/24", "192.168.0.0/16",
			"198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24", "224.0.0.0/3").stream().map(Block::of).toList();

	private PublicAddresses() {
	}

	static boolean contains(InetAddress address) {
		byte[] bytes = address.getAddress();
		int first = int32(bytes);
		if (address instanceof Inet4Address) {
			return SPECIAL.stream().noneMatch(block -> block.contains(first));
		}
		// IPv6: 2000::/3 without 2001::/23, the documentation block 2001:db8::/32, 6to4 2002::/16 and 3fff::/20
		return first >>> 29 == 1 && first >>> 9 != 0x20010000 >>> 9 && first != 0x20010db8 && first >>> 16 != 0x2002
				&& first >>> 12 != 0x3fff0000 >>> 12;
	}

	private static int int32(byte[] bytes) {
		return (bytes[0] & 0xff) << 24 | (bytes[1] & 0xff) << 16 | (bytes[2] & 0xff) << 8 | bytes[3] & 0xff;
	}
}
