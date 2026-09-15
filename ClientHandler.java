import java.io.*;
import java.net.*;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.regex.*;

public class ClientHandler implements Runnable {
    // :: Communication components
    private final Socket clientSocket;
    private final BufferedReader in;
    private final PrintWriter out;
    private String clientName;

    // :: State tracking
    private boolean hasCleanedUp = false;
    private volatile boolean isRunning = true;

    // :: Message queue for handling asynchronous server notifications
    private final BlockingQueue<String> messageQueue = new LinkedBlockingQueue<>();

    // :: Order validation patterns
    private static final String ORDER_REGEX =
            "^order\\s+(\\d+)\\s+(tea|teas|coffee|coffees)(\\s+and\\s+\\d+\\s+(tea|teas|coffee|coffees))*$";
    private static final Pattern ORDER_PATTERN = Pattern.compile(ORDER_REGEX);
    private static final Pattern ITEM_PATTERN =
            Pattern.compile("(\\d+)\\s+(tea|teas|coffee|coffees)");

    private static final String PROMPT_PREFIX = ":: ";

    public ClientHandler(Socket socket) throws IOException {
        this.clientSocket = socket;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.out = new PrintWriter(new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream())), true);
    }

    public void sendMessage(String message) {
        try {
            messageQueue.put(message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        try {
            // :: Start the message handling thread for asynchronous notifications
            Thread messageHandler = new Thread(this::handleMessages);
            messageHandler.setDaemon(true);
            messageHandler.start();

            // :: Initial welcome sequence
            out.println("Welcome to the Virtual Café! Please enter your name:");
            clientName = in.readLine();

            if (clientName == null || clientName.trim().isEmpty()) {
                out.println("Error : Invalid name. Connection terminated.");
                return;
            }

            Barista.registerClientHandler(clientName, this);

            out.println("Welcome, " + clientName + ", esteemed customer! May I have your order, please?");
            out.println("Enter a command (order, status, collect, exit):");

            String command;
            while (isRunning && (command = in.readLine()) != null) {
                if (!command.trim().isEmpty()) {
                    if (!processCommand(command.trim())) {
                        break;
                    }
                }
            }
        } catch (IOException e) {
            if (isRunning) {
                System.err.println("Error handling client " + clientName + ": " + e.getMessage());
            }
        } finally {
            cleanup();
        }
    }

    // :: Revised message handling method without TimeUnit
    private void handleMessages() {
        while (isRunning) {
            try {
                // Wait for messages from the queue
                String message = messageQueue.take();
                if (message != null && out != null) {
                    synchronized (out) {
                        out.println(message);
                        out.println("Enter a command (order, status, collect, exit):");
                        out.flush();
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void handleOrder(String input) {
        String orderPart = input.trim().toLowerCase();

        // :: Validate order format
        if (!ORDER_PATTERN.matcher(orderPart).matches()) {
            out.println("Error : Invalid order format. Please use format like:");
            out.println("- order 1 tea");
            out.println("- order 1 coffee");
            out.println("- order 1 tea and 1 coffee");
            out.println("- order 2 teas and 3 coffees");
            out.println("Enter a command (order, status, collect, exit):");
            return;
        }

        try {
            // :: Process order quantities and build order map
            Map<String, Integer> orderMap = new HashMap<>();
            Matcher matcher = ITEM_PATTERN.matcher(orderPart);

            while (matcher.find()) {
                int quantity = Integer.parseInt(matcher.group(1));
                String drink = matcher.group(2).replaceAll("s$", "");

                if (quantity <= 0) {
                    out.println("Error : Please specify a positive quantity.");
                    out.println("Enter a command (order, status, collect, exit):");
                    return;
                }

                orderMap.merge(drink, quantity, Integer::sum);
            }

            // :: Build order confirmation message
            StringBuilder confirmation = new StringBuilder();
            boolean isFirst = true;

            // :: Process each ordered item
            for (Map.Entry<String, Integer> entry : orderMap.entrySet()) {
                String drink = entry.getKey();
                int quantity = entry.getValue();

                // :: Send order to Barista for processing
                Barista.processOrder(quantity + " " + drink, clientName);

                if (!isFirst) {
                    confirmation.append(" and ");
                }
                confirmation.append(quantity)
                        .append(" ")
                        .append(drink)
                        .append(quantity > 1 ? "s" : "");
                isFirst = false;
            }

            // :: Send confirmation to client
            out.println("order received for " + clientName + " (" + confirmation + ")");
            out.println("Enter a command (order, status, collect, exit):");

        } catch (Exception e) {
            out.println("Error : Unable to process order. Please try again.");
            out.println("Enter a command (order, status, collect, exit):");
        }
    }

    private boolean processCommand(String command) {
        if (command == null || command.isEmpty()) {
            return true;
        }

        String lowerCommand = command.toLowerCase().trim();

        try {
            if (lowerCommand.equals("order status") || lowerCommand.equals("status")) {
                String status = Barista.checkOrderStatus(clientName);
                synchronized(out) {
                    out.println(status);
                    out.println("Enter a command (order, status, collect, exit):");
                }
            } else if (lowerCommand.equals("collect")) {
                String result = Barista.collectOrder(clientName);
                synchronized(out) {
                    out.println(result);
                    out.println("Enter a command (order, status, collect, exit):");
                }
            } else if (lowerCommand.equals("exit")) {
                isRunning = false;
                return false;
            } else if (lowerCommand.equals("order")) {
                out.println("Error : Please specify what you would like to order.");
                out.println("Enter a command (order, status, collect, exit):");
            } else if (lowerCommand.startsWith("order ")) {
                handleOrder(command);
            } else {
                out.println("Error : Unable to compute client command, please retry.");
                out.println("Enter a command (order, status, collect, exit):");
            }
        } catch (Exception e) {
            out.println("Error : Unable to compute client command, please retry.");
            System.err.println("Command processing error for " + clientName + ": " + e.getMessage());
            out.println("Enter a command (order, status, collect, exit):");
        }

        return true;
    }

    private void cleanup() {
        if (!hasCleanedUp) {
            try {
                hasCleanedUp = true;
                isRunning = false;

                // :: Deregister from Barista's message routing system
                if (clientName != null) {
                    Barista.deregisterClientHandler(clientName);
                }

                // :: Close socket connection
                if (!clientSocket.isClosed()) {
                    clientSocket.close();
                }
            } catch (IOException e) {
                System.err.println("Error during cleanup for " + clientName + ": " + e.getMessage());
            }
        }
    }
}