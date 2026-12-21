import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.RandomAccessFile;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

public class TxtEditor {
    // Слова могут содержать буквы цифры и дефис внутри
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:[-’'][\\p{L}\\p{N}]+)*");
    private static final String NEW_LINE = System.lineSeparator();
    private static final PrintStream OUTPUT = new PrintStream(System.out, true, UTF_8);

    // Счётчик хранится в памяти до выхода из программы
    private final Map<Path, Integer> changes = new HashMap<>();
    private final BufferedReader console =
            new BufferedReader(new InputStreamReader(System.in, UTF_8));

    public static void main(String[] args) {
        try {
            new TxtEditor().run();
        } catch (IOException e) {
            OUTPUT.println("Не удалось прочитать ввод из консоли.");
        }
    }

    private void run() throws IOException {
        while (true) {
            OUTPUT.print("""

                    1. Создать файл и записать текст
                    2. Прочитать файл
                    3. Дописать текст
                    4. Удалить файл
                    5. Информация о файле
                    0. Выход
                    Выберите действие:\s""");

            String choice = console.readLine();
            if (choice == null || choice.strip().equals("0")) {
                return;
            }
            choice = choice.strip();
            if (!choice.matches("[1-5]")) {
                OUTPUT.println("Выберите пункт меню от 0 до 5.");
                continue;
            }

            OUTPUT.print("Путь к TXT-файлу: ");
            String filename = console.readLine();
            if (filename == null) {
                return;
            }

            // Ошибка с файлом возвращает пользователя в меню
            try {
                Path path = txtPath(filename);
                switch (choice) {
                    case "1" -> createFile(path);
                    case "2" -> printFile(existingFile(path));
                    case "3" -> appendText(existingFile(path));
                    case "4" -> deleteFile(path);
                    case "5" -> printInfo(existingFile(path));
                }
            } catch (FileAlreadyExistsException e) {
                OUTPUT.println("Файл с таким именем уже существует.");
            } catch (NoSuchFileException e) {
                OUTPUT.println("Файл или папка не найдены.");
            } catch (AccessDeniedException | SecurityException e) {
                OUTPUT.println("Нет доступа к файлу или папке.");
            } catch (IllegalArgumentException e) {
                OUTPUT.println("Проверьте путь: " + e.getMessage());
            } catch (IOException e) {
                OUTPUT.println("Не удалось выполнить операцию: " + e.getMessage());
            }
        }
    }

    private Path txtPath(String input) {
        if (input.isBlank()) {
            throw new IllegalArgumentException("путь не указан");
        }
        Path path = Path.of(input.strip()).toAbsolutePath().normalize();
        if (path.getFileName() == null
                || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new IllegalArgumentException("нужно указать файл с расширением .txt");
        }
        return path;
    }

    private Path existingFile(Path path) throws IOException {
        // Полный путь нужен чтобы вести один счётчик для разных записей пути
        Path realPath = path.toRealPath();
        if (!Files.isRegularFile(realPath)) {
            throw new IOException("по этому пути нет обычного файла");
        }
        return realPath;
    }

    private void createFile(Path path) throws IOException {
        Path target = path.getParent().toRealPath().resolve(path.getFileName());
        if (Files.exists(target)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        String text = readText();
        if (text == null) {
            return;
        }
        // CREATE_NEW защищает существующий файл от перезаписи
        Files.writeString(target, text, UTF_8, WRITE, CREATE_NEW);
        changes.put(target.toRealPath(), 1);
        OUTPUT.println("Файл создан.");
    }

    private void printFile(Path path) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path, UTF_8)) {
            OUTPUT.println("Содержимое файла");
            String line;
            while ((line = reader.readLine()) != null) {
                OUTPUT.println(line);
            }
        }
    }

    private void appendText(Path path) throws IOException {
        String text = readText();
        if (text == null) {
            return;
        }
        if (text.isEmpty()) {
            OUTPUT.println("Текст не добавлен.");
            return;
        }
        // Проверяем последний байт чтобы добавить перенос только при необходимости
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
            if (file.length() > 0) {
                file.seek(file.length() - 1);
                int lastByte = file.read();
                if (lastByte != '\n' && lastByte != '\r') {
                    text = NEW_LINE + text;
                }
            }
        }
        Files.writeString(path, text, UTF_8, WRITE, APPEND);
        changes.merge(path, 1, Integer::sum);
        OUTPUT.println("Текст добавлен.");
    }

    private void deleteFile(Path path) throws IOException {
        Path realPath = existingFile(path);
        boolean isLink = Files.isSymbolicLink(path);
        Files.delete(path);
        if (!isLink) {
            changes.remove(realPath);
        }
        OUTPUT.println("Файл удалён.");
    }

    private void printInfo(Path path) throws IOException {
        long words = 0;
        // Читаем по строкам чтобы не держать весь файл в памяти
        try (BufferedReader reader = Files.newBufferedReader(path, UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                Matcher matcher = WORD.matcher(line);
                while (matcher.find()) {
                    words++;
                }
            }
        }
        OUTPUT.println("Слов в файле: " + words);
        OUTPUT.println("Изменений за сессию: " + changes.getOrDefault(path, 0));
    }

    private String readText() throws IOException {
        OUTPUT.println("Введите текст. Для сохранения введите точку на отдельной строке.");
        StringBuilder text = new StringBuilder();
        String line;
        while ((line = console.readLine()) != null) {
            if (line.equals(".")) {
                return text.toString();
            }
            text.append(line).append(NEW_LINE);
        }
        return null;
    }
}
