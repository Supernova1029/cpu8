package cpu8;

/**
 * The cpu8 processor: four 8-bit registers, 256 bytes of memory, a stack and three flags.
 *
 * <ul>
 *   <li>Z (zero): the last result was 0</li>
 *   <li>C (carry): an addition went past 255, a subtraction went below 0,
 *       or a shift pushed out a 1</li>
 *   <li>N (negative): bit 7 of the last result is 1</li>
 * </ul>
 *
 * The stack starts at address 0xFF and grows down.
 */
public final class Cpu {

    /** Where IN gets its characters from. */
    @FunctionalInterface
    public interface Input {
        /** The next byte, from 0 to 255, or -1 when there is no more input. */
        int read();
    }

    public static final int MEMORY_SIZE = 256;
    public static final String[] REGISTER_NAMES = {"A", "B", "C", "D"};

    private final int[] memory = new int[MEMORY_SIZE];
    private final int[] registers = new int[REGISTER_NAMES.length];
    private final StringBuilder output = new StringBuilder();
    private Input input = () -> -1;
    private int pc;
    private int sp;
    private boolean zero, carry, negative, halted;
    private long steps;

    public Cpu() {
        reset();
    }

    /** Clears everything, then copies the program to address 0. */
    public void load(int[] program) {
        if (program.length > MEMORY_SIZE) {
            throw new IllegalArgumentException("program is " + program.length + " bytes, the most is " + MEMORY_SIZE);
        }
        reset();
        for (int i = 0; i < program.length; i++) memory[i] = program[i] & 0xFF;
    }

    /** Sets where IN reads from. It is kept by load and reset. With none, IN always finds the end of the input. */
    public void setInput(Input input) {
        this.input = input;
    }

    /** Lets IN read the characters of this text, one by one. */
    public void setInput(String text) {
        int[] next = {0};
        setInput(() -> next[0] < text.length() ? text.charAt(next[0]++) & 0xFF : -1);
    }

    public void reset() {
        java.util.Arrays.fill(memory, 0);
        java.util.Arrays.fill(registers, 0);
        output.setLength(0);
        pc = 0;
        sp = 0xFF;
        zero = carry = negative = halted = false;
        steps = 0;
    }

    /**
     * Runs until HLT, or until maxSteps instructions have run.
     *
     * @return true if the program halted, false if it ran out of steps
     */
    public boolean run(long maxSteps) {
        while (!halted && steps < maxSteps) step();
        return halted;
    }

    /** Runs one instruction. Does nothing after HLT. */
    public void step() {
        if (halted) return;
        int start = pc;
        int code = fetch();
        Op op = Op.byCode(code);
        if (op == null) throw new CpuException(String.format("unknown opcode 0x%02X at address 0x%02X", code, start));

        int[] args = new int[op.operands.length];
        for (int i = 0; i < args.length; i++) {
            args[i] = fetch();
            if (op.operands[i] == Operand.REG || op.operands[i] == Operand.PTR) {
                if (args[i] >= registers.length) {
                    throw new CpuException(String.format("no register number %d (at address 0x%02X)", args[i], start));
                }
            }
        }
        execute(op, args);
        steps++;
    }

    private int fetch() {
        int value = memory[pc];
        pc = (pc + 1) & 0xFF;
        return value;
    }

