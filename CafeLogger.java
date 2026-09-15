package helpers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.nio.file.*;

public class CafeLogger {
    // :: Define LogEntry as a static inner class
    public static class LogEntry {
        private final String timestamp;
        private final String message;
        private final int clientsInCafe;
        private final int clientsWaiting;
        private final Areas areas;

        public LogEntry(String message, int clientsInCafe, int clientsWaiting, Map<String, List<String>> areas) {
            this.timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            this.message = message;
            this.clientsInCafe = clientsInCafe;
            this.clientsWaiting = clientsWaiting;
            this.areas = new Areas(areas);
        }
    }

    // :: Define Areas as a static inner class
    public static class Areas {
        private final Map<String, List<String>> waitingArea;
        private final Map<String, List<String>> brewingArea;
        private final Map<String, List<String>> trayArea;

        public Areas(Map<String, List<String>> areas) {
            this.waitingArea = groupByClient(areas.getOrDefault("waitingArea", new ArrayList<>()));
            this.brewingArea = groupByClient(areas.getOrDefault("brewingArea", new ArrayList<>()));
            this.trayArea = groupByClient(areas.getOrDefault("trayArea", new ArrayList<>()));
        }

        private Map<String, List<String>> groupByClient(List<String> items) {
            Map<String, List<String>> clientOrders = new HashMap<>();
            for (String item : items) {
                int clientStart = item.lastIndexOf("(");
                int clientEnd = item.lastIndexOf(")");
                if (clientStart >= 0 && clientEnd >= 0) {
                    String clientName = item.substring(clientStart + 1, clientEnd);
                    String order = item.substring(0, clientStart).trim();
                    clientOrders.computeIfAbsent(clientName, k -> new ArrayList<>()).add(order);
                }
            }
            return clientOrders;
        }
    }

    private static final Gson gson = new GsonBuilder()
            .setPrettyPrinting()
            .create();
    private static final String JSON_LOG_FILE = "server_logs.json";
    private static final Object fileLock = new Object();

    public static void initializeLogFile() {
        synchronized(fileLock) {
            try {
                // ::Create file if it doesn't exist
                File file = new File(JSON_LOG_FILE);
                if (!file.exists()) {
                    file.createNewFile();
                    // Initialize with empty JSON array
                    try (FileWriter writer = new FileWriter(file)) {
                        writer.write("[]");
                    }
                }

                // Verify file is properly initialized
                String content = Files.readString(file.toPath());
                if (content.trim().isEmpty()) {
                    try (FileWriter writer = new FileWriter(file)) {
                        writer.write("[]");
                    }
                }

                System.out.println(":: JSON log file initialized at: " + file.getAbsolutePath());

            } catch (IOException e) {
                System.err.println(":: Critical error initializing JSON log file: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    public static void writeLog(String message, int clientsInCafe, int clientsWaiting,
                                Map<String, List<String>> areas) {
        synchronized(fileLock) {
            try {
                Path path = Paths.get(JSON_LOG_FILE);

                // ::Read existing content
                String content = Files.exists(path) ?
                        new String(Files.readAllBytes(path)) : "[]";

                // ::Ensure valid JSON array structure
                if (!content.trim().startsWith("[")) {
                    content = "[]";
                }

                // ::Remove closing bracket for append
                if (content.endsWith("]")) {
                    content = content.substring(0, content.length() - 1);
                }

                // ::Create new log entry
                LogEntry entry = new LogEntry(message, clientsInCafe, clientsWaiting, areas);
                String jsonEntry = gson.toJson(entry);

                // ::Append entry
                content = content.trim();
                if (content.length() > 1) {
                    content += ",";
                }
                content += "\n" + jsonEntry + "\n]";

                //:: Write back to file
                Files.write(path, content.getBytes());

            } catch (IOException e) {
                System.err.println(":: Error writing to JSON log: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    public static List<String> formatQueueContent(Queue<?> queue) {
        List<String> items = new ArrayList<>();
        for (Object item : queue) {
            items.add(item.toString());
        }
        return items;
    }
}