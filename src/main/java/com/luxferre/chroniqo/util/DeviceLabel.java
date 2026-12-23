package com.luxferre.chroniqo.util;

/**
 * Derives a short, human-readable device label from the login User-Agent,
 * e.g. "Chrome · Windows" or "Safari · iOS". No third-party user-agent
 * parser is needed for this coarse classification; unknown agents fall back
 * to a truncated raw string.
 *
 * @author Luxferre86
 * @since 23.12.2026
 */
public final class DeviceLabel {

    private static final int MAX_LENGTH = 120;

    private DeviceLabel() {
    }

    /**
     * Derives a device label from a User-Agent header value.
     *
     * @param userAgent the User-Agent header; may be {@code null} or blank
     * @return a human-readable label such as "Chrome · Windows", a truncated
     *         raw user-agent, or {@code null} if nothing is known
     */
    public static String from(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return null;
        }
        String browser = detectBrowser(userAgent);
        String os = detectOs(userAgent);
        String label = (browser != null && os != null) ? browser + " · " + os
                : browser != null ? browser
                : os;
        if (label == null) {
            label = truncate(userAgent.trim(), MAX_LENGTH);
        }
        return truncate(label, MAX_LENGTH);
    }

    private static String detectBrowser(String userAgent) {
        // Order matters: Edge and Opera are Chromium-based and must win over Chrome.
        if (contains(userAgent, "Edg/") || contains(userAgent, "Edge")) {
            return "Edge";
        }
        if (contains(userAgent, "OPR/") || contains(userAgent, "Opera")) {
            return "Opera";
        }
        if (contains(userAgent, "Firefox")) {
            return "Firefox";
        }
        if (contains(userAgent, "Chrome") || contains(userAgent, "CriOS")) {
            return "Chrome";
        }
        if (contains(userAgent, "Safari")) {
            return "Safari";
        }
        return null;
    }

    private static String detectOs(String userAgent) {
        if (contains(userAgent, "Windows")) {
            return "Windows";
        }
        if (contains(userAgent, "Android")) {
            return "Android";
        }
        if (contains(userAgent, "iPhone") || contains(userAgent, "iPad")) {
            return "iOS";
        }
        if (contains(userAgent, "Mac OS X") || contains(userAgent, "Macintosh")) {
            return "macOS";
        }
        if (contains(userAgent, "CrOS")) {
            return "ChromeOS";
        }
        if (contains(userAgent, "Linux")) {
            return "Linux";
        }
        return null;
    }

    private static boolean contains(String userAgent, String needle) {
        return userAgent.contains(needle);
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
