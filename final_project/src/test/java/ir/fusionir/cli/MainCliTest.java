package ir.fusionir.cli;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainCliTest {

    @Test
    void helpAndInvalidCommandsReturnExpectedExitCodes() {
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();

        int helpCode = Main.execute(new String[]{"--help"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        assertEquals(0, helpCode);
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("FusionIR"));

        err.reset();
        int unknownCode = Main.execute(new String[]{"unknown"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        assertEquals(2, unknownCode);

        err.reset();
        int missingArgCode = Main.execute(new String[]{"run", "--config", "a.properties"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        assertEquals(2, missingArgCode);
    }
}
