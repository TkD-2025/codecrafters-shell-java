import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Main {

    public static void main(String[] args) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        String line;

        while (true) {
            System.out.print("$ ");
            System.out.flush();

            line = reader.readLine();
            if (line == null) break;

            line = line.trim();
            if (line.isEmpty()) continue;

            if (line.equals("exit 0")) System.exit(0);

            executeCommand(line);
        }
    }

    // ── Redirection container ──────────────────────────────────────────────
    static class RedirectInfo {
        String commandPart;
        String stdoutFile;   // null → inherit terminal
        String stderrFile;   // null → inherit terminal
    }

    /**
     * Parse all redirections (>, 1>, 2>) from the raw input line.
     * Handles quoted strings so that a '>' inside quotes is never treated
     * as a redirect operator.
     */
    private static RedirectInfo parseRedirections(String input) {
        RedirectInfo info = new RedirectInfo();
        info.commandPart = input;

        boolean inSingle = false;
        boolean inDouble = false;

        int firstIdx = -1;
        int opLen     = 0;
        boolean firstIsStderr = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            // Track quoting state
            if (c == '\'' && !inDouble) { inSingle = !inSingle; continue; }
            if (c == '"'  && !inSingle) { inDouble = !inDouble; continue; }
            if (inSingle || inDouble) continue;

            boolean precededBySpace = (i == 0 || Character.isWhitespace(input.charAt(i - 1)));

            // 2>  →  stderr
            if (c == '2' && i + 1 < input.length() && input.charAt(i + 1) == '>' && precededBySpace) {
                firstIdx      = i;
                firstIsStderr = true;
                opLen         = 2;
                break;
            }
            // 1>  →  explicit stdout
            if (c == '1' && i + 1 < input.length() && input.charAt(i + 1) == '>' && precededBySpace) {
                firstIdx      = i;
                firstIsStderr = false;
                opLen         = 2;
                break;
            }
            // >  →  stdout (bare, not preceded by '1' or '2')
            if (c == '>') {
                char prev = i > 0 ? input.charAt(i - 1) : ' ';
                if (prev != '1' && prev != '2') {
                    firstIdx      = i;
                    firstIsStderr = false;
                    opLen         = 1;
                    break;
                }
            }
        }

        if (firstIdx == -1) return info;   // no redirection found

        String before = input.substring(0, firstIdx).trim();
        String after  = input.substring(firstIdx + opLen).trim();

        // Recursively parse any second redirection in the remainder
        RedirectInfo inner = parseRedirections(after);

        info.commandPart = before;
        if (firstIsStderr) {
            info.stderrFile = inner.commandPart.trim();
            info.stdoutFile = inner.stdoutFile;
        } else {
            info.stdoutFile = inner.commandPart.trim();
            info.stderrFile = inner.stderrFile;
        }

        return info;
    }

    // ── Command dispatcher ─────────────────────────────────────────────────
    private static void executeCommand(String input) {
        RedirectInfo redir = parseRedirections(input);
        String commandPart = redir.commandPart;
        String stdoutFile  = redir.stdoutFile;
        String stderrFile  = redir.stderrFile;

        List<String> tokens = tokenize(commandPart);
        if (tokens.isEmpty()) return;

        String command = tokens.get(0);

        switch (command) {
            case "echo": {
                String output = String.join(" ", tokens.subList(1, tokens.size()));
                if (stdoutFile != null) writeToFile(stdoutFile, output + "\n");
                else                   System.out.println(output);
                if (stderrFile != null) ensureFileExists(stderrFile);
                return;
            }
            case "pwd": {
                String cwd = System.getProperty("user.dir");
                if (stdoutFile != null) writeToFile(stdoutFile, cwd + "\n");
                else                   System.out.println(cwd);
                if (stderrFile != null) ensureFileExists(stderrFile);
                return;
            }
            case "cd": {
                String target = tokens.size() > 1
                        ? tokens.get(1)
                        : System.getProperty("user.home");
                File dir = new File(target);
                if (!dir.isAbsolute())
                    dir = new File(System.getProperty("user.dir"), target);
                if (dir.exists() && dir.isDirectory()) {
                    try   { System.setProperty("user.dir", dir.getCanonicalPath()); }
                    catch (IOException e) { System.setProperty("user.dir", dir.getAbsolutePath()); }
                } else {
                    String err = "cd: " + target + ": No such file or directory\n";
                    if (stderrFile != null) writeToFile(stderrFile, err);
                    else                   System.err.print(err);
                }
                if (stdoutFile != null) ensureFileExists(stdoutFile);
                return;
            }
            case "type": {
                if (tokens.size() < 2) return;
                String arg = tokens.get(1);
                Set<String> builtins = new HashSet<>(
                        Arrays.asList("echo", "exit", "type", "pwd", "cd"));
                if (builtins.contains(arg)) {
                    String msg = arg + " is a shell builtin\n";
                    if (stdoutFile != null) writeToFile(stdoutFile, msg);
                    else                   System.out.print(msg);
                } else {
                    String path = findInPath(arg);
                    if (path != null) {
                        String msg = arg + " is " + path + "\n";
                        if (stdoutFile != null) writeToFile(stdoutFile, msg);
                        else                   System.out.print(msg);
                    } else {
                        String err = arg + ": not found\n";
                        if (stderrFile != null) writeToFile(stderrFile, err);
                        else                   System.err.print(err);
                    }
                }
                return;
            }
            default:
                runExternalCommand(tokens, stdoutFile, stderrFile);
        }
    }

    // ── External-command runner ────────────────────────────────────────────
    private static void runExternalCommand(List<String> tokens,
                                           String stdoutFile, String stderrFile) {
        String command = tokens.get(0);
        String resolved = findInPath(command);

        if (resolved == null) {
            File f = new File(command);
            if (f.exists() && f.canExecute()) resolved = command;
            else {
                String err = command + ": command not found\n";
                if (stderrFile != null) writeToFile(stderrFile, err);
                else                   System.err.print(err);
                return;
            }
        }

        List<String> cmd = new ArrayList<>(tokens);
        cmd.set(0, resolved);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(new File(System.getProperty("user.dir")));

        // stdout
        if (stdoutFile != null) {
            File out = new File(stdoutFile);
            if (out.getParentFile() != null) out.getParentFile().mkdirs();
            pb.redirectOutput(out);
        } else {
            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
        }

        // stderr
        if (stderrFile != null) {
            File err = new File(stderrFile);
            if (err.getParentFile() != null) err.getParentFile().mkdirs();
            pb.redirectError(err);
        } else {
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
        }

        try {
            pb.start().waitFor();
        } catch (IOException | InterruptedException e) {
            String err = command + ": " + e.getMessage() + "\n";
            if (stderrFile != null) writeToFile(stderrFile, err);
            else                   System.err.print(err);
        }
    }

    // ── Helpers ────────────────────────────────────────────────────────────
    private static void writeToFile(String path, String content) {
        try {
            File f = new File(path);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            try (FileWriter fw = new FileWriter(f, false)) { fw.write(content); }
        } catch (IOException e) {
            System.err.println("cannot write to " + path + ": " + e.getMessage());
        }
    }

    private static void ensureFileExists(String path) {
        try {
            File f = new File(path);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            if (!f.exists()) f.createNewFile();
        } catch (IOException ignored) {}
    }

    private static String findInPath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        for (String dir : pathEnv.split(":")) {
            File f = new File(dir, command);
            if (f.exists() && f.canExecute()) return f.getAbsolutePath();
        }
        return null;
    }

    /**
     * Shell-style tokenizer: respects single quotes, double quotes, and
     * backslash escapes outside single quotes.
     */
    private static List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder cur   = new StringBuilder();
        boolean inSingle = false, inDouble = false, escape = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (escape)                     { cur.append(c); escape = false; continue; }
            if (c == '\\' && !inSingle)     { escape = true;                continue; }
            if (c == '\'' && !inDouble)     { inSingle = !inSingle;         continue; }
            if (c == '"'  && !inSingle)     { inDouble = !inDouble;         continue; }
            if (c == ' '  && !inSingle && !inDouble) {
                if (cur.length() > 0) { tokens.add(cur.toString()); cur.setLength(0); }
                continue;
            }
            cur.append(c);
        }
        if (cur.length() > 0) tokens.add(cur.toString());
        return tokens;
    }
}