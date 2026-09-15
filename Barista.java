import java.io.*;          // :: Basic I/O operations for file and stream handling
import java.net.*;         // :: Network communication components for client-server architecture
import java.util.*;        // :: Core Java collections framework
import java.util.concurrent.*;      // :: Thread-safe collections and utilities
import java.util.concurrent.locks.*; // :: Fine-grained locking mechanisms for synchronization
import java.util.stream.Collectors;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import helpers.CafeLogger;

public class Barista {
    // :: Message routing system for notifications
    private static final Map<String, ClientHandler> activeClientHandlers = new ConcurrentHashMap<>();

    // :: Client tracking and management
    private static final Map<String, List<OrderItem>> clientOrders = new ConcurrentHashMap<>();
    private static final Set<String> connectedClients = ConcurrentHashMap.newKeySet();
    private static final Set<String> clientsWaitingForOrders = ConcurrentHashMap.newKeySet();

    // :: Preparation slots - Limited to 2 each for tea and coffee
    private static final Semaphore teaPreparationSlots = new Semaphore(2);
    private static final Semaphore coffeePreparationSlots = new Semaphore(2);

    // :: Client-specific order tracking areas
    private static final Map<String, Queue<OrderItem>> clientWaitingAreas = new ConcurrentHashMap<>();
    private static final Map<String, Queue<OrderItem>> clientBrewingAreas = new ConcurrentHashMap<>();
    private static final Map<String, Queue<OrderItem>> clientTrayAreas = new ConcurrentHashMap<>();

    // :: Logging management
    private static final ReentrantLock logLock = new ReentrantLock();
    private static final DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // :: Order tracking classes
    static class OrderItem {
        final String drink;
        final int quantity;
        final String clientName;
        volatile OrderStatus status;
        final LocalDateTime orderTime;

        OrderItem(String drink, int quantity, String clientName) {
            this.drink = drink;
            this.quantity = quantity;
            this.clientName = clientName;
            this.status = OrderStatus.WAITING;
            this.orderTime = LocalDateTime.now();
        }

        @Override
        public String toString() {
            return quantity + " " + drink + (quantity > 1 ? "s" : "");
        }
    }

    enum OrderStatus {
        WAITING,
        BREWING,
        READY
    }

    // :: Client handler registration methods for message routing
    public static void registerClientHandler(String clientName, ClientHandler handler) {
        activeClientHandlers.put(clientName, handler);
        clientConnected(clientName);
    }

    public static void deregisterClientHandler(String clientName) {
        activeClientHandlers.remove(clientName);
        clientDisconnected(clientName);
    }

    // :: Method to send notifications to specific clients
    private static void notifyClient(String clientName, String message) {
        ClientHandler handler = activeClientHandlers.get(clientName);
        if (handler != null) {
            handler.sendMessage(message);
        }
    }

    // :: Client connection management
    public static void clientConnected(String clientName) {
        connectedClients.add(clientName);
        clientWaitingAreas.put(clientName, new ConcurrentLinkedQueue<>());
        clientBrewingAreas.put(clientName, new ConcurrentLinkedQueue<>());
        clientTrayAreas.put(clientName, new ConcurrentLinkedQueue<>());
        logState("New client connected: " + clientName);
    }

    public static void clientDisconnected(String clientName) {
        connectedClients.remove(clientName);
        clientsWaitingForOrders.remove(clientName);

        List<OrderItem> pendingOrders = clientOrders.remove(clientName);
        if (pendingOrders != null) {
            handleDisconnectedClientOrders(pendingOrders);
        }

        // :: Clean up client's areas
        clientWaitingAreas.remove(clientName);
        clientBrewingAreas.remove(clientName);
        clientTrayAreas.remove(clientName);

        logState("Client disconnected: " + clientName);
    }

    // :: Handles order reallocation when a client disconnects to optimize cafe efficiency
    private static void handleDisconnectedClientOrders(List<OrderItem> pendingOrders) {
        for (OrderItem item : pendingOrders) {
            // :: Only consider brewing/ready items to avoid wasting prepared drinks
            if (item.status == OrderStatus.BREWING || item.status == OrderStatus.READY) {
                Optional<String> waitingClient = findClientWaitingForSimilarOrder(item);
                if (waitingClient.isPresent()) {
                    transferOrderToClient(item, waitingClient.get());
                }
            }
        }
    }

