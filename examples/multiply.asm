; cpu8 has no multiply instruction, so this program makes one as a subroutine.

        MOV A, #12
        MOV B, #11
        CALL multiply       ; C = A * B
        OUT C
        MOV D, #'\n'
        OUTC D
        HLT

; multiply: C = A * B, by adding A to C, B times.
; B is 0 afterwards. A is left as it was.
multiply:
        MOV C, #0
        CMP B, #0
        JZ mul_done         ; anything times 0 is 0
mul_loop:
        ADD C, A
        DEC B
        JNZ mul_loop
mul_done:
        RET                 ; go back to the line after CALL
