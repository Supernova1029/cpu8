package cpu8;

import java.util.Arrays;
import java.util.stream.Collectors;

import static cpu8.Operand.*;

/**
 * Every instruction cpu8 knows, with its opcode and operands.
 * The assembler, the CPU and the disassembler all read this one table.
 */
public enum Op {
    NOP(0x00, "NOP"),
    HLT(0x01, "HLT"),

    MOV_RR(0x10, "MOV", REG, REG),
    MOV_RI(0x11, "MOV", REG, IMM),
    LD_RM(0x12, "LD", REG, MEM),
    LD_RP(0x13, "LD", REG, PTR),
    ST_MR(0x14, "ST", MEM, REG),
    ST_PR(0x15, "ST", PTR, REG),

    ADD_RR(0x20, "ADD", REG, REG),
    ADD_RI(0x21, "ADD", REG, IMM),
    SUB_RR(0x22, "SUB", REG, REG),
    SUB_RI(0x23, "SUB", REG, IMM),
    AND_RR(0x24, "AND", REG, REG),
    AND_RI(0x25, "AND", REG, IMM),
    OR_RR(0x26, "OR", REG, REG),
    OR_RI(0x27, "OR", REG, IMM),
    XOR_RR(0x28, "XOR", REG, REG),
    XOR_RI(0x29, "XOR", REG, IMM),
    CMP_RR(0x2A, "CMP", REG, REG),
    CMP_RI(0x2B, "CMP", REG, IMM),

    INC(0x30, "INC", REG),
    DEC(0x31, "DEC", REG),
    NOT(0x32, "NOT", REG),
    SHL(0x33, "SHL", REG),
    SHR(0x34, "SHR", REG),

    JMP(0x40, "JMP", ADDR),
    JZ(0x41, "JZ", ADDR),
    JNZ(0x42, "JNZ", ADDR),
    JC(0x43, "JC", ADDR),
    JNC(0x44, "JNC", ADDR),
    JN(0x45, "JN", ADDR),

    PUSH(0x50, "PUSH", REG),
    POP(0x51, "POP", REG),
    CALL(0x52, "CALL", ADDR),
    RET(0x53, "RET"),

    OUT(0x60, "OUT", REG),
    OUTC(0x61, "OUTC", REG),
    IN(0x62, "IN", REG);

    private static final Op[] BY_CODE = new Op[256];

    static {
        for (Op op : values()) BY_CODE[op.code] = op;
    }

    public final int code;
    public final String mnemonic;
    final Operand[] operands;

    Op(int code, String mnemonic, Operand... operands) {
        this.code = code;
        this.mnemonic = mnemonic;
        this.operands = operands;
    }

    /** Size in bytes: the opcode and one byte per operand. */
    public int size() {
        return 1 + operands.length;
    }

    /** The instruction with this opcode, or null if there is none. */
    static Op byCode(int code) {
        return BY_CODE[code & 0xFF];
    }

    static Op find(String mnemonic, Operand[] kinds) {
        for (Op op : values()) {
            if (op.mnemonic.equals(mnemonic) && Arrays.equals(op.operands, kinds)) return op;
        }
        return null;
    }

    static boolean isMnemonic(String word) {
        for (Op op : values()) {
            if (op.mnemonic.equals(word)) return true;
        }
        return false;
    }

    /** How to write it, for example "MOV reg, #value". */
    String usage() {
        if (operands.length == 0) return mnemonic;
        return mnemonic + " " + Arrays.stream(operands).map(o -> o.usage).collect(Collectors.joining(", "));
    }
}
