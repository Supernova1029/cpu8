package cpu8;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs every program in the examples folder and checks what it prints. */
class ExamplesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "hello.asm     |            | Hello from cpu8!\\n",
            "countdown.asm |            | 10 9 8 7 6 5 4 3 2 1 \\n",
            "fibonacci.asm |            | 0 1 1 2 3 5 8 13 21 34 55 89 144 233\\n",
            "multiply.asm  |            | 132\\n",
            "greet.asm     | Ada\\nLuna | What is your name? Hello, Ada!\\n",
            "greet.asm     | Ada        | What is your name? Hello, Ada!\\n",
    })
    void printsTheRightThing(String file, String input, String expected) throws IOException {
        Program program = Assembler.assemble(Files.readString(Path.of("examples", file)));
        Cpu cpu = new Cpu();
        cpu.load(program.code());
        cpu.setInput(input == null ? "" : input.replace("\\n", "\n"));

        assertTrue(cpu.run(Main.MAX_STEPS), file + " should halt");
        assertEquals(expected.replace("\\n", "\n"), cpu.output());
    }
}