    // :: Finds a client waiting for the same drink type to minimize waste
    private static Optional<String> findClientWaitingForSimilarOrder(OrderItem item) {
        return clientOrders.entrySet().stream()
                .filter(entry -> entry.getValue().stream()
                        .anyMatch(order -> order.status == OrderStatus.WAITING
                                && order.drink.equals(item.drink)))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    private static void transferOrderToClient(OrderItem item, String newClient) {
        String transferMessage = "1 " + item.drink + " " +
                (item.status == OrderStatus.BREWING ? "currently brewing" : "in tray") +
                " for " + item.clientName + " has been transferred to " + newClient + "'s order";

        if (item.status == OrderStatus.BREWING) {
            clientBrewingAreas.get(item.clientName).remove(item);
            clientBrewingAreas.get(newClient).offer(item);
        } else {
            clientTrayAreas.get(item.clientName).remove(item);
            clientTrayAreas.get(newClient).offer(item);
        }

        item.status = OrderStatus.READY;
        clientOrders.get(newClient).add(item);
        logState(transferMessage);
        notifyClient(newClient, transferMessage);
    }

    // :: Order processing methods
    public static void processOrder(String order, String clientName) {
        String[] parts = order.split(" ");
        int quantity = Integer.parseInt(parts[0]);
        String drink = parts[1].toLowerCase();

        OrderItem orderItem = new OrderItem(drink, quantity, clientName);
        clientWaitingAreas.get(clientName).offer(orderItem);
        clientsWaitingForOrders.add(clientName);

        clientOrders.computeIfAbsent(clientName, k -> new CopyOnWriteArrayList<>()).add(orderItem);

        logState("order received for " + clientName + ": " + order);

        CompletableFuture.runAsync(() -> processOrderItem(orderItem));
    }

    private static void processOrderItem(OrderItem item) {
        try {
            Semaphore preparationSlot = item.drink.equals("tea") ? teaPreparationSlots : coffeePreparationSlots;
            preparationSlot.acquire();

            try {
                // :: Move from waiting to brewing
                clientWaitingAreas.get(item.clientName).remove(item);
                clientBrewingAreas.get(item.clientName).offer(item);
                item.status = OrderStatus.BREWING;
                logState("Processing: " + item + " for " + item.clientName);

                // :: Simulate preparation time
                Thread.sleep(item.drink.equals("tea") ? 30000 : 45000);

                // :: Move to tray and check completion
                clientBrewingAreas.get(item.clientName).remove(item);
                clientTrayAreas.get(item.clientName).offer(item);
                item.status = OrderStatus.READY;

                logState("Ready: " + item + " for " + item.clientName);
                checkOrderCompletion(item.clientName);
            } finally {
                preparationSlot.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logState("Order processing interrupted for " + item.clientName);
            notifyClient(item.clientName, "Error: Your order was interrupted. Please try again.");
        }
    }

    // :: Order completion check and notification
    private static void checkOrderCompletion(String clientName) {
        List<OrderItem> orders = clientOrders.get(clientName);
        if (orders != null && orders.stream().allMatch(item -> item.status == OrderStatus.READY)) {
            String orderSummary = formatOrderItems(orders);
            String completionMessage = "Order completed for " + clientName + " (" + orderSummary + "). Please collect!";

            logState(completionMessage);
            notifyClient(clientName, completionMessage);
        }
    }

    // :: Status checking and order collection
    public static String checkOrderStatus(String clientName) {
        List<OrderItem> orders = clientOrders.get(clientName);
        if (orders == null || orders.isEmpty()) {
            return "No order found for " + clientName + ".";
        }

        StringBuilder status = new StringBuilder("Order status for " + clientName + ":\n");
        Map<OrderStatus, List<OrderItem>> ordersByStatus = orders.stream()
                .collect(Collectors.groupingBy(item -> item.status));

        if (ordersByStatus.containsKey(OrderStatus.WAITING)) {
            status.append("- ")
                    .append(formatOrderItems(ordersByStatus.get(OrderStatus.WAITING)))
                    .append(" in waiting area\n");
        }

        if (ordersByStatus.containsKey(OrderStatus.BREWING)) {
            status.append("- ")
                    .append(formatOrderItems(ordersByStatus.get(OrderStatus.BREWING)))
                    .append(" currently being prepared\n");
        }

        if (ordersByStatus.containsKey(OrderStatus.READY)) {
            status.append("- ")
                    .append(formatOrderItems(ordersByStatus.get(OrderStatus.READY)))
                    .append(" currently in the tray\n");
        }

        return status.toString();
    }

    public static String collectOrder(String clientName) {
        List<OrderItem> orders = clientOrders.get(clientName);
        if (orders == null || orders.isEmpty()) {
            return "No order found for " + clientName + ".";
        }

        boolean allReady = orders.stream().allMatch(item -> item.status == OrderStatus.READY);
        if (!allReady) {
            return "Your order is not ready yet.";
        }

        clientTrayAreas.get(clientName).clear();
        clientOrders.remove(clientName);
        clientsWaitingForOrders.remove(clientName);
        logState("Order collected by " + clientName);

        return "Your order has been collected. Thank you, please come again!";
    }

    // :: Helper methods for formatting and logging
    private static String formatOrderItems(List<OrderItem> items) {
        Map<String, Integer> drinkCounts = new HashMap<>();
        for (OrderItem item : items) {
            drinkCounts.merge(item.drink, item.quantity, Integer::sum);
        }

        return drinkCounts.entrySet().stream()
                .map(e -> e.getValue() + " " + e.getKey() + (e.getValue() > 1 ? "s" : ""))
                .collect(Collectors.joining(" and "));
    }

    private static void logState(String message) {
        logLock.lock();
        try {
            String timestamp = LocalDateTime.now().format(timeFormatter);

            System.out.println("::: Barista log ::: " + message);
            System.out.println("Time: " + timestamp);
            System.out.println("Clients in café: " + connectedClients.size());
            System.out.println("Clients waiting for orders: " + clientsWaitingForOrders.size());
            System.out.println("Waiting Area: " + formatAllClientsInArea(clientWaitingAreas));
            System.out.println("Brewing Area: " + formatAllClientsInArea(clientBrewingAreas));
            System.out.println("Tray Area: " + formatAllClientsInArea(clientTrayAreas));
            System.out.println("----------------------------------------");

            writeToLogFile(timestamp, message);

            Map<String, List<String>> areas = new HashMap<>();
            areas.put("waitingArea", formatAreaForJson(clientWaitingAreas));
            areas.put("brewingArea", formatAreaForJson(clientBrewingAreas));
            areas.put("trayArea", formatAreaForJson(clientTrayAreas));

            CafeLogger.writeLog(message, connectedClients.size(), clientsWaitingForOrders.size(), areas);
        } finally {
            logLock.unlock();
        }
    }

    private static String formatAllClientsInArea(Map<String, Queue<OrderItem>> area) {
        return area.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .flatMap(e -> e.getValue().stream())
                .map(item -> item.toString() + " (" + item.clientName + ")")
                .collect(Collectors.joining(", "));
    }

    private static List<String> formatAreaForJson(Map<String, Queue<OrderItem>> area) {
        return area.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .flatMap(e -> e.getValue().stream())
                .map(item -> item.toString() + " (" + item.clientName + ")")
                .collect(Collectors.toList());
    }

    private static void writeToLogFile(String timestamp, String message) {
        try (FileWriter fw = new FileWriter("server.log", true);
             BufferedWriter bw = new BufferedWriter(fw)) {
            bw.write(String.format("[%s] %s%n", timestamp, message));
        } catch (IOException e) {
            System.err.println("Error writing to log file: " + e.getMessage());
        }
    }

    // :: Server initialization and main loop
    public static void main(String[] args) {
        CafeLogger.initializeLogFile();

        try (ServerSocket serverSocket = new ServerSocket(12345)) {
            System.out.println("::: Barista log ::: Server is starting...");
            System.out.println("::: Barista log ::: Server is running on port 12345");

            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(new ClientHandler(clientSocket)).start();
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }
}