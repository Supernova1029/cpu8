package cpu8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The cpu8 command: run, step through or list an assembly program. */
public final class Main {

    /** Stops a program that never reaches HLT. */
    static final long MAX_STEPS = 1_000_000;

    private static final String USAGE = String.join("\n",
            "Usage:",
            "  cpu8 run  <file.asm>   run the program, then show the registers",
            "  cpu8 step <file.asm>   run the program one instruction at a time",
            "  cpu8 asm  <file.asm>   show the machine code next to the source");

    private final PrintStream out;

    Main(PrintStream out) {
        this.out = out;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.out.println(USAGE);
            System.exit(args.length == 0 ? 0 : 2);
        }
        Main main = new Main(System.out);
        try {
            Program program = Assembler.assemble(Files.readString(Path.of(args[1]), StandardCharsets.UTF_8));
            switch (args[0]) {
                case "run" -> main.run(program);
                case "step" -> main.step(program, new BufferedReader(new InputStreamReader(System.in)));
                case "asm" -> main.listing(program);
                default -> {
                    System.out.println("Unknown command '" + args[0] + "'.\n\n" + USAGE);
                    System.exit(2);
                }
            }
        } catch (NoSuchFileException e) {
            System.err.println("cpu8: cannot find " + e.getFile());
            System.exit(1);
        } catch (AssemblyException | CpuException e) {
            System.err.println("cpu8: " + e.getMessage());
            System.exit(1);
        }
    }

    /* ---------------- run ---------------- */

    private void run(Program program) {
        Cpu cpu = new Cpu();
        cpu.load(program.code());
        boolean halted = cpu.run(MAX_STEPS);

        String output = cpu.output();
        out.print(output);
        if (!output.isEmpty() && !output.endsWith("\n")) out.println();
        out.println("----");
        if (halted) out.println("Halted after " + cpu.steps() + " instructions.");
        else out.println("Stopped after " + MAX_STEPS + " instructions without reaching HLT. Is there an endless loop?");
        out.println(cpu.describe());
    }

    /* ---------------- step ---------------- */

    void step(Program program, BufferedReader in) throws IOException {
        Cpu cpu = new Cpu();
        cpu.load(program.code());
        out.println("Enter: next instruction   c: continue to a breakpoint   r: run to the end");
        out.println("b <label or address>: set or remove a breakpoint   b: list them   m: memory   q: quit");
        out.println();
        out.println(cpu.describe());

        Set<Integer> breakpoints = new TreeSet<>();
        int shown = 0; // how much of the output is already printed
        while (!cpu.halted()) {
            out.print(String.format("%02X  %-22s %s  > ", cpu.pc(),
                    Disassembler.instructionAt(cpu::memory, cpu.pc()), sourceOf(program, cpu.pc())));
            out.flush();
            String command = in.readLine();
            if (command == null) return;
            command = command.trim();
            if (command.equalsIgnoreCase("q")) return;

            if (command.equalsIgnoreCase("b") || command.regionMatches(true, 0, "b ", 0, 2)) {
                breakpoint(program, command.substring(1).trim(), breakpoints);
                continue;
            }
            switch (command.toLowerCase()) {
                case "r" -> cpu.run(MAX_STEPS);
                case "c" -> continueToBreakpoint(cpu, program, breakpoints);
                case "m" -> {
                    memory(cpu);
                    continue;
                }
                default -> cpu.step();
            }
            String output = cpu.output();
            if (output.length() > shown) {
                out.println("output: " + output.substring(shown).replace("\n", "\\n"));
                shown = output.length();
            }
            out.println(cpu.describe());
        }
        out.println("Halted after " + cpu.steps() + " instructions.");
    }

    /** Runs at least one instruction, then stops at the next breakpoint or at HLT. */
    private void continueToBreakpoint(Cpu cpu, Program program, Set<Integer> breakpoints) {
        long limit = cpu.steps() + MAX_STEPS;
        do cpu.step(); while (!cpu.halted() && !breakpoints.contains(cpu.pc()) && cpu.steps() < limit);

        if (cpu.halted()) return;
        if (breakpoints.contains(cpu.pc())) out.println("Stopped at the breakpoint at " + name(cpu.pc(), program) + ".");
        else out.println("Stopped after " + MAX_STEPS + " instructions without reaching a breakpoint or HLT.");
    }

    /** Handles "b": lists the breakpoints, or sets or removes one at a label or address. */
    private void breakpoint(Program program, String target, Set<Integer> breakpoints) {
        if (target.isEmpty()) {
            if (breakpoints.isEmpty()) {
                out.println("No breakpoints. Set one with b <label or address>.");
            } else {
                out.println("Breakpoints: " + String.join(", ",
                        breakpoints.stream().map(a -> name(a, program)).toList()));
            }
            return;
        }
        Integer address = program.labels().get(target);
        if (address == null) address = parseAddress(target);
        if (address == null) {
            out.println(Character.isDigit(target.charAt(0))
                    ? "Addresses go from 0x00 to 0xFF."
                    : "There is no label called '" + target + "'. Use a label name or an address such as 0x0A.");
            return;
        }
        if (program.lineAt(address) == 0 || program.isData(address)) {
            out.println(String.format("No instruction starts at %02X.", address));
            return;
        }
        if (breakpoints.remove(address)) {
            out.println("Breakpoint removed at " + name(address, program) + ".");
        } else {
            breakpoints.add(address);
            out.println("Breakpoint set at " + name(address, program) + ".");
        }
    }

    /** "05 (loop)" if a label points at the address, otherwise "05". */
    private static String name(int address, Program program) {
        String text = String.format("%02X", address);
        for (Map.Entry<String, Integer> label : program.labels().entrySet()) {
            if (label.getValue() == address) return text + " (" + label.getKey() + ")";
        }
        return text;
    }

    /** A decimal or 0x hex address from 0 to 255, or null. */
    private static Integer parseAddress(String text) {
        try {
            int value = text.regionMatches(true, 0, "0x", 0, 2)
                    ? Integer.parseInt(text.substring(2), 16)
                    : Integer.parseInt(text);
            return value >= 0 && value < Cpu.MEMORY_SIZE ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String sourceOf(Program program, int address) {
        int line = program.lineAt(address);
        return line == 0 ? "" : "(line " + line + ": " + program.sourceLine(line).trim() + ")";
    }

    private void memory(Cpu cpu) {
        out.println("     " + String.join(" ", java.util.stream.IntStream.range(0, 16)
                .mapToObj(i -> String.format("_%X", i)).toList()));
        // The stack grows down from 0xFF, so its top value is just above SP
        int top = cpu.sp() == 0xFF ? -1 : cpu.sp() + 1;
        for (int row = 0; row < Cpu.MEMORY_SIZE; row += 16) {
            StringBuilder line = new StringBuilder(String.format("%02X   ", row));
            for (int col = 0; col < 16; col++) {
                int address = row + col;
                line.append(String.format("%02X", cpu.memory(address)));
                line.append(address == cpu.pc() ? '<' : address == top ? '*' : ' ');
            }
            out.println(line.toString().stripTrailing());
        }
        out.println("< next instruction (PC)   * top of the stack" + (top < 0 ? " (the stack is empty)" : ""));
    }

    /* ---------------- asm ---------------- */

    private void listing(Program program) {
        int[] code = program.code();
        int address = 0;
        while (address < code.length) {
            int line = program.lineAt(address);
            int size;
            if (program.isData(address)) {
                // the DB line goes up to the next line that makes bytes
                size = 1;
                while (address + size < code.length && program.lineAt(address + size) == 0) size++;
            } else {
                size = Disassembler.sizeAt(a -> a < code.length ? code[a] : 0, address);
            }
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < size; i++) {
                if (i == 8) {
                    hex.append("...");
                    break;
                }
                hex.append(String.format("%02X ", code[address + i]));
            }
            String source = program.sourceLine(line).trim();
            out.println(String.format("%02X  %-26s %s", address, hex.toString().trim(), source));
            address += size;
        }
        out.println(code.length + " bytes");
    }
}
