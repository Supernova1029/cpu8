package cpu8;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DisassemblerTest {

    /** An example of each operand kind, written the way the disassembler writes it. */
    private static String example(Operand kind, int position) {
        return switch (kind) {
            case REG -> position == 0 ? "B" : "D";
            case PTR -> "[C]";
            case IMM -> "#42";
            case ADDR -> "0x1F";
            case MEM -> "[0x80]";
        };
    }

    @ParameterizedTest
    @EnumSource(Op.class)
    void everyInstructionComesBackAsItWasWritten(Op op) {
        StringBuilder text = new StringBuilder(op.mnemonic);
        for (int i = 0; i < op.operands.length; i++) {
            text.append(i == 0 ? " " : ", ").append(example(op.operands[i], i));
        }
        int[] code = Assembler.assemble(text.toString()).code();

        assertEquals(op.code, code[0]);
        assertEquals(text.toString(), Disassembler.instructionAt(a -> a < code.length ? code[a] : 0, 0));
        assertEquals(op.size(), Disassembler.sizeAt(a -> code[a], 0));
    }

    @Test
    void unknownOpcodeIsShownAsData() {
        assertEquals("DB 0xEE", Disassembler.instructionAt(a -> 0xEE, 0));
    }
}
