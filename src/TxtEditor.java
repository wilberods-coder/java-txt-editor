// шпора
// функция это блок кода который можно вызвать
// метод это функция внутри класса
// класс это описание данных и методов
// объект это экземпляр класса
// параметр это переменная которая получает аргумент при вызове метода
// аргумент это значение которое передаём методу
// переменная это имя под которым хранится значение
// константа это значение которое задаётся один раз
// цикл повторяет код пока выполняется условие
// switch выбирает действие по значению
// return завершает метод и может вернуть результат
// null означает что значения нет
// исключение сообщает об ошибке во время работы
// try содержит код в котором может возникнуть ошибка
// catch перехватывает ошибку и позволяет на неё отреагировать
// throws обозначает что метод может передать ошибку вызывающему коду
// буфер это временная память для чтения или записи
// регулярка это шаблон для поиска частей текста
// map хранит значения по ключам тут ключ это путь а значение это счётчик
// path хранит путь а files выполняет операции с файлами
// символическая ссылка это отдельный путь который указывает на другой файл
// кодировка задаёт как символы записываются в байтах

// классы для ввода вывода и работы с файлами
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

// статические импорты позволяют писать константы без имени класса
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

public class TxtEditor {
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
            OUTPUT.print("""

                    1. Создать файл и записать текст
                    2. Прочитать файл
                    3. Дописать текст
                    4. Удалить файл
                    5. Информация о файле
                    0. Выход
                    Выберите действие:\s""");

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

    private void createFile(Path path) throws IOException {
        // находим существующую папку и добавляем к ней имя нового файла
        Path target = path.getParent().toRealPath().resolve(path.getFileName());
        if (Files.exists(target)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        // сначала читаем весь ввод чтобы не создать файл если ввод оборвался
        String text = readText();
        if (text == null) {
            return;
        }
        // режим создания не даёт перезаписать файл если он уже появился
        Files.writeString(target, text, UTF_8, WRITE, CREATE_NEW);
        // создание вместе с записью считаем за одно изменение
        changes.put(target.toRealPath(), 1);
        OUTPUT.println("Файл создан.");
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

    private void appendText(Path path) throws IOException {
        String text = readText();
        if (text == null) {
            return;
        }
        // если ввели только точку то дописывать нечего
        if (text.isEmpty()) {
            OUTPUT.println("Текст не добавлен.");
            return;
        }
        // смотрим последний байт без чтения всего файла
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
            if (file.length() > 0) {
                file.seek(file.length() - 1);
                int lastByte = file.read();
                // отделяем новый текст если файл не кончается переносом строки
                if (lastByte != '\n' && lastByte != '\r') {
                    text = NEW_LINE + text;
                }
            }
        }
        // режим добавления пишет в конец файла и сохраняет старый текст
        Files.writeString(path, text, UTF_8, WRITE, APPEND);
        // после записи прибавляем один или заводим счётчик если его ещё нет
        changes.merge(path, 1, Integer::sum);
        OUTPUT.println("Текст добавлен.");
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
