package cpu8;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class AssemblerTest {

    private static int[] code(String source) {
        return Assembler.assemble(source).code();
    }

    private static AssemblyException error(String source) {
        return assertThrows(AssemblyException.class, () -> Assembler.assemble(source));
    }

    @Test
    void encodesAnInstructionAndItsOperands() {
        assertArrayEquals(new int[]{0x11, 0, 5}, code("MOV A, #5"));
        assertArrayEquals(new int[]{0x10, 3, 1}, code("MOV D, B"));
        assertArrayEquals(new int[]{0x13, 2, 1}, code("LD C, [B]"));
        assertArrayEquals(new int[]{0x14, 100, 0}, code("ST [100], A"));
        assertArrayEquals(new int[]{0x01}, code("HLT"));
    }

    @Test
    void ignoresCaseCommentsAndBlankLines() {
        assertArrayEquals(code("MOV A, #5\nHLT"), code("""
                ; a comment

                  mov a, #5   ; another one
                hlt
                """));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "#10    | 10",
            "#0x1F  | 31",
            "#0b101 | 5",
            "#-1    | 255",
            "#255   | 255",
            "#'a'   | 97",
            "#'\\n' | 10",
            "#';'   | 59",
            "#','   | 44",
    })
    void readsNumbersAndCharacters(String operand, int expected) {
        assertEquals(expected, code("MOV A, " + operand)[2]);
    }

    @Test
    void labelsCanBeUsedBeforeTheyAreDefined() {
        int[] code = code("""
                start:  JMP end     ; 0x00, 2 bytes
                        NOP         ; 0x02
                end:    JMP start   ; 0x03
                """);
        assertArrayEquals(new int[]{0x40, 3, 0x00, 0x40, 0}, code);
    }

    @Test
    void aLabelCanBeAnImmediateValue() {
        Program program = Assembler.assemble("MOV B, #text\nHLT\ntext: DB 1");
        assertEquals(4, program.labels().get("text"));
        assertEquals(4, program.code()[2]);
    }

    @Test
    void dbWritesNumbersStringsAndCharacters() {
        assertArrayEquals(new int[]{'h', 'i', '\n', 0, 0xFF, 'x', '"'}, code("DB \"hi\\n\", 0, 255, 'x', '\"'"));
    }

    @Test
    void dbStringsCanHoldCommasAndSemicolons() {
        assertArrayEquals(new int[]{'a', ',', ';', 'b'}, code("DB \"a,;b\" ; comment"));
    }

    @Test
    void remembersWhichLineEachAddressCameFrom() {
        Program program = Assembler.assemble("; comment\nMOV A, #1\n\nloop: JMP loop\ndata: DB 1, 2");
        assertEquals(2, program.lineAt(0));
        assertEquals(4, program.lineAt(3));
        assertEquals(5, program.lineAt(5));
        assertTrue(program.isData(5));
        assertFalse(program.isData(3));
        assertEquals("loop: JMP loop", program.sourceLine(4));
    }

    /* ---------------- Mistakes ---------------- */

    @Test
    void unknownInstruction() {
        AssemblyException e = error("NOP\nMOVE A, #1");
        assertEquals(2, e.line);
        assertTrue(e.getMessage().contains("MOVE"));
    }

    @Test
    void wrongOperandsSaysHowToWriteIt() {
        AssemblyException e = error("MOV A, [100]");
        assertTrue(e.getMessage().contains("MOV reg, #value"), e.getMessage());
        assertTrue(e.getMessage().contains("LD or ST"), e.getMessage());
    }

    @Test
    void missingOperand() {
        assertTrue(error("JMP").getMessage().contains("JMP address"));
        assertTrue(error("MOV A,").getMessage().contains("missing"));
    }

    @Test
    void unknownLabel() {
        assertTrue(error("JMP nowhere").getMessage().contains("nowhere"));
    }

    @Test
    void labelDefinedTwice() {
        AssemblyException e = error("x: NOP\nx: NOP");
        assertEquals(2, e.line);
    }

    @Test
    void labelCannotBeARegisterOrInstruction() {
        error("a: NOP");
        error("jmp: NOP");
    }

    @Test
    void valueTooBig() {
        assertTrue(error("MOV A, #256").getMessage().contains("does not fit"));
        error("MOV A, #-129");
    }

    @Test
    void notANumber() {
        assertTrue(error("MOV A, #12x").getMessage().contains("12x"));
    }

    @Test
    void unclosedString() {
        error("DB \"oops");
    }

    @Test
    void programTooBig() {
        AssemblyException e = error("DB 0\n".repeat(257));
        assertEquals(257, e.line);
    }

    @Test
    void aProgramCanFillAllOfMemory() {
        assertEquals(256, code("DB 0\n".repeat(256)).length);
    }
}
