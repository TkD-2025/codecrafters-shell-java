import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        PrintStream originalErr = System.err; // Save the original stderr

        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }

            // 1. Parse tokens from the command line string
            List<String> tokens = parseTokens(input);
            if (tokens.isEmpty()) {
                continue;
            }

            // 2. Identify and isolate stderr redirection components
            String redirectPath = null;
            boolean appendMode = false;
            List<String> commandArgs = new ArrayList<>();

            for (int i = 0; i < tokens.size(); i++) {
                String token = tokens.get(i);
                if (token.equals("2>") || token.equals("2>>")) {
                    if (i + 1 < tokens.size()) {
                        redirectPath = tokens.get(i + 1);
                        appendMode = token.equals("2>>");
                        i++; // Skip the filename token
                    }
                } else {
                    commandArgs.add(token);
                }
            }

            if (commandArgs.isEmpty()) {
                continue;
            }

            String command = commandArgs.get(0);

            // 3. Handle Exit Command early
            if (command.equals("exit") && commandArgs.size() > 1 && commandArgs.get(1).equals("0")) {
                System.exit(0);
            }

            // 4. Apply Redirection if present (Crucial: POSIX requires creating the file instantly)
            FileOutputStream fos = null;
            PrintStream ps = null;
            if (redirectPath != null) {
                try {
                    File file = new File(redirectPath);
                    // Create parent directories if they don't exist
                    if (file.getParentFile() != null) {
                        file.getParentFile().mkdirs();
                    }
                    fos = new FileOutputStream(file, appendMode);
                    ps = new PrintStream(fos);
                    System.setErr(ps); // Redirect Java's global System.err
                } catch (IOException e) {
                    System.err.println("shell: redirect error: " + e.getMessage());
                    continue;
                }
            }

            // 5. Execute Commands (Builtins vs External Executables)
            try {
                if (command.equals("echo")) {
                    // Built-in command execution
                    String result = String.join(" ", commandArgs.subList(1, commandArgs.size()));
                    System.out.println(result);
                } else if (command.equals("pwd")) {
                    System.out.println(System.getProperty("user.dir"));
                } else {
                    // External system command execution
                    executeExternalCommand(commandArgs, redirectPath, appendMode);
                }
            } finally {
                // 6. Clean up: Restore default stderr for the next shell prompt iteration
                if (ps != null) {
                    ps.close();
                }
                if (fos != null) {
                    try { fos.close(); } catch (IOException ignored) {}
                }
                System.setErr(originalErr);
            }
        }
        scanner.close();
    }

    /**
     * Executes external binary files using ProcessBuilder and maps standard error streams.
     */
    private static void executeExternalCommand(List<String> args, String redirectPath, boolean appendMode) {
        try {
            ProcessBuilder pb = new ProcessBuilder(args);
            
            // If stderr redirection is requested, point ProcessBuilder to the exact target file
            if (redirectPath != null) {
                File file = new File(redirectPath);
                if (appendMode) {
                    pb.redirectError(ProcessBuilder.Redirect.appendTo(file));
                } else {
                    pb.redirectError(ProcessBuilder.Redirect.to(file));
                }
            } else {
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            }
            
            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            
            Process process = pb.start();
            process.waitFor();
        } catch (IOException | InterruptedException e) {
            // If command path does not exist, print error to current standard error stream
            System.err.println(args.get(0) +": command not found");
        }
    }

    /**
     * Simple token splitter considering basic spaces. 
     * (Extend this function if your stage demands complex quote/backslash handling).
     */
    private static List<String> parseTokens(String input) {
        List<String> tokens = new ArrayList<>();
        // Simple regex split for whitespace, matching typical token parameters
        String[] split = input.split("\\s+");
        for (String s : split) {
            if (!s.isEmpty()) {
                tokens.add(s);
            }
        }
        return tokens;
    }
}
