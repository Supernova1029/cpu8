# cpu8

[![Build](https://github.com/Supernova1029/cpu8/actions/workflows/build.yml/badge.svg)](https://github.com/Supernova1029/cpu8/actions/workflows/build.yml)
[![MIT license](https://img.shields.io/github/license/Supernova1029/cpu8)](LICENSE)

A small 8-bit CPU, made up from scratch, with an assembler and a step-by-step debugger for the terminal. Written in Java.

It is a way to see how a computer works at the lowest level: write a few lines of assembly, then watch the registers and memory change one instruction at a time. This program counts down from 10:

```asm
        MOV A, #10
        MOV C, #' '
loop:   OUT A               ; print A as a number
        OUTC C              ; and a space after it
        DEC A               ; DEC sets the Z flag when A reaches 0
        JNZ loop
        MOV C, #'\n'
        OUTC C
        HLT
```

Running it prints the numbers, then the state of the CPU at the end:

```
$ java -jar target/cpu8.jar run examples/countdown.asm
10 9 8 7 6 5 4 3 2 1
----
Halted after 45 instructions.
A=00 B=00 C=0A D=00  SP=FF  flags: Z c n
```

## Run it

You need a JDK, version 17 or newer ([Adoptium](https://adoptium.net) has a free one), and [Maven](https://maven.apache.org/install.html). Check that both work with `java -version` and `mvn -version`.

```
git clone https://github.com/Supernova1029/cpu8.git
cd cpu8
mvn package
java -jar target/cpu8.jar run examples/hello.asm
```

`mvn package` builds the program once. After that, only the `java` line is needed. To run your own program, give it the path of your `.asm` file.

In the rest of this page, `cpu8` is short for `java -jar target/cpu8.jar`.

| Command | What it does |
|---|---|
| `cpu8 run <file.asm>` | Runs the program, then shows the registers. `IN` reads what you type, or what is piped in |
| `cpu8 step <file.asm>` | Runs one instruction each time you press Enter. See [the debugger](#the-debugger) |
| `cpu8 asm <file.asm>` | Shows the machine code next to each source line |

`mvn test` runs the tests.

## Input

`IN reg` reads one character of input into a register. When there is no more input, the register gets 0 and the `C` flag is set, so a program can read until the end with `IN A` then `JC done`.

```
$ echo Ada | java -jar target/cpu8.jar run examples/greet.asm
What is your name? Hello, Ada!
```

Without a pipe, `cpu8 run` waits for you to type a line. What the program printed so far shows up first, so a question appears before the program waits for its answer. In `cpu8 step`, the debugger asks you for a line each time the program needs more input, and an empty line ends the input.

## The debugger

`cpu8 step` stops before every instruction and waits for a command:

| Command | What it does |
|---|---|
| Enter | runs the next instruction |
| `b loop` or `b 0x06` | sets a breakpoint at a label or address, or removes it if there is one |
| `b` | lists the breakpoints |
| `c` | runs until the next breakpoint, or to the end |
| `r` | runs to the end, ignoring breakpoints |
| `m` | shows the memory |
| `q` | quits |

```
$ java -jar target/cpu8.jar step examples/countdown.asm
00  MOV A, #10             (line 3: MOV A, #10)  > b loop
Breakpoint set at 06 (loop).
00  MOV A, #10             (line 3: MOV A, #10)  > c
Stopped at the breakpoint at 06 (loop).
A=0A B=00 C=20 D=00  SP=FF  flags: z c n
06  OUT A                  (line 5: loop:   OUT A               ; print A as a number)  > c
Stopped at the breakpoint at 06 (loop).
output: 10 
A=09 B=00 C=20 D=00  SP=FF  flags: z c n
```

## The CPU

- **Registers:** four 8-bit registers, `A`, `B`, `C` and `D`
- **Memory:** 256 bytes. The program is loaded at address 0
- **Stack:** starts at address `0xFF` and grows down. `PUSH`, `POP`, `CALL` and `RET` use it
- **Flags:**
  - `Z` (zero): the result was 0
  - `C` (carry): an addition went past 255, a subtraction went below 0, or a shift pushed out a 1
  - `N` (negative): bit 7 of the result is 1

Every instruction is one opcode byte, then one byte for each operand.

## Assembly

```asm
; a comment
label:  MNEMONIC operand, operand   ; a comment
data:   DB "text", '\n', 0, 0x2A    ; bytes of data
```

| Operand | Example | Meaning |
|---|---|---|
| register | `A` | the value in a register |
| `#value` | `#5`, `#0xFF`, `#0b1010`, `#-1`, `#'a'`, `#label` | a number |
| address | `loop`, `0x10` | where to jump |
| `[address]` | `[200]`, `[data]` | the byte in memory at that address |
| `[register]` | `[B]` | the byte in memory at the address held in the register |

Numbers can be decimal, hex (`0x`), binary (`0b`) or a character (`'a'`, `'\n'`), from -128 to 255. Mnemonics and register names can be in any case. Label names are case-sensitive.

## Instructions

| Instruction | Opcode | What it does | Flags |
|---|---|---|---|
| `NOP` | `00` | nothing | |
| `HLT` | `01` | stops the CPU | |
| `MOV reg, reg` | `10` | copies a register | |
| `MOV reg, #value` | `11` | puts a number in a register | |
| `LD reg, [address]` | `12` | reads a byte from memory | |
| `LD reg, [reg]` | `13` | reads a byte from the address in a register | |
| `ST [address], reg` | `14` | writes a byte to memory | |
| `ST [reg], reg` | `15` | writes a byte to the address in a register | |
| `ADD reg, reg` / `#value` | `20` / `21` | adds | Z C N |
| `SUB reg, reg` / `#value` | `22` / `23` | subtracts | Z C N |
| `AND reg, reg` / `#value` | `24` / `25` | bitwise and | Z N, C = 0 |
| `OR reg, reg` / `#value` | `26` / `27` | bitwise or | Z N, C = 0 |
| `XOR reg, reg` / `#value` | `28` / `29` | bitwise exclusive or | Z N, C = 0 |
| `CMP reg, reg` / `#value` | `2A` / `2B` | subtracts without keeping the result | Z C N |
| `INC reg` | `30` | adds 1 | Z N |
| `DEC reg` | `31` | subtracts 1 | Z N |
| `NOT reg` | `32` | flips every bit | Z N, C = 0 |
| `SHL reg` | `33` | shifts left, bit 7 goes to C | Z C N |
| `SHR reg` | `34` | shifts right, bit 0 goes to C | Z C N |
| `JMP address` | `40` | jumps | |
| `JZ address` | `41` | jumps if Z is set | |
| `JNZ address` | `42` | jumps if Z is clear | |
| `JC address` | `43` | jumps if C is set | |
| `JNC address` | `44` | jumps if C is clear | |
| `JN address` | `45` | jumps if N is set | |
| `PUSH reg` | `50` | puts a register on the stack | |
| `POP reg` | `51` | takes the top of the stack into a register | |
| `CALL address` | `52` | pushes the return address, then jumps | |
| `RET` | `53` | pops the return address and jumps back | |
| `OUT reg` | `60` | prints the register as a number | |
| `OUTC reg` | `61` | prints the register as a character | |
| `IN reg` | `62` | reads one character of input. See [Input](#input) | Z N, C = end of input |

After `CMP x, y`: `Z` means x = y, and `C` means x < y.

## Examples

| File | What it shows |
|---|---|
| [`hello.asm`](examples/hello.asm) | a string in memory, read through a pointer register |
| [`countdown.asm`](examples/countdown.asm) | a simple loop |
| [`fibonacci.asm`](examples/fibonacci.asm) | using the carry flag to stop before a number gets too big |
| [`multiply.asm`](examples/multiply.asm) | a subroutine with `CALL` and `RET` |
| [`greet.asm`](examples/greet.asm) | reading a line of input with `IN` and keeping it in memory |

## Code

| File | What it does |
|---|---|
| `Op.java` | The instruction table. The assembler, CPU and disassembler all read it |
| `Cpu.java` | Fetches, decodes and runs instructions |
| `Assembler.java` | Turns assembly into bytes, in two passes |
| `Disassembler.java` | Turns bytes back into assembly, for the debugger |
| `Main.java` | The `run`, `step` and `asm` commands |

## License

MIT, see [LICENSE](LICENSE).
