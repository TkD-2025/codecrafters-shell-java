import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            String input = sc.nextLine();

            List<String> parts = parseCommand(input);

            if (parts.isEmpty()) {
                continue;
            }

            String cmd = parts.get(0);

            if (cmd.equals("exit")) {
                break;
            }

            if (cmd.equals("pwd")) {
                System.out.println(currentDir.getCanonicalPath());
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

                System.out.println(sb.toString());
                continue;
            }

            if (cmd.equals("type")) {
                if (parts.size() < 2) {
                    continue;
                }

                String target = parts.get(1);

                if (target.equals("echo")
                        || target.equals("exit")
                        || target.equals("type")
                        || target.equals("pwd")
                        || target.equals("cd")) {
                    System.out.println(target + " is a shell builtin");
                } else {
                    String path = findCommand(target);

                    if (path != null) {
                        System.out.println(target + " is " + path);
                    } else {
                        System.out.println(target + ": not found");
                    }
                }

                continue;
            }

            String path = findCommand(cmd);

            if (path != null) {
                ProcessBuilder pb = new ProcessBuilder(parts);

                Map<String, String> env = pb.environment();
                File exeDir = new File(path).getParentFile();

                String oldPath = env.get("PATH");

                if (oldPath == null) {
                    env.put("PATH", exeDir.getAbsolutePath());
                } else {
                    env.put(
                            "PATH",
                            exeDir.getAbsolutePath()
                                    + File.pathSeparator
                                    + oldPath);
                }

                pb.directory(currentDir);
                pb.redirectErrorStream(true);

                Process p = pb.start();

                BufferedReader br =
                        new BufferedReader(
                                new InputStreamReader(p.getInputStream()));

                String line;

                while ((line = br.readLine()) != null) {
                    System.out.println(line);
                }

                p.waitFor();
            } else {
                System.out.println(cmd + ": command not found");
            }
        }
    }
}