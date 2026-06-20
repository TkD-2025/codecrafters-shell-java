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
            if (line == null) {
                break;
            }

            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }

            if (line.equals("exit 0")) {
                System.exit(0);
            }

            executeCommand(line);
        }
    }

    // Holds parsed redirection info
    static class RedirectInfo {
        String commandPart;
        String stdoutFile;  // null if no > redirect
        String stderrFile;  // null if no 2> redirect
    }

    private static RedirectInfo parseRedirections(String input) {
        RedirectInfo info = new RedirectInfo();
        info.commandPart = input;

        // We'll scan left-to-right for 2> and > outside quotes
        // and pick the first one found to split on, then recurse on remainder
        boolean inSingle = false;
        boolean inDouble = false;

        int firstIdx = -1;
        boolean firstIsStderr = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\'' && !inDouble) { inSingle = !inSingle; continue; }
            if (c == '"' && !inSingle) { inDouble = !inDouble; continue; }
            if (inSingle || inDouble) continue;

            // Check for 2>
            if (c == '2' && i + 1 < input.length() && input.charAt(i + 1) == '>') {
                if (i == 0 || Character.isWhitespace(input.charAt(i - 1))) {
                    firstIdx = i;
                    firstIsStderr = true;
                    break;
                }
            }
            // Check for > (but not 2>)
            if (c == '>' && (i == 0 || input.charAt(i - 1) != '2')) {
                firstIdx = i;
                firstIsStderr = false;
                break;
            }
        }

        if (firstIdx == -1) {
            // No redirection
            return info;
        }

        int opLen = firstIsStderr ? 2 : 1;
        String before = input.substring(0, firstIsStderr ? firstIdx : firstIdx).trim();
        String after = input.substring(firstIdx + opLen).trim();

        // Parse the after part recursively for the other redirection
        RedirectInfo inner = parseRedirections(after);

        info.commandPart = before;

        if (firstIsStderr) {
            info.stderrFile = inner.commandPart.trim();
            info.stdoutFile = inner.stdoutFile;
            // If inner also had stderr (shouldn't normally), ignore
        } else {
            info.stdoutFile = inner.commandPart.trim();
            info.stderrFile = inner.stderrFile;
        }

        return info;
    }

    private static void executeCommand(String input) {
        RedirectInfo redir = parseRedirections(input);
        String commandPart = redir.commandPart;
        String stdoutFile = redir.stdoutFile;
        String stderrFile = redir.stderrFile;

        List<String> tokens = tokenize(commandPart);
        if (tokens.isEmpty()) {
            return;
        }

        String command = tokens.get(0);

        // Handle built-in: echo
        if (command.equals("echo")) {
            String output = String.join(" ", tokens.subList(1, tokens.size()));
            if (stdoutFile != null) {
                writeToFile(stdoutFile, output + "\n");
            } else {
                System.out.println(output);
            }
            if (stderrFile != null) ensureFileExists(stderrFile);
            return;
        }

        // Handle built-in: pwd
        if (command.equals("pwd")) {
            String cwd = System.getProperty("user.dir");
            if (stdoutFile != null) {
                writeToFile(stdoutFile, cwd + "\n");
            } else {
                System.out.println(cwd);
            }
            if (stderrFile != null) ensureFileExists(stderrFile);
            return;
        }

        // Handle built-in: cd
        if (command.equals("cd")) {
            String target = tokens.size() > 1 ? tokens.get(1) : System.getProperty("user.home");
            File dir = new File(target);
            if (!dir.isAbsolute()) {
                dir = new File(System.getProperty("user.dir"), target);
            }
            if (dir.exists() && dir.isDirectory()) {
                try {
                    System.setProperty("user.dir", dir.getCanonicalPath());
                } catch (IOException e) {
                    System.setProperty("user.dir", dir.getAbsolutePath());
                }
            } else {
                String errorMsg = "cd: " + target + ": No such file or directory\n";
                if (stderrFile != null) {
                    writeToFile(stderrFile, errorMsg);
                } else {
                    System.err.print(errorMsg);
                }
            }
            if (stdoutFile != null) ensureFileExists(stdoutFile);
            return;
        }

        // Handle built-in: type
        if (command.equals("type")) {
            if (tokens.size() < 2) return;
            String arg = tokens.get(1);
            Set<String> builtins = new HashSet<>(Arrays.asList("echo", "exit", "type", "pwd", "cd"));
            if (builtins.contains(arg)) {
                String msg = arg + " is a shell builtin\n";
                if (stdoutFile != null) writeToFile(stdoutFile, msg);
                else System.out.print(msg);
            } else {
                String path = findInPath(arg);
                if (path != null) {
                    String msg = arg + " is " + path + "\n";
                    if (stdoutFile != null) writeToFile(stdoutFile, msg);
                    else System.out.print(msg);
                } else {
                    String errorMsg = arg + ": not found\n";
                    if (stderrFile != null) writeToFile(stderrFile, errorMsg);
                    else System.err.print(errorMsg);
                }
            }
            return;
        }

        // External command
        runExternalCommand(tokens, stdoutFile, stderrFile);
    }

    private static void runExternalCommand(List<String> tokens, String stdoutFile, String stderrFile) {
        String command = tokens.get(0);
        String resolvedCommand = findInPath(command);

        if (resolvedCommand == null) {
            File f = new File(command);
            if (f.exists() && f.canExecute()) {
                resolvedCommand = command;
            } else {
                String errorMsg = command + ": command not found\n";
                if (stderrFile != null) writeToFile(stderrFile, errorMsg);
                else System.err.print(errorMsg);
                return;
            }
        }

        List<String> cmdList = new ArrayList<>(tokens);
        cmdList.set(0, resolvedCommand);

        ProcessBuilder pb = new ProcessBuilder(cmdList);
        pb.directory(new File(System.getProperty("user.dir")));

        // stdout
        if (stdoutFile != null) {
            File outFile = new File(stdoutFile);
            if (outFile.getParentFile() != null) outFile.getParentFile().mkdirs();
            pb.redirectOutput(outFile);
        } else {
            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
        }

        // stderr
        if (stderrFile != null) {
            File errFile = new File(stderrFile);
            if (errFile.getParentFile() != null) errFile.getParentFile().mkdirs();
            pb.redirectError(errFile);
        } else {
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
        }

        try {
            Process process = pb.start();
            process.waitFor();
        } catch (IOException | InterruptedException e) {
            String errorMsg = command + ": " + e.getMessage() + "\n";
            if (stderrFile != null) writeToFile(stderrFile, errorMsg);
            else System.err.print(errorMsg);
        }
    }

    private static void writeToFile(String filePath, String content) {
        try {
            File file = new File(filePath);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            try (FileWriter fw = new FileWriter(file, false)) {
                fw.write(content);
            }
        } catch (IOException e) {
            System.err.println("Error writing to file: " + filePath + ": " + e.getMessage());
        }
    }

    private static void ensureFileExists(String filePath) {
        try {
            File file = new File(filePath);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            if (!file.exists()) file.createNewFile();
        } catch (IOException e) {
            // Ignore
        }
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

    private static List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escape = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            if (escape) {
                current.append(c);
                escape = false;
                continue;
            }
            if (c == '\\' && !inSingle) { escape = true; continue; }
            if (c == '\'' && !inDouble) { inSingle = !inSingle; continue; }
            if (c == '"' && !inSingle) { inDouble = !inDouble; continue; }
            if (c == ' ' && !inSingle && !inDouble) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
                continue;
            }
            current.append(c);
        }

        if (current.length() > 0) tokens.add(current.toString());
        return tokens;
    }
}