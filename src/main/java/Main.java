import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    static String findCommand(String cmd) {
        String pathEnv = System.getenv("PATH");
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
                    continue;
                }

                String path = findCommand(cmd);

                if (path != null) {
                    System.out.println(cmd + " is " + path);
                } else {
                    System.out.println(cmd + ": not found");
                }

                continue;
            }

            String[] parts = input.split(" ");
            String cmd = parts[0];

            String path = findCommand(cmd);

            if (path != null) {
                List<String> command = new ArrayList<>();
                command.add(path);

                for (String part : parts) {
                    command.add(part);
                }

                command.remove(1);

                ProcessBuilder pb = new ProcessBuilder(command);
                pb.redirectErrorStream(true);

                Process p = pb.start();

                BufferedReader br = new BufferedReader(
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