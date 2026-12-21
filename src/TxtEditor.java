// шпора
// путь для проверки /Users/dmitrynikolaenko/Documents/VSC/novyi-test.txt
// функция это блок кода который можно вызвать
// метод это функция внутри класса
// private делает метод или поле доступным только внутри класса
// класс это описание данных и методов
// объект это экземпляр класса
// параметр это переменная которая получает аргумент при вызове метода
// аргумент это значение которое передаём методу
// цикл повторяет код пока выполняется условие
// switch выбирает действие по значению по сути if из питона
// return завершает метод и может вернуть результат
// null означает что значения нету
// исключение сообщает об ошибке во время работы
// try содержит код в котором может возникнуть ошибка (работает вместе с catch чтобы выявить ошибки)
// catch перехватывает ошибку и позволяет на неё отреагировать
// throws обозначает что метод может передать ошибку вызывающему коду
// буфер это временная память для чтения или записи
// регулярка это шаблон для поиска частей текста
// map хранит значения по ключам тут ключ это путь а значение это счётчик
// path хранит путь а files выполняет операции с файлами
// символическая ссылка это отдельный путь который указывает на другой файл
// кодировка задаёт как символы записываются в байтах мак - utf-8 \ винда CP1251

// классы для ввода вывода и работы с файлами
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// статические импорты позволяют писать константы без имени класса
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

public class TxtEditor {
    private static final String MENU = """

            1. Создать файл и записать текст
            2. Прочитать файл
            3. Дописать текст
            4. Удалить файл
            5. Информация о файле
            0. Выход
            Выберите действие:\s""";

