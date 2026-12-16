package cpu8;

/** The kinds of operand an instruction can take. Each one is stored as one byte after the opcode. */
public enum Operand {
    /** A register: A, B, C or D. */
    REG("reg"),
    /** A number written with #, such as #5 or #'a'. */
    IMM("#value"),
    /** An address to jump to, usually a label. */
    ADDR("address"),
    /** The byte in memory at an address, such as [100] or [data]. */
    MEM("[address]"),
    /** The byte in memory at the address held in a register, such as [B]. */
    PTR("[reg]");

    final String usage;

    Operand(String usage) {
        this.usage = usage;
    }
}
