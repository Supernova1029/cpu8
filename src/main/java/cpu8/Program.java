package cpu8;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Machine code made by the assembler, with what is needed to show it next to the source. */
public final class Program {

    private final int[] code;
    private final int[] lineAt;
    private final boolean[] isData;
    private final Map<String, Integer> labels;
    private final List<String> sourceLines;

    Program(int[] code, int[] lineAt, boolean[] isData, Map<String, Integer> labels, List<String> sourceLines) {
        this.code = code;
        this.lineAt = lineAt;
        this.isData = isData;
        this.labels = labels;
        this.sourceLines = sourceLines;
    }

    /** The bytes, starting at address 0. */
    public int[] code() {
        return code.clone();
    }

    public int size() {
        return code.length;
    }

    /** The source line (from 1) of the instruction or DB that starts at this address, or 0 if none does. */
    public int lineAt(int address) {
        return address >= 0 && address < lineAt.length ? lineAt[address] : 0;
    }

    /** True if a DB line starts at this address. */
    public boolean isData(int address) {
        return address >= 0 && address < isData.length && isData[address];
    }

    /** The text of a source line, counted from 1. */
    public String sourceLine(int line) {
        return line >= 1 && line <= sourceLines.size() ? sourceLines.get(line - 1) : "";
    }

    public Map<String, Integer> labels() {
        return Collections.unmodifiableMap(labels);
    }
}
