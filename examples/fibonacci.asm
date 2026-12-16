; Prints the Fibonacci numbers that fit in one byte (up to 255).
; The carry flag tells us when the next number would not fit.

        MOV A, #0           ; the current number
        MOV B, #1           ; the next number
        MOV D, #' '
loop:   OUT A
        OUTC D
        MOV C, A
        ADD C, B            ; C = A + B, and the carry flag is set if it went past 255
        MOV A, B            ; MOV does not change the flags
        MOV B, C
        JNC loop
        OUT A               ; the last number that fits
        MOV D, #'\n'
        OUTC D
        HLT
