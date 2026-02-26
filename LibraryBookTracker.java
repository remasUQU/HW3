import java.io.*;
import java.time.LocalDateTime;
import java.util.*;

public class LibraryBookTracker {

    // Shared catalog between both threads
    static List<Book> catalog = new ArrayList<>();

    static int validRecords = 0;
    static int searchResults = 0;
    static int booksAdded = 0;
    static int errorCount = 0;

    public static void main(String[] args) {

        try {

            if (args.length < 2)
                throw new InsufficientArgumentsException("Two arguments required.");

            if (!args[0].endsWith(".txt"))
                throw new InvalidFileNameException("File must end with .txt");

            File catalogFile = new File(args[0]);

            if (catalogFile.getParentFile() != null)
                catalogFile.getParentFile().mkdirs();

            catalogFile.createNewFile();

            File errorLog = new File(
                    catalogFile.getParent() == null ?
                            "errors.log" :
                            catalogFile.getParent() + File.separator + "errors.log");

            errorLog.createNewFile();

            // ================= THREAD 1 =================
            Thread fileThread = new Thread(
                    new FileReaderThread(catalogFile, errorLog));

            fileThread.start();
            fileThread.join();   // Wait until reading finishes

            // ================= THREAD 2 =================
            Thread opThread = new Thread(
                    new OperationAnalyzerThread(args[1], catalogFile, errorLog));

            opThread.start();
            opThread.join();     // Wait until operation finishes

        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        } finally {
            printStatistics();
            System.out.println("Thank you for using the Library Book Tracker.");
        }
    }

    // ================= THREAD 1 =================
    static class FileReaderThread implements Runnable {

        private File file;
        private File errorLog;

        public FileReaderThread(File file, File errorLog) {
            this.file = file;
            this.errorLog = errorLog;
        }

        public void run() {

            try (BufferedReader br = new BufferedReader(new FileReader(file))) {

                String line;

                while ((line = br.readLine()) != null) {
                    try {
                        Book b = parseBook(line);
                        catalog.add(b);
                        validRecords++;
                    } catch (Exception e) {
                        logError(errorLog, line, e);
                    }
                }

            } catch (IOException e) {
                System.out.println("File reading error.");
            }
        }
    }

    // ================= THREAD 2 =================
    static class OperationAnalyzerThread implements Runnable {

        private String argument;
        private File file;
        private File errorLog;

        public OperationAnalyzerThread(String argument, File file, File errorLog) {
            this.argument = argument;
            this.file = file;
            this.errorLog = errorLog;
        }

        public void run() {

            try {

                if (argument.matches("\\d{13}")) {
                    searchByISBN(argument);
                }
                else if (argument.contains(":")) {
                    addBook(argument, file);
                }
                else {
                    searchByTitle(argument);
                }

            } catch (Exception e) {
                try {
                    logError(errorLog, argument, e);
                } catch (IOException ignored) {}
            }
        }
    }

    // ================= BUSINESS LOGIC =================

    private static Book parseBook(String line) throws Exception {

        String[] parts = line.split(":");

        if (parts.length != 4)
            throw new MalformedBookEntryException("Incorrect format.");

        String title = parts[0].trim();
        String author = parts[1].trim();
        String isbn = parts[2].trim();

        int copies;

        try {
            copies = Integer.parseInt(parts[3].trim());
        } catch (NumberFormatException e) {
            throw new MalformedBookEntryException("Copies must be integer.");
        }

        if (title.isEmpty())
            throw new MalformedBookEntryException("Title is empty.");

        if (author.isEmpty())
            throw new MalformedBookEntryException("Author is empty.");

        if (!isbn.matches("\\d{13}"))
            throw new InvalidISBNException("ISBN must be 13 digits.");

        if (copies <= 0)
            throw new MalformedBookEntryException("Copies must be positive.");

        return new Book(title, author, isbn, copies);
    }

    private static void searchByTitle(String keyword) {

        printHeader();

        for (Book b : catalog) {
            if (b.getTitle().toLowerCase().contains(keyword.toLowerCase())) {
                System.out.println(b);
                searchResults++;
            }
        }
    }

    private static void searchByISBN(String isbn) throws Exception {

        List<Book> found = new ArrayList<>();

        for (Book b : catalog)
            if (b.getIsbn().equals(isbn))
                found.add(b);

        if (found.size() > 1)
            throw new DuplicateISBNException("Duplicate ISBN found.");

        printHeader();

        if (found.size() == 1) {
            System.out.println(found.get(0));
            searchResults = 1;
        }
    }

    private static void addBook(String record, File file) throws Exception {

        Book newBook = parseBook(record);

        catalog.add(newBook);
        booksAdded = 1;

        catalog.sort(Comparator.comparing(Book::getTitle));

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(file))) {
            for (Book b : catalog) {
                bw.write(b.getTitle() + ": " +
                        b.getAuthor() + ": " +
                        b.getIsbn() + ":" +
                        b.getCopies());
                bw.newLine();
            }
        }

        printHeader();
        System.out.println(newBook);
    }

    private static void logError(File errorLog, String text, Exception e)
            throws IOException {

        try (BufferedWriter bw =
                     new BufferedWriter(new FileWriter(errorLog, true))) {

            bw.write("[" + LocalDateTime.now() + "] \"" +
                    text + "\" " +
                    e.getClass().getSimpleName() +
                    ": " + e.getMessage());
            bw.newLine();
        }

        errorCount++;
    }

    private static void printHeader() {
        System.out.printf("%-30s %-20s %-15s %5s%n",
                "Title", "Author", "ISBN", "Copies");
        System.out.println("--------------------------------------------------------------");
    }

    private static void printStatistics() {
        System.out.println("\nStatistics:");
        System.out.println("Valid records processed: " + validRecords);
        System.out.println("Search results: " + searchResults);
        System.out.println("Books added: " + booksAdded);
        System.out.println("Errors encountered: " + errorCount);
    }
}