    private void execute(Op op, int[] a) {
        switch (op) {
            case NOP -> { }
            case HLT -> halted = true;

            case MOV_RR, MOV_RI -> registers[a[0]] = source(op, a);
            case LD_RM -> registers[a[0]] = memory[a[1]];
            case LD_RP -> registers[a[0]] = memory[registers[a[1]]];
            case ST_MR -> memory[a[0]] = registers[a[1]];
            case ST_PR -> memory[registers[a[0]]] = registers[a[1]];

            case ADD_RR, ADD_RI -> registers[a[0]] = add(registers[a[0]], source(op, a));
            case SUB_RR, SUB_RI -> registers[a[0]] = subtract(registers[a[0]], source(op, a));
            case CMP_RR, CMP_RI -> subtract(registers[a[0]], source(op, a));
            case AND_RR, AND_RI -> registers[a[0]] = logic(registers[a[0]] & source(op, a));
            case OR_RR, OR_RI -> registers[a[0]] = logic(registers[a[0]] | source(op, a));
            case XOR_RR, XOR_RI -> registers[a[0]] = logic(registers[a[0]] ^ source(op, a));
            case NOT -> registers[a[0]] = logic(~registers[a[0]] & 0xFF);

            // INC and DEC leave the carry flag alone, so a loop counter does not disturb it
            case INC -> registers[a[0]] = setZeroAndNegative((registers[a[0]] + 1) & 0xFF);
            case DEC -> registers[a[0]] = setZeroAndNegative((registers[a[0]] - 1) & 0xFF);
            case SHL -> {
                carry = (registers[a[0]] & 0x80) != 0;
                registers[a[0]] = setZeroAndNegative((registers[a[0]] << 1) & 0xFF);
            }
            case SHR -> {
                carry = (registers[a[0]] & 0x01) != 0;
                registers[a[0]] = setZeroAndNegative(registers[a[0]] >> 1);
            }

            case JMP -> pc = a[0];
            case JZ -> { if (zero) pc = a[0]; }
            case JNZ -> { if (!zero) pc = a[0]; }
            case JC -> { if (carry) pc = a[0]; }
            case JNC -> { if (!carry) pc = a[0]; }
            case JN -> { if (negative) pc = a[0]; }

            case PUSH -> push(registers[a[0]]);
            case POP -> registers[a[0]] = pop();
            case CALL -> {
                push(pc); // pc already points at the next instruction
                pc = a[0];
            }
            case RET -> pc = pop();

            case OUT -> output.append(registers[a[0]]);
            case OUTC -> output.append((char) registers[a[0]]);
            case IN -> {
                int value = input.read();
                carry = value < 0; // C set means the input has ended, and the register gets 0
                registers[a[0]] = setZeroAndNegative(value < 0 ? 0 : value & 0xFF);
            }
        }
    }

    /** The second operand's value: a register or a number. */
    private int source(Op op, int[] a) {
        return op.operands[1] == Operand.REG ? registers[a[1]] : a[1];
    }

    private int add(int x, int y) {
        int result = x + y;
        carry = result > 0xFF;
        return setZeroAndNegative(result & 0xFF);
    }

    private int subtract(int x, int y) {
        carry = x < y;
        return setZeroAndNegative((x - y) & 0xFF);
    }

    private int logic(int result) {
        carry = false;
        return setZeroAndNegative(result);
    }

    private int setZeroAndNegative(int value) {
        zero = value == 0;
        negative = (value & 0x80) != 0;
        return value;
    }

    private void push(int value) {
        memory[sp] = value;
        sp = (sp - 1) & 0xFF;
    }

    private int pop() {
        sp = (sp + 1) & 0xFF;
        return memory[sp];
    }

    public int register(int index) { return registers[index]; }
    public int memory(int address) { return memory[address & 0xFF]; }
    public int pc() { return pc; }
    public int sp() { return sp; }
    public boolean zero() { return zero; }
    public boolean carry() { return carry; }
    public boolean negative() { return negative; }
    public boolean halted() { return halted; }
    public long steps() { return steps; }
    public String output() { return output.toString(); }

    /** For example "A=05 B=00 C=00 D=00  SP=FF  flags: Z c n" (capital = set). */
    public String describe() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < registers.length; i++) {
            text.append(String.format("%s=%02X ", REGISTER_NAMES[i], registers[i]));
        }
        text.append(String.format(" SP=%02X  flags: %s %s %s", sp,
                zero ? "Z" : "z", carry ? "C" : "c", negative ? "N" : "n"));
        return text.toString();
    }
}
