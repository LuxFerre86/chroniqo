package com.luxferre.chroniqo.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The service worker and the SPA shell must never be stored by browsers: a
 * cached stale copy breaks service worker installs after deploys, because the
 * frozen {@code Last-Modified} of the reproducible build makes revalidation
 * always answer {@code 304 Not Modified} (issue #121).
 */
@SpringBootTest
class SpaWebConfigCacheHeadersTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void serviceWorkerAndAppShellAreNeverStored() throws Exception {
        for (String path : new String[]{"/sw.js", "/push-sw.js", "/index.html", "/manifest.webmanifest"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", containsString("no-store")));
        }
    }

    @Test
    void fingerprintedAssetsStayCacheableForAYear() throws Exception {
        MvcResult index = mockMvc.perform(get("/index.html")).andExpect(status().isOk()).andReturn();
        Matcher matcher = Pattern.compile("/assets/[A-Za-z0-9._-]+\\.js").matcher(index.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();

        mockMvc.perform(get(matcher.group()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", allOf(containsString("max-age"), containsString("immutable"), not(containsString("no-store")))));
    }
}
