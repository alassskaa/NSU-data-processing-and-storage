package xml1;

import java.nio.file.*;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Использование: java -cp out xml1.Main input.xml output.xml");
        }
        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);
        if (Files.exists(output) && Files.isSameFile(input, output))
            throw new IllegalArgumentException("Нужны разные файлы для входа и результата");
        Registry registry = PeopleReader.read(input);
        PeopleWriter.write(output, registry.people.values());
        System.out.println("Записано людей: " + registry.people.size());
    }
}
