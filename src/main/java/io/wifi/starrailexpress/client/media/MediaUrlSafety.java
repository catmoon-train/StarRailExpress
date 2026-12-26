package io.wifi.starrailexpress.client.media;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class MediaUrlSafety {
    private static final Pattern IPV4_LITERAL = Pattern.compile(
            "^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

    private MediaUrlSafety() {
    }

    public static Optional<URI> normalizeHttpUrl(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 2048) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return Optional.empty();
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        if (!"http".equals(lowerScheme) && !"https".equals(lowerScheme)) {
            return Optional.empty();
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return Optional.empty();
        }
        String cleanHost = host.toLowerCase(Locale.ROOT);
        if (cleanHost.endsWith(".")) {
            cleanHost = cleanHost.substring(0, cleanHost.length() - 1);
        }
        if (cleanHost.startsWith("[") && cleanHost.endsWith("]")) {
            cleanHost = cleanHost.substring(1, cleanHost.length() - 1);
        }
        if (isBlockedHostLiteral(cleanHost)) {
            return Optional.empty();
        }
        return Optional.of(uri);
    }

    private static boolean isBlockedHostLiteral(String host) {
        if (host.isEmpty()
                || "localhost".equals(host)
                || host.endsWith(".localhost")
                || host.endsWith(".local")) {
            return true;
        }
        var ipv4 = IPV4_LITERAL.matcher(host);
        if (ipv4.matches()) {
            int a = Integer.parseInt(ipv4.group(1));
            int b = Integer.parseInt(ipv4.group(2));
            int c = Integer.parseInt(ipv4.group(3));
            int d = Integer.parseInt(ipv4.group(4));
            if (a > 255 || b > 255 || c > 255 || d > 255) {
                return true;
            }
            return a == 0
                    || a == 10
                    || a == 127
                    || (a == 169 && b == 254)
                    || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168);
        }
        if (host.contains(":")) {
            if ("::1".equals(host) || "::".equals(host) || "0:0:0:0:0:0:0:1".equals(host)
                    || "0:0:0:0:0:0:0:0".equals(host)) {
                return true;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            if (lower.startsWith("fc") || lower.startsWith("fd")
                    || lower.startsWith("fe8") || lower.startsWith("fe9")
                    || lower.startsWith("fea") || lower.startsWith("feb")) {
                return true;
            }
            // IPv4-mapped IPv6 literal such as ::ffff:127.0.0.1
            int lastColon = lower.lastIndexOf(':');
            if (lastColon >= 0 && lower.indexOf('.', lastColon) > 0) {
                return isBlockedHostLiteral(lower.substring(lastColon + 1));
            }
        }
        return false;
    }

    public static boolean isSafePublicAddress(InetAddress address) {
        if (address == null) {
            return false;
        }
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int a = bytes[0] & 0xFF;
            int b = bytes[1] & 0xFF;
            if (a == 0 || a == 10 || a == 127
                    || (a == 169 && b == 254)
                    || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168)) {
                return false;
            }
        } else if (bytes.length == 16) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            if ((first & 0xFE) == 0xFC) {
                return false;
            }
            if (first == 0xFE && (second & 0xC0) == 0x80) {
                return false;
            }
        }
        return true;
    }

    /** 下载前校验 DNS 解析结果，拦截指向内网或回环地址的域名。 */
    public static boolean resolvesToPublicAddresses(URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return false;
            }
            for (InetAddress address : addresses) {
                if (!isSafePublicAddress(address)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException ignored) {
            return false;
        }
    }

    public static String escapeHtml(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(ch);
            }
        }
        return out.toString();
    }
}
