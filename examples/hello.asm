; Prints a message one character at a time.
; The message is stored in memory after the code, and ends with a 0 byte.

        MOV B, #message     ; B holds the address of the next character
loop:   LD A, [B]           ; read the byte that B points to
        CMP A, #0
        JZ done             ; 0 means the end of the message
        OUTC A
        INC B
        JMP loop
done:   HLT

message: DB "Hello from cpu8!", '\n', 0
