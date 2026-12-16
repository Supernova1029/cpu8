package cpu8;

import java.util.function.IntUnaryOperator;

/** Turns the bytes at an address back into assembly text, for the debugger and listings. */
public final class Disassembler {

    private Disassembler() {}

    /** The instruction that starts at this address, such as "MOV A, #5". */
    public static String instructionAt(IntUnaryOperator memory, int address) {
        int code = memory.applyAsInt(address & 0xFF);
        Op op = Op.byCode(code);
        if (op == null) return String.format("DB 0x%02X", code);

        StringBuilder text = new StringBuilder(op.mnemonic);
        for (int i = 0; i < op.operands.length; i++) {
            int value = memory.applyAsInt((address + 1 + i) & 0xFF);
            text.append(i == 0 ? " " : ", ").append(operand(op.operands[i], value));
        }
        return text.toString();
    }

    /** How many bytes the instruction at this address takes (1 for an unknown opcode). */
    public static int sizeAt(IntUnaryOperator memory, int address) {
        Op op = Op.byCode(memory.applyAsInt(address & 0xFF));
        return op == null ? 1 : op.size();
    }

    private static String operand(Operand kind, int value) {
        return switch (kind) {
            case REG -> register(value);
            case PTR -> "[" + register(value) + "]";
            case IMM -> "#" + value;
            case ADDR -> String.format("0x%02X", value);
            case MEM -> String.format("[0x%02X]", value);
        };
    }

    private static String register(int index) {
        return index < Cpu.REGISTER_NAMES.length ? Cpu.REGISTER_NAMES[index] : "?";
    }
}
