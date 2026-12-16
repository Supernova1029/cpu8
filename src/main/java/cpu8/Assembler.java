package cpu8;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Turns cpu8 assembly into machine code, in two passes:
 * the first finds the address of every label, the second writes the bytes.
 *
 * <pre>
 * ; a comment
 * loop:   ADD A, #1        ; label, instruction, operands
 *         JNZ loop
 * text:   DB "hi", '\n', 0 ; data bytes
 * </pre>
 */
public final class Assembler {

    private static final Pattern LABEL = Pattern.compile("([A-Za-z_][A-Za-z0-9_]*)\\s*:");
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern CHAR = Pattern.compile("'(\\\\.|[^'\\\\])'");

    /** One instruction or DB line, before it is turned into bytes. */
    private record Statement(int line, int address, String mnemonic, List<String> operands) {}

    private final Map<String, Integer> labels = new LinkedHashMap<>();
    private final List<Statement> statements = new ArrayList<>();

    private Assembler() {}

    public static Program assemble(String source) {
        return new Assembler().run(source);
    }

    private Program run(String source) {
        List<String> lines = Arrays.asList(source.split("\\R", -1));

        // Pass 1: labels and sizes
        int address = 0;
        for (int i = 0; i < lines.size(); i++) {
            int line = i + 1;
            String text = stripComment(lines.get(i)).trim();

            Matcher label = LABEL.matcher(text);
            while (label.lookingAt()) {
                defineLabel(label.group(1), address, line);
                text = text.substring(label.end()).trim();
                label = LABEL.matcher(text);
            }
            if (text.isEmpty()) continue;

            String[] parts = text.split("\\s+", 2);
            String mnemonic = parts[0].toUpperCase(Locale.ROOT);
            List<String> operands = splitOperands(parts.length > 1 ? parts[1] : "", line);
            if (!mnemonic.equals("DB") && !Op.isMnemonic(mnemonic)) {
                throw new AssemblyException(line, "unknown instruction '" + parts[0] + "'");
            }

            Statement statement = new Statement(line, address, mnemonic, operands);
            statements.add(statement);
            address += size(statement);
            if (address > Cpu.MEMORY_SIZE) {
                throw new AssemblyException(line, "the program does not fit in " + Cpu.MEMORY_SIZE + " bytes of memory");
            }
        }

        // Pass 2: bytes
        int[] code = new int[address];
        int[] lineAt = new int[Cpu.MEMORY_SIZE];
        boolean[] isData = new boolean[Cpu.MEMORY_SIZE];
        for (Statement s : statements) {
            boolean data = s.mnemonic().equals("DB");
            int[] bytes = data ? data(s) : instruction(s);
            System.arraycopy(bytes, 0, code, s.address(), bytes.length);
            lineAt[s.address()] = s.line();
            isData[s.address()] = data;
        }
        return new Program(code, lineAt, isData, labels, lines);
    }

    private void defineLabel(String name, int address, int line) {
        if (isRegister(name) || Op.isMnemonic(name.toUpperCase(Locale.ROOT)) || name.equalsIgnoreCase("DB")) {
            throw new AssemblyException(line, "'" + name + "' cannot be a label, it is already a register or instruction name");
        }
        if (labels.containsKey(name)) {
            throw new AssemblyException(line, "the label '" + name + "' is defined twice");
        }
        labels.put(name, address);
    }

    private int size(Statement s) {
        if (!s.mnemonic().equals("DB")) return 1 + s.operands().size();
        int size = 0;
        for (String operand : s.operands()) {
            size += operand.startsWith("\"") ? decodeString(operand, s.line()).length() : 1;
        }
        return size;
    }

    /* ---------------- Instructions ---------------- */

    private int[] instruction(Statement s) {
        List<String> texts = s.operands();
        Operand[] kinds = new Operand[texts.size()];
        for (int i = 0; i < kinds.length; i++) kinds[i] = kind(texts.get(i));

        Op op = Op.find(s.mnemonic(), kinds);
        if (op == null) throw new AssemblyException(s.line(), wrongOperands(s.mnemonic(), kinds));

        int[] bytes = new int[op.size()];
        bytes[0] = op.code;
        for (int i = 0; i < kinds.length; i++) bytes[i + 1] = operandValue(texts.get(i), kinds[i], s.line());
        return bytes;
    }

    private static Operand kind(String text) {
        if (text.startsWith("#")) return Operand.IMM;
        if (text.startsWith("[") && text.endsWith("]")) {
            return isRegister(text.substring(1, text.length() - 1).trim()) ? Operand.PTR : Operand.MEM;
        }
        return isRegister(text) ? Operand.REG : Operand.ADDR;
    }

    private int operandValue(String text, Operand kind, int line) {
        return switch (kind) {
            case REG -> registerIndex(text);
            case PTR -> registerIndex(text.substring(1, text.length() - 1).trim());
            case IMM -> value(text.substring(1).trim(), line);
            case MEM -> value(text.substring(1, text.length() - 1).trim(), line);
            case ADDR -> value(text, line);
        };
    }

