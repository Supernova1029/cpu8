package cpu8;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The step debugger, fed with typed commands. */
class MainTest {

    /** Steps through countdown.asm with the given commands, one per line, and returns what it printed. */
    private static String step(String... commands) throws IOException {
        return stepThrough("countdown.asm", commands);
    }

    private static String stepThrough(String file, String... commands) throws IOException {
        Program program = Assembler.assemble(Files.readString(Path.of("examples", file)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new Main(new PrintStream(bytes, true, StandardCharsets.UTF_8))
                .step(program, new BufferedReader(new StringReader(String.join("\n", commands))));
        return bytes.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** Runs an example with this text as its input, and returns what it printed. */
    private static String run(String file, String input) throws IOException {
        Program program = Assembler.assemble(Files.readString(Path.of("examples", file)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new Main(new PrintStream(bytes, true, StandardCharsets.UTF_8))
                .run(program, new ByteArrayInputStream(input.getBytes(StandardCharsets.ISO_8859_1)));
        return bytes.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void stopsAtABreakpointEachTimeAround() throws IOException {
        String out = step("b loop", "c", "c", "q");
        assertTrue(out.contains("Breakpoint set at 06 (loop)."), out);
        // The first c reaches the loop, the second one goes around it once and prints 10
        assertTrue(out.contains("Stopped at the breakpoint at 06 (loop).\nA=0A"), out);
        assertTrue(out.contains("Stopped at the breakpoint at 06 (loop).\noutput: 10 \nA=09"), out);
    }

    @Test
    void continuesToTheEndWhenTheBreakpointIsRemoved() throws IOException {
        String out = step("b 0x06", "b loop", "b", "c");
        assertTrue(out.contains("Breakpoint removed at 06 (loop)."), out);
        assertTrue(out.contains("No breakpoints."), out);
        assertTrue(out.contains("output: 10 9 8 7 6 5 4 3 2 1 \\n"), out);
        assertTrue(out.contains("Halted after 45 instructions."), out);
    }

    @Test
    void listsBreakpoints() throws IOException {
        String out = step("b 3", "b loop", "b", "q");
        assertTrue(out.contains("Breakpoints: 03, 06 (loop)"), out);
    }

    @Test
    void refusesAddressesWhereNoInstructionStarts() throws IOException {
        String out = step("b 0x04", "b nowhere", "b 300", "q");
        assertTrue(out.contains("No instruction starts at 04."), out);
        assertTrue(out.contains("There is no label called 'nowhere'."), out);
        assertTrue(out.contains("Addresses go from 0x00 to 0xFF."), out);
    }

    @Test
    void runReadsInputAndPrintsTheOutputOnce() throws IOException {
        String out = run("greet.asm", "Ada\r\n");
        // the question is printed before the program waits, and not printed again at the end
        assertTrue(out.startsWith("What is your name? Hello, Ada!\n----\n"), out);
        assertEquals(out.indexOf("What is"), out.lastIndexOf("What is"), out);
    }

    @Test
    void stepAsksForInputWhenTheProgramReadsIt() throws IOException {
        String out = stepThrough("greet.asm", "r", "Ada");
        assertTrue(out.contains("output: What is your name? \nThe program reads input."), out);
        assertTrue(out.contains("output: Hello, Ada!\\n"), out);
        assertTrue(out.contains("Halted after"), out);
    }

    @Test
    void anEmptyLineEndsTheInputInStep() throws IOException {
        String out = stepThrough("greet.asm", "r", "");
        assertTrue(out.contains("output: Hello, !\\n"), out);
    }
}
