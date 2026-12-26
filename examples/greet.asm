; Asks for your name, then greets you.
; IN reads one character at a time. The name is stored in memory at "name",
; and ends with a 0 byte, like the other strings.

        MOV B, #question
        CALL print
        MOV B, #name        ; B points at where the next character goes
read:   IN A                ; C is set when there is no more input
        JC got
        CMP A, #'\n'
        JZ got              ; the end of the line ends the name too
        CMP B, #0xF0
        JNC read            ; past 0xF0, drop the rest, so the name stays clear of the stack
        ST [B], A
        INC B
        JMP read
got:    MOV A, #0
        ST [B], A           ; end the name with a 0
        MOV B, #hello
        CALL print
        MOV B, #name
        CALL print
        MOV B, #bang
        CALL print
        HLT

; Prints the string that B points at, up to its 0 byte.
print:  LD A, [B]
        CMP A, #0
        JZ return
        OUTC A
        INC B
        JMP print
return: RET

question: DB "What is your name? ", 0
hello:    DB "Hello, ", 0
bang:     DB "!", '\n', 0
name:     DB 0              ; the name goes here, after everything else