    // регулярка берёт буквы и цифры и разрешает дефис и апостроф внутри слова
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:[-’'][\\p{L}\\p{N}]+)*");
    // перенос строки берём из настроек системы
    private static final String NEW_LINE = System.lineSeparator();
    // явно задаём кодировку вывода чтобы кириллица отображалась нормально
    private static final PrintStream OUTPUT = new PrintStream(System.out, true, UTF_8);

    // счётчик для каждого пути живёт в памяти до выхода из программы
    private final Map<Path, Integer> changes = new HashMap<>();
    // читаем ввод из консоли целыми строками
    private final BufferedReader console =
            new BufferedReader(new InputStreamReader(System.in, UTF_8));

    // отсюда запускается прога и открывается меню
    public static void main(String[] args) {
        try {
            new TxtEditor().run();
        } catch (IOException e) {
            OUTPUT.println("Не удалось прочитать ввод из консоли.");
        }
    }

    private void run() throws IOException {
        // после каждого действия снова показываем меню
        while (true) {
            OUTPUT.print(MENU);

            // конец ввода и ноль завершают работу
            String choice = console.readLine();
            if (choice == null || choice.strip().equals("0")) {
                return;
            }
            choice = choice.strip();
            // при неверном выборе возвращаемся к меню
            if (!choice.matches("[1-5]")) {
                OUTPUT.println("Выберите пункт меню от 0 до 5.");
                continue;
            }

            // путь спрашиваем только для действий с файлом
            OUTPUT.print("Путь к TXT-файлу: ");
            String filename = console.readLine();
            if (filename == null) {
                return;
            }

            // проверяем путь и вызываем метод выбранного пункта
            // ловим ошибки файла чтобы меню продолжило работать
            try {
                Path path = txtPath(filename);
                switch (choice) {
                    case "1" -> saveText(path, CREATE_NEW);
                    case "2" -> printFile(existingFile(path));
                    case "3" -> saveText(existingFile(path), APPEND);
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

    // превращаем введённый путь в абсолютный и убираем лишние части пути
    private Path txtPath(String input) {
        if (input.isBlank()) {
            throw new IllegalArgumentException("путь не указан");
        }
        Path path = Path.of(input.strip()).toAbsolutePath().normalize();
        // проверяем расширение без учёта регистра
        if (path.getFileName() == null
                || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt")) {
            throw new IllegalArgumentException("нужно указать файл с расширением .txt");
        }
        return path;
    }

    private Path existingFile(Path path) throws IOException {
        // раскрываем ссылки чтобы разные пути к файлу вели к одному счётчику
        Path realPath = path.toRealPath();
        // папки и специальные файлы не подходят
        if (!Files.isRegularFile(realPath)) {
            throw new IOException("по этому пути нет обычного файла");
        }
        return realPath;
    }

    private void saveText(Path path, StandardOpenOption mode) throws IOException {
        boolean creating = mode == CREATE_NEW;
        if (creating) {
            // убеждаемся что папка есть а файл с таким именем ещё не создан
            Path folder = path.getParent().toRealPath();
            path = folder.resolve(path.getFileName());
            if (Files.exists(path)) {
                throw new FileAlreadyExistsException(path.toString());
            }
        }

        // чтение текста одинаковое для создания и добавления
        String text = readText();
        if (text == null) {
            return;
        }
        // если ввели только точку то дописывать нечего
        if (!creating && text.isEmpty()) {
            OUTPUT.println("Текст не добавлен.");
            return;
        }
        if (!creating && needsNewLine(path)) {
            text = NEW_LINE + text;
        }

        // режим определяет создаём файл или пишем в его конец
        Files.writeString(path, text, UTF_8, WRITE, mode);
        // меняем счётчик только после успешной записи
        if (creating) {
            changes.put(path.toRealPath(), 1);
            OUTPUT.println("Файл создан.");
        } else {
            int previous = changes.getOrDefault(path, 0);
            changes.put(path, previous + 1);
            OUTPUT.println("Текст добавлен.");
        }
    }

    // перенос нужен если непустой файл заканчивается обычным символом
    private boolean needsNewLine(Path path) throws IOException {
        long size = Files.size(path);
        if (size == 0) {
            return false;
        }
        // пропускаем все байты кроме последнего
        try (InputStream input = Files.newInputStream(path)) {
            input.skipNBytes(size - 1);
            int lastByte = input.read();
            return lastByte != '\n' && lastByte != '\r';
        }
    }

    private void printFile(Path path) throws IOException {
        // такой try сам закрывает файл после чтения
        try (BufferedReader reader = Files.newBufferedReader(path, UTF_8)) {
            OUTPUT.println("Содержимое файла");
            String line;
            // выводим строки по очереди пока не дойдём до конца файла
            while ((line = reader.readLine()) != null) {
                OUTPUT.println(line);
            }
        }
    }

    private void deleteFile(Path path) throws IOException {
        Path realPath = existingFile(path);
        // удаление ссылки оставляет сам файл и его счётчик
        boolean isLink = Files.isSymbolicLink(path);
        Files.delete(path);
        if (!isLink) {
            changes.remove(realPath);
        }
        OUTPUT.println("Файл удалён.");
    }

    private void printInfo(Path path) throws IOException {
        long words = 0;
        // считаем по строкам чтобы не хранить весь файл в памяти
        try (BufferedReader reader = Files.newBufferedReader(path, UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                // каждое совпадение с регуляркой считаем одним словом
                Matcher matcher = WORD.matcher(line);
                while (matcher.find()) {
                    words++;
                }
            }
        }
        OUTPUT.println("Слов в файле: " + words);
        // у файла без изменений за сессию счётчик равен нулю
        OUTPUT.println("Изменений за сессию: " + changes.getOrDefault(path, 0));
    }

    private String readText() throws IOException {
        OUTPUT.println("Введите текст. Для сохранения введите точку на отдельной строке.");
        // собираем строки в один текст вместе с переносами
        StringBuilder text = new StringBuilder();
        String line;
        while ((line = console.readLine()) != null) {
            // отдельная точка заканчивает ввод и сама в текст не попадает
            if (line.equals(".")) {
                return text.toString();
            }
            text.append(line).append(NEW_LINE);
        }
        // если ввод оборвался без точки то текст не сохраняем
        return null;
    }
}
