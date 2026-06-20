import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        
        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }
            
            // Basic parsing by space (Note: for complex quoting stages, 
            // you'll want a more robust parser, but this aligns with the current logic)
            String[] tokens = input.split("\\s+");
            String command = tokens[0];
            
            if (command.equals("exit")) {
                if (tokens.length > 1 && tokens[1].equals("0")) {
                    System.exit(0);
                }
                System.exit(0);
            } else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            } else if (command.equals("cd")) {
                handleCd(tokens);
            } else if (command.equals("echo")) {
                handleEcho(input, tokens);
            } else {
                // Handle external commands and redirections (like 2>)
                handleExternalCommand(tokens);
            }
        }
    }

    private static void handleCd(String[] tokens) {
        String targetDir;
        if (tokens.length < 2 || tokens[1].equals("~")) {
            // FIX: Handle the ~ shortcut by fetching the USER home directory
            targetDir = System.getenv("HOME");
            if (targetDir == null) {
                targetDir = System.getProperty("user.home");
            }
        } else {
            targetDir = tokens[1];
        }

        File dir = new File(targetDir);
        if (dir.isAbsolute()) {
            if (dir.exists() && dir.isDirectory()) {
                System.setProperty("user.dir", dir.getAbsolutePath());
            } else {
                System.out.println("cd: " + tokens[1] + ": No such file or directory");
            }
        } else {
            // Relative path handling
            File currentDir = new File(System.getProperty("user.dir"));
            File newDir = new File(currentDir, targetDir);
            try {
                if (newDir.exists() && newDir.isDirectory()) {
                    System.setProperty("user.dir", newDir.getCanonicalPath());
                } else {
                    System.out.println("cd: " + tokens[1] + ": No such file or directory");
                }
            } catch (IOException e) {
                System.out.println("cd: " + tokens[1] + ": No such file or directory");
            }
        }
    }

    private static void handleEcho(String input, String[] tokens) {
        // Simple echo parsing. Check if stdout/stderr redirection is present to skip printing here
        boolean hasRedirection = false;
        for (String token : tokens) {
            if (token.equals(">") || token.equals("1>") || token.equals("2>")) {
                hasRedirection = true;
                break;
            }
        }
        
        if (!hasRedirection) {
            System.out.println(input.substring(5).trim());
        } else {
            // Let the external/redirection command process handle it if it involves files
            handleExternalCommand(tokens);
        }
    }

    private static void handleExternalCommand(String[] tokens) {
        List<String> commandArgs = new ArrayList<>();
        String stderrRedirectFile = null;
        String stdoutRedirectFile = null;

        // Separate command arguments from redirection operators
        for (int i = 0; i < tokens.length; i++) {
            if (tokens[i].equals("2>")) {
                if (i + 1 < tokens.length) {
                    stderrRedirectFile = tokens[i + 1];
                    i++; // Skip file token
                }
            } else if (tokens[i].equals(">") || tokens[i].equals("1>")) {
                if (i + 1 < tokens.length) {
                    stdoutRedirectFile = tokens[i + 1];
                    i++; // Skip file token
                }
            } else {
                commandArgs.add(tokens[i]);
            }
        }

        // Search for executable in PATH
        String fullPath = getPath(commandArgs.get(0));
        if (fullPath == null) {
            System.out.println(commandArgs.get(0) + ": command not found");
            return;
        }

        commandArgs.set(0, fullPath);

        try {
            ProcessBuilder pb = new ProcessBuilder(commandArgs);
            pb.directory(new File(System.getProperty("user.dir")));

            // Handle Stderr Redirection (2>)
            if (stderrRedirectFile != null) {
                File errFile = new File(stderrRedirectFile);
                // Ensure parent directories exist
                if (errFile.getParentFile() != null) {
                    errFile.getParentFile().mkdirs();
                }
                pb.redirectError(ProcessBuilder.Redirect.to(errFile));
            } else {
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            }

            // Handle Stdout Redirection (>)
            if (stdoutRedirectFile != null) {
                File outFile = new File(stdoutRedirectFile);
                if (outFile.getParentFile() != null) {
                    outFile.getParentFile().mkdirs();
                }
                pb.redirectOutput(ProcessBuilder.Redirect.to(outFile));
            } else {
                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            }

            Process process = pb.start();
            process.waitFor();

        } catch (Exception e) {
            System.out.println(commandArgs.get(0) + ": command not found");
        }
    }

    private static String getPath(String command) {
        // Check built-in commands
        if (command.equals("echo") || command.equals("exit") || command.equals("pwd") || command.equals("cd")) {
            return command; 
        }
        
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;

        String[] paths = pathEnv.split(":");
        for (String path : paths) {
            File file = new File(path, command);
            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }
        return null;
    }
}