package com.luxferre.chroniqo.service.push;

/**
 * Builds the JSON payload carried by every Web Push message.
 *
 * @author Luxferre86
 * @since 20.12.2026
 */
final class PushPayload {

    private static final String TARGET_URL = "/";

    private PushPayload() {
    }

    /**
     * Builds the payload with the given title and body; clicking the
     * notification opens the dashboard.
     */
    static String of(String title, String body) {
        return "{\"title\":\"" + escape(title) + "\",\"body\":\"" + escape(body)
                + "\",\"url\":\"" + TARGET_URL + "\"}";
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
