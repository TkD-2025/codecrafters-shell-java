import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    static File currentDir = new File(System.getProperty("user.dir"));

    static String findCommand(String cmd) {
        String pathEnv = System.getenv("PATH");

        if (pathEnv == null) {
            return null;
        }

        String[] paths = pathEnv.split(File.pathSeparator);

        for (String path : paths) {
            File file = new File(path, cmd);

            if (file.exists() && file.isFile() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }

        return null;
    }

    static List<String> parseCommand(String input) {
        List<String> args = new ArrayList<>();
        StringBuilder cur = new StringBuilder();

        boolean inSingle = false;
        boolean inDouble = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            if (inSingle) {
                if (c == '\'') {
                    inSingle = false;
                } else {
                    cur.append(c);
                }
                continue;
            }

            if (inDouble) {
                if (c == '\\') {
                    if (i + 1 < input.length()) {
                        char next = input.charAt(i + 1);

                        if (next == '"' || next == '\\') {
                            cur.append(next);
                            i++;
                        } else {
                            cur.append('\\');
                        }
                    } else {
                        cur.append('\\');
                    }
                    continue;
                }

                if (c == '"') {
                    inDouble = false;
                } else {
                    cur.append(c);
                }
                continue;
            }

            if (c == '\'') {
                inSingle = true;
                continue;
            }

            if (c == '"') {
                inDouble = true;
                continue;
            }

            if (c == '\\') {
                if (i + 1 < input.length()) {
                    cur.append(input.charAt(i + 1));
                    i++;
                }
                continue;
            }

            if (Character.isWhitespace(c)) {
                if (cur.length() > 0) {
                    args.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }

        if (cur.length() > 0) {
            args.add(cur.toString());
        }

        return args;
    }

    static void writeOutputToFile(String content, String fileName) throws Exception {
        File file;

        if (new File(fileName).isAbsolute()) {
            file = new File(fileName);
        } else {
            file = new File(currentDir, fileName);
        }

        try (FileWriter fw = new FileWriter(file, false)) {
            fw.write(content);
        }
    }

    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            String input = sc.nextLine();

            List<String> parts = parseCommand(input);

            if (parts.isEmpty()) {
                continue;
            }

            String redirectFile = null;

            for (int i = 0; i < parts.size(); i++) {
                if (parts.get(i).equals(">") || parts.get(i).equals("1>")) {
                    if (i + 1 < parts.size()) {
                        redirectFile = parts.get(i + 1);
                    }

                    parts = new ArrayList<>(parts.subList(0, i));
                    break;
                }
            }

            if (parts.isEmpty()) {
                continue;
            }

            String cmd = parts.get(0);

            if (cmd.equals("exit")) {
                break;
            }

            if (cmd.equals("pwd")) {
                String output = currentDir.getCanonicalPath();

                if (redirectFile != null) {
                    writeOutputToFile(output + System.lineSeparator(), redirectFile);
                } else {
                    System.out.println(output);
                }

                continue;
            }

            if (cmd.equals("cd")) {
                if (parts.size() < 2) {
                    continue;
                }

                String dir = parts.get(1);

                File newDir;

                if (dir.equals("~")) {
                    newDir = new File(System.getenv("HOME"));
                } else if (new File(dir).isAbsolute()) {
                    newDir = new File(dir);
                } else {
                    newDir = new File(currentDir, dir);
                }

                if (newDir.exists() && newDir.isDirectory()) {
                    currentDir = newDir.getCanonicalFile();
                } else {
                    System.out.println("cd: " + dir + ": No such file or directory");
                }

                continue;
            }

            if (cmd.equals("echo")) {
                StringBuilder sb = new StringBuilder();

                for (int i = 1; i < parts.size(); i++) {
                    if (i > 1) {
                        sb.append(" ");
                    }
                    sb.append(parts.get(i));
                }

                String output = sb.toString();

                if (redirectFile != null) {
                    writeOutputToFile(output + System.lineSeparator(), redirectFile);
                } else {
                    System.out.println(output);
                }

                continue;
            }

            if (cmd.equals("type")) {
                if (parts.size() < 2) {
                    continue;
                }

                String target = parts.get(1);
                String output;

                if (target.equals("echo")
                        || target.equals("exit")
                        || target.equals("type")
                        || target.equals("pwd")
                        || target.equals("cd")) {
                    output = target + " is a shell builtin";
                } else {
                    String path = findCommand(target);

                    if (path != null) {
                        output = target + " is " + path;
                    } else {
                        output = target + ": not found";
                    }
                }

                if (redirectFile != null) {
                    writeOutputToFile(output + System.lineSeparator(), redirectFile);
                } else {
                    System.out.println(output);
                }

                continue;
            }

            String path = findCommand(cmd);

if (path != null) {

    List<String> command = new ArrayList<>();
    command.add(cmd);

    for (int i = 1; i < parts.size(); i++) {
        command.add(parts.get(i));
    }

    ProcessBuilder pb = new ProcessBuilder(command);

    File exeDir = new File(path).getParentFile();

    String oldPath = pb.environment().get("PATH");

    if (oldPath == null) {
        pb.environment().put(
                "PATH",
                exeDir.getAbsolutePath());
    } else {
        pb.environment().put(
                "PATH",
                exeDir.getAbsolutePath()
                        + File.pathSeparator
                        + oldPath);
    }

    pb.directory(currentDir);

    Process p = pb.start();
                BufferedReader outReader =
                        new BufferedReader(
                                new InputStreamReader(p.getInputStream()));

                BufferedReader errReader =
                        new BufferedReader(
                                new InputStreamReader(p.getErrorStream()));

                StringBuilder stdout = new StringBuilder();

                String line;

                while ((line = outReader.readLine()) != null) {
                    stdout.append(line).append(System.lineSeparator());
                }

                while ((line = errReader.readLine()) != null) {
                    System.out.println(line);
                }

                p.waitFor();

                if (redirectFile != null) {
                    writeOutputToFile(stdout.toString(), redirectFile);
                } else {
                    System.out.print(stdout.toString());
                }

            } else {
                System.out.println(cmd + ": command not found");
            }
        }
    }
}