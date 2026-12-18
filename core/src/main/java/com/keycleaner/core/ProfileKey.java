package com.keycleaner.core;

import java.util.Locale;

/**
 * Normalizes server addresses and singleplayer world identifiers into stable profile keys
 * so keybind layouts persist and match accurately across joins, leaves, and game restarts.
 */
public final class ProfileKey {
    public static final String GLOBAL = "global";
    private static final String DEFAULT_PORT = ":25565";

    private ProfileKey() {}

    public static String forServer(String rawAddress, boolean isLan, String displayName) {
        if (isLan) {
            String normalizedName = normalizeLabel(displayName);
            if (!normalizedName.isEmpty()) {
                return "lan:" + normalizedName;
            }
        }
        String normalized = normalizeServerAddress(rawAddress);
        return normalized.isEmpty() ? GLOBAL : "server:" + normalized;
    }

    public static String forWorld(String rawWorldId) {
        String normalized = normalizeLabel(rawWorldId);
        return normalized.isEmpty() ? GLOBAL : "world:" + normalized;
    }

    public static String normalizeServerAddress(String rawAddress) {
        if (rawAddress == null) {
            return "";
        }
        String trimmed = rawAddress.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return "";
        }
        // InetSocketAddress.toString() can start with a leading slash (e.g. "/127.0.0.1:25565").
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        // Handle IPv6 bracket form: [::1]:25565 -> [::1]
        if (trimmed.startsWith("[")) {
            int close = trimmed.indexOf(']');
            if (close > 0) {
                String host = trimmed.substring(0, close + 1);
                String rest = trimmed.substring(close + 1);
                if (rest.isEmpty() || DEFAULT_PORT.equals(rest) || ":".equals(rest)) {
                    return host;
                }
                return host + rest;
            }
        }
        int firstColon = trimmed.indexOf(':');
        int lastColon = trimmed.lastIndexOf(':');
        if (firstColon > 0 && firstColon == lastColon) {
            String host = stripTrailingDot(trimmed.substring(0, firstColon));
            String port = trimmed.substring(firstColon);
            if (DEFAULT_PORT.equals(port) || ":".equals(port)) {
                return host;
            }
            return host + port;
        }
        return stripTrailingDot(trimmed);
    }

    private static String stripTrailingDot(String host) {
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        return host;
    }

    private static String normalizeLabel(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
