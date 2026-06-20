import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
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

    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            String input = sc.nextLine();

            if (input.equals("exit")) {
                break;
            }

            if (input.equals("pwd")) {
                System.out.println(currentDir.getCanonicalPath());
                continue;
            }

            if (input.startsWith("cd ")) {
                String dir = input.substring(3);

                File newDir;

                if (dir.equals("~")) {
                    newDir = new File(System.getProperty("user.home"));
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

            if (input.startsWith("echo ")) {
                System.out.println(input.substring(5));
                continue;
            }

            if (input.startsWith("type ")) {
                String cmd = input.substring(5);

                if (cmd.equals("echo")
                        || cmd.equals("exit")
                        || cmd.equals("type")
                        || cmd.equals("pwd")
                        || cmd.equals("cd")) {
                    System.out.println(cmd + " is a shell builtin");
                } else {
                    String path = findCommand(cmd);

                    if (path != null) {
                        System.out.println(cmd + " is " + path);
                    } else {
                        System.out.println(cmd + ": not found");
                    }
                }

                continue;
            }

            String[] parts = input.split(" ");
            String cmd = parts[0];

            String path = findCommand(cmd);

            if (path != null) {
                ProcessBuilder pb = new ProcessBuilder(parts);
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
                System.out.println(input + ": command not found");
            }
        }
    }
}