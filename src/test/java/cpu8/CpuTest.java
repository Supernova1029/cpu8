package cpu8;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CpuTest {

    private static final int A = 0, B = 1, C = 2, D = 3;

    /** Assembles and runs a program (HLT is added at the end). */
    private static Cpu run(String source) {
        Cpu cpu = new Cpu();
        cpu.load(Assembler.assemble(source + "\nHLT").code());
        assertTrue(cpu.run(10_000), "the program should halt");
        return cpu;
    }

    @Test
    void startsEmpty() {
        Cpu cpu = new Cpu();
        assertEquals(0, cpu.pc());
        assertEquals(0xFF, cpu.sp());
        assertEquals(0, cpu.register(A));
        assertFalse(cpu.halted());
    }

    @Test
    void movesValuesBetweenRegisters() {
        Cpu cpu = run("MOV A, #42\nMOV D, A");
        assertEquals(42, cpu.register(D));
    }

    @Test
    void negativeNumbersWrapAround() {
        assertEquals(255, run("MOV A, #-1").register(A));
    }

    @Test
    void loadsAndStoresMemory() {
        Cpu cpu = run("""
                MOV A, #7
                ST [200], A
                LD B, [200]
                MOV C, #201
                ST [C], B
                LD D, [C]
                """);
        assertEquals(7, cpu.memory(200));
        assertEquals(7, cpu.register(B));
        assertEquals(7, cpu.memory(201));
        assertEquals(7, cpu.register(D));
    }

    @Test
    void addSetsCarryWhenPast255() {
        Cpu cpu = run("MOV A, #200\nADD A, #100");
        assertEquals(44, cpu.register(A));
        assertTrue(cpu.carry());
        assertFalse(cpu.zero());
    }

    @Test
    void addToExactly256IsZeroWithCarry() {
        Cpu cpu = run("MOV A, #255\nADD A, #1");
        assertEquals(0, cpu.register(A));
        assertTrue(cpu.carry());
        assertTrue(cpu.zero());
    }

    @Test
    void subtractSetsCarryWhenBelowZero() {
        Cpu cpu = run("MOV A, #3\nSUB A, #5");
        assertEquals(254, cpu.register(A));
        assertTrue(cpu.carry());
        assertTrue(cpu.negative());
    }

    @Test
    void compareSetsFlagsButKeepsTheRegister() {
        Cpu equal = run("MOV A, #9\nCMP A, #9");
        assertTrue(equal.zero());
        assertFalse(equal.carry());
        assertEquals(9, equal.register(A));

        Cpu smaller = run("MOV A, #3\nMOV B, #9\nCMP A, B");
        assertFalse(smaller.zero());
        assertTrue(smaller.carry(), "carry means A < B");
    }

    @Test
    void logicInstructions() {
        assertEquals(0b1000, run("MOV A, #0b1100\nAND A, #0b1010").register(A));
        assertEquals(0b1110, run("MOV A, #0b1100\nOR A, #0b1010").register(A));
        assertEquals(0b0110, run("MOV A, #0b1100\nXOR A, #0b1010").register(A));
        assertEquals(0b11110000, run("MOV A, #0b00001111\nNOT A").register(A));
        assertTrue(run("MOV A, #5\nXOR A, A").zero());
    }

    @Test
    void logicClearsTheCarry() {
        assertFalse(run("MOV A, #255\nADD A, #1\nAND A, A").carry());
    }

    @Test
    void shiftsPushTheOutgoingBitIntoCarry() {
        Cpu left = run("MOV A, #0b10000001\nSHL A");
        assertEquals(0b00000010, left.register(A));
        assertTrue(left.carry());

        Cpu right = run("MOV A, #0b00000011\nSHR A");
        assertEquals(0b00000001, right.register(A));
        assertTrue(right.carry());
    }

    @Test
    void incAndDecWrapAndKeepTheCarry() {
        Cpu cpu = run("MOV A, #255\nADD A, #1\nMOV B, #255\nINC B");
        assertEquals(0, cpu.register(B));
        assertTrue(cpu.zero());
        assertTrue(cpu.carry(), "INC should leave the carry from ADD alone");

        assertEquals(255, run("DEC A").register(A));
    }

    @Test
    void conditionalJumps() {
        Cpu cpu = run("""
                        MOV A, #0
                        CMP A, #0
                        JZ zero
                        MOV B, #1       ; skipped
                zero:   MOV C, #1
                        CMP A, #1
                        JNC skip        ; 0 < 1, so carry is set and this does not jump
                        MOV D, #1
                skip:   NOP
                """);
        assertEquals(0, cpu.register(B));
        assertEquals(1, cpu.register(C));
        assertEquals(1, cpu.register(D));
    }

    @Test
    void loopCountsDown() {
        Cpu cpu = run("""
                        MOV A, #5
                        MOV B, #0
                loop:   ADD B, #2
                        DEC A
                        JNZ loop
                """);
        assertEquals(10, cpu.register(B));
    }

    @Test
    void pushAndPopUseTheStack() {
        Cpu cpu = run("MOV A, #1\nMOV B, #2\nPUSH A\nPUSH B\nPOP C\nPOP D");
        assertEquals(2, cpu.register(C));
        assertEquals(1, cpu.register(D));
        assertEquals(0xFF, cpu.sp());
    }

    @Test
    void callAndReturn() {
        Cpu cpu = run("""
                        CALL double
                        CALL double
                        JMP end
                double: ADD A, #3
                        ADD A, A
                        RET
                end:    NOP
                """);
        assertEquals(18, cpu.register(A)); // (0 + 3) * 2 = 6, then (6 + 3) * 2 = 18
        assertEquals(0xFF, cpu.sp());
    }

    @Test
    void printsNumbersAndCharacters() {
        Cpu cpu = run("MOV A, #42\nOUT A\nMOV B, #'!'\nOUTC B");
        assertEquals("42!", cpu.output());
    }

    @Test
    void stopsAfterMaxStepsInAnEndlessLoop() {
        Cpu cpu = new Cpu();
        cpu.load(Assembler.assemble("loop: JMP loop").code());
        assertFalse(cpu.run(1000));
        assertEquals(1000, cpu.steps());
    }

    @Test
    void doesNothingAfterHalt() {
        Cpu cpu = run("MOV A, #1");
        long steps = cpu.steps();
        cpu.step();
        assertEquals(steps, cpu.steps());
    }

    @Test
    void unknownOpcodeIsAnError() {
        Cpu cpu = new Cpu();
        cpu.load(new int[]{0xEE});
        CpuException e = assertThrows(CpuException.class, cpu::step);
        assertTrue(e.getMessage().contains("0xEE"));
    }

    @Test
    void badRegisterNumberIsAnError() {
        Cpu cpu = new Cpu();
        cpu.load(new int[]{Op.INC.code, 7});
        assertThrows(CpuException.class, cpu::step);
    }

    @Test
    void loadRejectsAProgramThatIsTooBig() {
        assertThrows(IllegalArgumentException.class, () -> new Cpu().load(new int[257]));
    }

    @Test
    void inReadsOneCharacterAtATime() {
        Cpu cpu = new Cpu();
        cpu.load(Assembler.assemble("IN A\nIN B\nHLT").code());
        cpu.setInput("hi");
        cpu.run(100);
        assertEquals('h', cpu.register(A));
        assertEquals('i', cpu.register(B));
        assertFalse(cpu.carry());
    }

    @Test
    void inSetsCarryAndGivesZeroAtTheEndOfTheInput() {
        Cpu cpu = new Cpu();
        cpu.load(Assembler.assemble("MOV A, #9\nIN A\nHLT").code());
        cpu.run(100); // no input was set
        assertEquals(0, cpu.register(A));
        assertTrue(cpu.carry());
        assertTrue(cpu.zero());
    }

    @Test
    void inputIsKeptWhenAProgramIsLoaded() {
        Cpu cpu = new Cpu();
        cpu.setInput("x");
        cpu.load(Assembler.assemble("IN A\nHLT").code());
        cpu.run(100);
        assertEquals('x', cpu.register(A));
    }
}
