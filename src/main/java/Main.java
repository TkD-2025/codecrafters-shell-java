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
                break; // EOF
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

    private static void executeCommand(String input) {
        // Parse for stderr redirection (2>)
        String stderrFile = null;
        String commandPart = input;

        int stderrIdx = findStderrRedirect(input);
        if (stderrIdx != -1) {
            commandPart = input.substring(0, stderrIdx).trim();
            String rest = input.substring(stderrIdx + 2).trim();
            // rest may start with optional space then the file path
            stderrFile = rest.trim();
        }

        // Tokenize the command part
        List<String> tokens = tokenize(commandPart);
        if (tokens.isEmpty()) {
            return;
        }

        String command = tokens.get(0);

        // Handle built-in: echo
        if (command.equals("echo")) {
            String output = String.join(" ", tokens.subList(1, tokens.size()));
            System.out.println(output);
            // stderr redirection: nothing to write for echo (no errors)
            if (stderrFile != null) {
                ensureFileExists(stderrFile);
            }
            return;
        }

        // Handle built-in: pwd
        if (command.equals("pwd")) {
            System.out.println(System.getProperty("user.dir"));
            if (stderrFile != null) {
                ensureFileExists(stderrFile);
            }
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
            return;
        }

        // Handle built-in: type
        if (command.equals("type")) {
            if (tokens.size() < 2) {
                return;
            }
            String arg = tokens.get(1);
            Set<String> builtins = new HashSet<>(Arrays.asList("echo", "exit", "type", "pwd", "cd"));
            if (builtins.contains(arg)) {
                System.out.println(arg + " is a shell builtin");
            } else {
                String path = findInPath(arg);
                if (path != null) {
                    System.out.println(arg + " is " + path);
                } else {
                    String errorMsg = arg + ": not found\n";
                    if (stderrFile != null) {
                        writeToFile(stderrFile, errorMsg);
                    } else {
                        System.err.print(errorMsg);
                    }
                }
            }
            return;
        }

        // External command
        runExternalCommand(tokens, stderrFile);
    }

    /**
     * Find the index of "2>" in input, but not inside quoted strings.
     */
    private static int findStderrRedirect(String input) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < input.length() - 1; i++) {
            char c = input.charAt(i);
            if (c == '\'' && !inDouble) inSingle = !inSingle;
            else if (c == '"' && !inSingle) inDouble = !inDouble;
            if (!inSingle && !inDouble) {
                if (c == '2' && input.charAt(i + 1) == '>') {
                    // Make sure '2' is not part of a word (preceded by non-space or start)
                    if (i == 0 || Character.isWhitespace(input.charAt(i - 1))) {
                        return i;
                    }
                }
            }
        }
        return -1;
    }

    private static void runExternalCommand(List<String> tokens, String stderrFile) {
        String command = tokens.get(0);
        String resolvedCommand = findInPath(command);

        if (resolvedCommand == null) {
            // Check if it's a direct path
            File f = new File(command);
            if (f.exists() && f.canExecute()) {
                resolvedCommand = command;
            } else {
                String errorMsg = command + ": command not found\n";
                if (stderrFile != null) {
                    writeToFile(stderrFile, errorMsg);
                } else {
                    System.err.print(errorMsg);
                }
                return;
            }
        }

        List<String> cmdList = new ArrayList<>(tokens);
        cmdList.set(0, resolvedCommand);

        ProcessBuilder pb = new ProcessBuilder(cmdList);
        pb.directory(new File(System.getProperty("user.dir")));

        // stdout always goes to terminal (inherit)
        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);

        if (stderrFile != null) {
            // Ensure parent directories exist
            File errFile = new File(stderrFile);
            if (errFile.getParentFile() != null) {
                errFile.getParentFile().mkdirs();
            }
            // Redirect stderr to file
            pb.redirectError(errFile);
        } else {
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
        }

        try {
            Process process = pb.start();
            process.waitFor();
        } catch (IOException | InterruptedException e) {
            String errorMsg = command + ": " + e.getMessage() + "\n";
            if (stderrFile != null) {
                writeToFile(stderrFile, errorMsg);
            } else {
                System.err.print(errorMsg);
            }
        }
    }

    private static void writeToFile(String filePath, String content) {
        try {
            File file = new File(filePath);
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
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
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            if (!file.exists()) {
                file.createNewFile();
            }
        } catch (IOException e) {
            // Ignore
        }
    }

    private static String findInPath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        String[] dirs = pathEnv.split(":");
        for (String dir : dirs) {
            File f = new File(dir, command);
            if (f.exists() && f.canExecute()) {
                return f.getAbsolutePath();
            }
        }
        return null;
    }

    /**
     * Tokenize a command string, respecting single and double quotes.
     */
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

            if (c == '\\' && !inSingle) {
                escape = true;
                continue;
            }

            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                continue;
            }

            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
                continue;
            }

            if (c == ' ' && !inSingle && !inDouble) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
                continue;
            }

            current.append(c);
        }

        if (current.length() > 0) {
            tokens.add(current.toString());
        }

        return tokens;
    }
}