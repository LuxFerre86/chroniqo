package com.luxferre.chroniqo.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeviceLabelTest {

    @Test
    void from_chromeOnWindows() {
        assertThat(DeviceLabel.from("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"))
                .isEqualTo("Chrome · Windows");
    }

    @Test
    void from_firefoxOnLinux() {
        assertThat(DeviceLabel.from("Mozilla/5.0 (X11; Linux x86_64; rv:109.0) Gecko/20100101 Firefox/121.0"))
                .isEqualTo("Firefox · Linux");
    }

    @Test
    void from_safariOnIos() {
        assertThat(DeviceLabel.from("Mozilla/5.0 (iPhone; CPU iPhone OS 17_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.1 Mobile/15E148 Safari/604.1"))
                .isEqualTo("Safari · iOS");
    }

    @Test
    void from_safariOnMacos() {
        assertThat(DeviceLabel.from("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"))
                .isEqualTo("Safari · macOS");
    }

    @Test
    void from_edgeBeatsChrome() {
        assertThat(DeviceLabel.from("Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Edg/120.0.0.0"))
                .isEqualTo("Edge · Windows");
    }

    @Test
    void from_chromeOnAndroid() {
        assertThat(DeviceLabel.from("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"))
                .isEqualTo("Chrome · Android");
    }

    @Test
    void from_unknownAgent_fallsBackToTruncatedRawValue() {
        String exotic = "MyVeryOwnBrowser/1.0 (" + "x".repeat(300) + ")";

        String label = DeviceLabel.from(exotic);

        assertThat(label).startsWith("MyVeryOwnBrowser/1.0").hasSize(120);
    }

    @Test
    void from_blank_returnsNull() {
        assertThat(DeviceLabel.from(null)).isNull();
        assertThat(DeviceLabel.from("  ")).isNull();
    }
}
