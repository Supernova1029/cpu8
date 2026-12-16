; Counts down from 10 to 1.

        MOV A, #10
        MOV C, #' '
loop:   OUT A               ; print A as a number
        OUTC C              ; and a space after it
        DEC A               ; DEC sets the Z flag when A reaches 0
        JNZ loop
        MOV C, #'\n'
        OUTC C
        HLT
