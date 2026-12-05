import { isValidIpv4, isValidIpv6 } from './configParser';

/**
 * Checks whether an IPv4 or IPv6 address belongs to a private, loopback,
 * link-local, metadata, CGNAT, or reserved non-public range.
 */
export function isPrivateOrReservedIp(ip: string): boolean {
  const clean = ip.trim().toLowerCase().replace(/^\[|\]$/g, '');

  if (clean === 'localhost' || clean === '0.0.0.0' || clean === '::' || clean === '::1') {
    return true;
  }

  // IPv4-mapped IPv6 addresses like ::ffff:127.0.0.1
  if (clean.startsWith('::ffff:')) {
    return isPrivateOrReservedIp(clean.slice('::ffff:'.length));
  }

  if (isValidIpv4(clean)) {
    const [a, b] = clean.split('.').map(Number);
    if (a === 0) return true; // 0.0.0.0/8
    if (a === 10) return true; // 10.0.0.0/8 RFC1918
    if (a === 127) return true; // 127.0.0.0/8 Loopback
    if (a === 169 && b === 254) return true; // 169.254.0.0/16 Link-local & Cloud Metadata
    if (a === 172 && b >= 16 && b <= 31) return true; // 172.16.0.0/12 RFC1918
    if (a === 192 && b === 168) return true; // 192.168.0.0/16 RFC1918
    if (a === 100 && b >= 64 && b <= 127) return true; // 100.64.0.0/10 CGNAT
    if (a >= 224) return true; // Multicast & Reserved
    return false;
  }

  if (isValidIpv6(clean)) {
    if (clean === '::1' || clean === '::') return true;
    if (clean.startsWith('fe8') || clean.startsWith('fe9') || clean.startsWith('fea') || clean.startsWith('feb')) {
      return true; // fe80::/10 link-local
    }
    if (clean.startsWith('fc') || clean.startsWith('fd')) {
      return true; // fc00::/7 Unique Local
    }
    if (clean.startsWith('ff')) {
      return true; // ff00::/8 Multicast
    }
    return false;
  }

  return true;
}

const SAFE_HOSTNAME_REGEX = /^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+$/;

export function isAllowedDiagnosticHost(host: string): boolean {
  const clean = host.trim().toLowerCase().replace(/^\[|\]$/g, '');
  if (!clean || clean.length > 253) return false;
  if (
    clean === 'localhost' ||
    clean.endsWith('.local') ||
    clean.endsWith('.internal') ||
    clean.endsWith('.localhost')
  ) {
    return false;
  }

  if (isValidIpv4(clean) || isValidIpv6(clean)) {
    return !isPrivateOrReservedIp(clean);
  }

  return SAFE_HOSTNAME_REGEX.test(clean);
}

export function sanitizeDiagnosticLog(input: string): string {
  return input
    .replace(/(PrivateKey\s*=\s*)([^\s\n]+)/gi, '$1[REDACTED]')
    .replace(/(password\s*[:=]\s*)([^\s,&\n]+)/gi, '$1[REDACTED]')
    .replace(/([a-z0-9+.-]+:\/\/)([^:@\s]+):([^@\s]+)@/gi, '$1$2:[REDACTED]@');
}
