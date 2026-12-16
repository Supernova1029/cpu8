package cpu8;

/** A mistake in an assembly program, with the line it is on. */
public class AssemblyException extends RuntimeException {
    public final int line;

    public AssemblyException(int line, String message) {
        super("line " + line + ": " + message);
        this.line = line;
    }
}
