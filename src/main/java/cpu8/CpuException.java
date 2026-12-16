package cpu8;

/** Something the CPU cannot run, such as an unknown opcode. */
public class CpuException extends RuntimeException {
    public CpuException(String message) {
        super(message);
    }
}
