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
        
        // Save original reference streams
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;

        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }

            List<String> tokens = parseTokens(input);
            if (tokens.isEmpty()) {
                continue;
            }

            // Redirection state tracking variables
            String stdoutRedirectPath = null;
            boolean stdoutAppendMode = false;
            
            String stderrRedirectPath = null;
            boolean stderrAppendMode = false;
            
            List<String> commandArgs = new ArrayList<>();

            // 1. Isolate both STDOUT and STDERR redirection patterns
            for (int i = 0; i < tokens.size(); i++) {
                String token = tokens.get(i);
                if (token.equals(">") || token.equals("1>")) {
                    if (i + 1 < tokens.size()) {
                        stdoutRedirectPath = tokens.get(i + 1);
                        stdoutAppendMode = false;
                        i++;
                    }
                } else if (token.equals(">>") || token.equals("1>>")) {
                    if (i + 1 < tokens.size()) {
                        stdoutRedirectPath = tokens.get(i + 1);
                        stdoutAppendMode = true;
                        i++;
                    }
                } else if (token.equals("2>")) {
                    if (i + 1 < tokens.size()) {
                        stderrRedirectPath = tokens.get(i + 1);
                        stderrAppendMode = false;
                        i++;
                    }
                } else if (token.equals("2>>")) {
                    if (i + 1 < tokens.size()) {
                        stderrRedirectPath = tokens.get(i + 1);
                        stderrAppendMode = true;
                        i++;
                    }
                } else {
                    commandArgs.add(token);
                }
            }

            if (commandArgs.isEmpty()) {
                continue;
            }

            String command = commandArgs.get(0);

            if (command.equals("exit") && commandArgs.size() > 1 && commandArgs.get(1).equals("0")) {
                System.exit(0);
            }

            // Streams used for built-in redirection cleanup
            FileOutputStream outFos = null;
            PrintStream outPs = null;
            FileOutputStream errFos = null;
            PrintStream errPs = null;

            try {
                // 2. Set up stdout redirection file structure
                if (stdoutRedirectPath != null) {
                    File file = new File(stdoutRedirectPath);
                    if (file.getParentFile() != null) {
                        file.getParentFile().mkdirs(); // CRITICAL: Fixes "No such file or directory" [1]
                    }
                    outFos = new FileOutputStream(file, stdoutAppendMode);
                    outPs = new PrintStream(outFos);
                    System.setOut(outPs);
                }

                // 3. Set up stderr redirection file structure
                if (stderrRedirectPath != null) {
                    File file = new File(stderrRedirectPath);
                    if (file.getParentFile() != null) {
                        file.getParentFile().mkdirs(); // CRITICAL: Fixes missing nested directories
                    }
                    errFos = new FileOutputStream(file, stderrAppendMode);
                    errPs = new PrintStream(errFos);
                    System.setErr(errPs);
                }

                // 4. Route commands to respective processors
                if (command.equals("echo")) {
                    String result = String.join(" ", commandArgs.subList(1, commandArgs.size()));
                    System.out.println(result);
                } else if (command.equals("pwd")) {
                    System.out.println(System.getProperty("user.dir"));
                } else {
                    executeExternalCommand(commandArgs, stdoutRedirectPath, stdoutAppendMode, stderrRedirectPath, stderrAppendMode);
                }

            } catch (IOException e) {
                System.err.println("shell: execution error: " + e.getMessage());
            } finally {
                // 5. Clean up open streams and restore original standard interfaces
                if (outPs != null) outPs.close();
                if (outFos != null) { try { outFos.close(); } catch (IOException ignored) {} }
                
                if (errPs != null) errPs.close();
                if (errFos != null) { try { errFos.close(); } catch (IOException ignored) {} }
                
                System.setOut(originalOut);
                System.setErr(originalErr);
            }
        }
        scanner.close();
    }

    private static void executeExternalCommand(List<String> args, 
                                               String stdoutPath, boolean stdoutAppend, 
                                               String stderrPath, boolean stderrAppend) {
        try {
            ProcessBuilder pb = new ProcessBuilder(args);
            
            // Map external stdout targets
            if (stdoutPath != null) {
                File file = new File(stdoutPath);
                if (stdoutAppend) {
                    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(file));
                } else {
                    pb.redirectOutput(ProcessBuilder.Redirect.to(file));
                }
            } else {
                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            }
            
            // Map external stderr targets
            if (stderrPath != null) {
                File file = new File(stderrPath);
                if (stderrAppend) {
                    pb.redirectError(ProcessBuilder.Redirect.appendTo(file));
                } else {
                    pb.redirectError(ProcessBuilder.Redirect.to(file));
                }
            } else {
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            }
            
            Process process = pb.start();
            process.waitFor();
        } catch (IOException | InterruptedException e) {
            System.err.println(args.get(0) + ": command not found");
        }
    }

    private static List<String> parseTokens(String input) {
        List<String> tokens = new ArrayList<>();
        String[] split = input.split("\\s+");
        for (String s : split) {
            if (!s.isEmpty()) {
                tokens.add(s);
            }
        }
        return tokens;
    }
}
