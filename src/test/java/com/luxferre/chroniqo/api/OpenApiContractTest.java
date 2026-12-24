package com.luxferre.chroniqo.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.fail;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Guards the API contract (DEV-1): regenerates the OpenAPI spec served at
 * {@code /v3/api-docs} and compares it with the committed contract file
 * {@code frontend/openapi.json}.
 *
 * <p>The spec writer is configured for deterministic output (sorted keys,
 * pretty print), so the raw response body is byte-stable across runs and can
 * be compared directly against the committed file.
 *
 * <p>A failing test means a backend endpoint or DTO changed without updating
 * the committed contract. The fresh spec is written to the contract file so
 * the change can be reviewed and committed; afterwards the frontend types are
 * regenerated with {@code npm run generate:api-types} (see CONTRIBUTING).
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiContractTest {

    private static final Path CONTRACT_FILE = Path.of("frontend", "openapi.json");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void committedSpecMatchesTheGeneratedSpec() throws Exception {
        String generatedSpec = mockMvc.perform(get("/v3/api-docs").with(user("contract-test")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        // Jackson's pretty printer uses the platform line separator; normalize
        // to LF so the committed contract file is byte-stable across OSes.
        String normalized = generatedSpec.replace("\r\n", "\n").stripTrailing() + "\n";

        if (Files.notExists(CONTRACT_FILE)) {
            writeContract(normalized);
            fail("frontend/openapi.json does not exist yet; the current spec was written there. Review and commit it.");
        }

        String committed = Files.readString(CONTRACT_FILE, StandardCharsets.UTF_8);
        if (!normalized.equals(committed)) {
            writeContract(normalized);
            fail("frontend/openapi.json is out of date - the API contract changed. The fresh spec has been written to"
                    + " frontend/openapi.json: review the diff, commit it and regenerate the frontend types with"
                    + " `npm run generate:api-types`. First difference at " + firstDifference(committed, normalized));
        }
    }

    /**
     * Builds a short diagnostic for the first difference between the committed
     * and the generated spec, so a failing contract test can be triaged
     * without re-running the build.
     *
     * @param committed the committed contract file content
     * @param generated the freshly generated spec
     * @return a one-line description of the first differing position
     */
    private static String firstDifference(String committed, String generated) {
        int limit = Math.min(committed.length(), generated.length());
        for (int i = 0; i < limit; i++) {
            if (committed.charAt(i) != generated.charAt(i)) {
                return "position " + i + ": committed='" + snippet(committed, i) + "', generated='" + snippet(generated, i) + "'";
            }
        }
        return "committed length " + committed.length() + " vs generated length " + generated.length();
    }

    /**
     * Returns a printable excerpt of the string around the given position.
     *
     * @param text     the text to excerpt
     * @param position the center position of the excerpt
     * @return the excerpt with newlines replaced for a single-line message
     */
    private static String snippet(String text, int position) {
        int from = Math.max(0, position - 40);
        int to = Math.min(text.length(), position + 40);
        return text.substring(from, to).replace("\n", "\\n");
    }

    /**
     * Writes the spec to the committed contract file.
     *
     * @param spec the deterministic spec text including the trailing newline
     * @throws IOException when the file cannot be written
     */
    private void writeContract(String spec) throws IOException {
        Files.createDirectories(CONTRACT_FILE.getParent());
        Files.writeString(CONTRACT_FILE, spec, StandardCharsets.UTF_8);
    }
}