    private static String wrongOperands(String mnemonic, Operand[] kinds) {
        String given = kinds.length == 0 ? "no operands"
                : Arrays.stream(kinds).map(k -> k.usage).collect(Collectors.joining(", "));
        String allowed = Arrays.stream(Op.values())
                .filter(op -> op.mnemonic.equals(mnemonic))
                .map(Op::usage)
                .collect(Collectors.joining(" or "));
        String hint = "";
        if (mnemonic.equals("MOV") && Arrays.stream(kinds).anyMatch(k -> k == Operand.MEM || k == Operand.PTR)) {
            hint = ". To read or write memory, use LD or ST";
        }
        return mnemonic + " cannot take " + given + ". Write it as " + allowed + hint;
    }

    /* ---------------- Data ---------------- */

    private int[] data(Statement s) {
        if (s.operands().isEmpty()) throw new AssemblyException(s.line(), "DB needs at least one value");
        List<Integer> bytes = new ArrayList<>();
        for (String operand : s.operands()) {
            if (operand.startsWith("\"")) {
                String text = decodeString(operand, s.line());
                for (char c : text.toCharArray()) {
                    if (c > 0xFF) throw new AssemblyException(s.line(), "'" + c + "' does not fit in a byte");
                    bytes.add((int) c);
                }
            } else {
                bytes.add(value(operand, s.line()));
            }
        }
        return bytes.stream().mapToInt(Integer::intValue).toArray();
    }

    /* ---------------- Values ---------------- */

    /** A number, a character such as 'a', or a label. Always 0 to 255. */
    private int value(String text, int line) {
        if (text.isEmpty()) throw new AssemblyException(line, "a value is missing");

        if (CHAR.matcher(text).matches()) {
            String inside = text.substring(1, text.length() - 1);
            char c = inside.startsWith("\\") ? escape(inside.charAt(1), line) : inside.charAt(0);
            if (c > 0xFF) throw new AssemblyException(line, text + " does not fit in a byte");
            return c;
        }
        if (NAME.matcher(text).matches()) {
            Integer address = labels.get(text);
            if (address == null) throw new AssemblyException(line, "unknown label '" + text + "'");
            return address;
        }

        int number;
        try {
            boolean minus = text.startsWith("-");
            String digits = minus ? text.substring(1) : text;
            String lower = digits.toLowerCase(Locale.ROOT);
            if (lower.startsWith("0x")) number = Integer.parseInt(digits.substring(2), 16);
            else if (lower.startsWith("0b")) number = Integer.parseInt(digits.substring(2), 2);
            else number = Integer.parseInt(digits);
            if (minus) number = -number;
        } catch (NumberFormatException e) {
            throw new AssemblyException(line, "cannot read '" + text + "' as a number, character or label");
        }
        if (number < -128 || number > 255) {
            throw new AssemblyException(line, text + " does not fit in a byte (use -128 to 255)");
        }
        return number & 0xFF;
    }

    private static String decodeString(String text, int line) {
        if (text.length() < 2 || !text.endsWith("\"")) throw new AssemblyException(line, "a string is missing its closing \"");
        String inside = text.substring(1, text.length() - 1);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < inside.length(); i++) {
            char c = inside.charAt(i);
            if (c == '\\') {
                if (++i == inside.length()) throw new AssemblyException(line, "a string ends with a lone \\");
                c = escape(inside.charAt(i), line);
            }
            result.append(c);
        }
        return result.toString();
    }

    private static char escape(char c, int line) {
        return switch (c) {
            case 'n' -> '\n';
            case 't' -> '\t';
            case '0' -> '\0';
            case '\\', '\'', '"' -> c;
            default -> throw new AssemblyException(line, "unknown escape \\" + c);
        };
    }

    /* ---------------- Text ---------------- */

    private static boolean isRegister(String text) {
        return registerIndex(text) >= 0;
    }

    private static int registerIndex(String text) {
        for (int i = 0; i < Cpu.REGISTER_NAMES.length; i++) {
            if (Cpu.REGISTER_NAMES[i].equalsIgnoreCase(text)) return i;
        }
        return -1;
    }

    /** Removes a ; comment, but not a ; inside quotes. */
    private static String stripComment(String line) {
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == ';') {
                return line.substring(0, i);
            }
        }
        return line;
    }

    /** Splits "A, #','" into ["A", "#','"], ignoring commas inside quotes. */
    private static List<String> splitOperands(String text, int line) {
        List<String> result = new ArrayList<>();
        if (text.isBlank()) return result;
        StringBuilder current = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                current.append(c);
                if (c == '\\' && i + 1 < text.length()) current.append(text.charAt(++i));
                else if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
                current.append(c);
            } else if (c == ',') {
                result.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        result.add(current.toString().trim());
        for (String operand : result) {
            if (operand.isEmpty()) throw new AssemblyException(line, "an operand is missing (check the commas)");
        }
        return result;
    }
}
