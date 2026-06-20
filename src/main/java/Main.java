import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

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

            if (input.startsWith("echo ")) {
                System.out.println(input.substring(5));
                continue;
            }

            if (input.startsWith("type ")) {
                String cmd = input.substring(5);

                if (cmd.equals("echo") || cmd.equals("exit") || cmd.equals("type")) {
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
                List<String> command = new ArrayList<>();
                command.add(cmd);

                for (int i = 1; i < parts.length; i++) {
                    command.add(parts[i]);
                }

                ProcessBuilder pb = new ProcessBuilder(command);
                pb.directory(new File(new File(path).getParent()));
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