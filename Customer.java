import java.io.*;
import java.net.*;

public class Customer {
    // :: Network configuration constants
    private static final String SERVER_ADDRESS = "localhost";
    private static final int SERVER_PORT = 12345;
    private static final String PROMPT_PREFIX = ":: ";

    // :: Communication and state variables
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private BufferedReader userInput;
    private volatile boolean isRunning = true;
    private volatile boolean isInterrupted = false;
    private volatile boolean exitCommandIssued = false;  // Tracks if exit was requested by user
    private Thread serverListener;

    public Customer() throws IOException {
        // :: Initialize network socket and communication streams
        socket = new Socket(SERVER_ADDRESS, SERVER_PORT);
        socket.setSoTimeout(1000); // Add timeout to detect connection issues
        out = new PrintWriter(socket.getOutputStream(), true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        userInput = new BufferedReader(new InputStreamReader(System.in));

        // :: Configure graceful shutdown hook for Ctrl+C handling
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (!isInterrupted && !exitCommandIssued) {  // Only handle interruption if not already exiting
                isInterrupted = true;
                isRunning = false;
                handleShutdown(true);
                try {
                    // Ensure clean output for interrupt message
                    Thread.sleep(100);
                    System.err.println("\n" + PROMPT_PREFIX + "Interrupted! I am now exiting the café");
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    // Ignore interruption during shutdown
                }
                Runtime.getRuntime().halt(0);
            }
        }));
    }

    private void handleShutdown(boolean isCtrlC) {
        try {
            // :: Clean shutdown of server listener thread
            if (serverListener != null && serverListener.isAlive()) {
                serverListener.interrupt();
                try {
                    serverListener.join(500); // Wait for listener to finish
                } catch (InterruptedException e) {
                    // Ignore interruption during cleanup
                }
            }

            // :: Notify server of client exit if not already exiting
            if (!exitCommandIssued && !socket.isClosed() && out != null) {
                out.println("exit");
                out.flush();
                Thread.sleep(100); // Allow time for message transmission
            }

            // :: Display appropriate exit message for interruption only
            if (isCtrlC && !exitCommandIssued) {
                System.err.println("\n" + PROMPT_PREFIX + "Interrupted! I am now exiting the café");
                System.err.flush();
            }
        } catch (Exception e) {
            // Silently handle shutdown exceptions
        } finally {
            cleanup();
        }
    }

    private void cleanup() {
        try {
            // :: Close all resources in reverse order of creation
            if (out != null) {
                out.close();
                out = null;
            }
            if (in != null) {
                in.close();
                in = null;
            }
            if (userInput != null) {
                userInput.close();
                userInput = null;
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
                socket = null;
            }
        } catch (IOException e) {
            // Silent cleanup - no need to report errors during shutdown
        }
    }

    private void start() {
        // :: Initialize server message listener thread
        serverListener = new Thread(() -> {
            try {
                String message;
                boolean waitingForName = true; // Track initial welcome sequence

                while (isRunning) {
                    try {
                        if ((message = in.readLine()) != null) {
                            if (isRunning && !isInterrupted) {
                                // Filter out duplicate collect messages and empty messages
                                if (message.equals(PROMPT_PREFIX + "I am now about to collect my order") ||
                                        message.trim().isEmpty()) {
                                    continue;
                                }

                                // Print server message
                                System.out.println(message);

                                // Handle name input during welcome sequence
                                if (waitingForName && message.equals("Welcome to the Virtual Café! Please enter your name:")) {
                                    String name = userInput.readLine();
                                    out.println(name);
                                    waitingForName = false;
                                }
                            }
                        }
                    } catch (SocketTimeoutException e) {
                        continue; // Timeout is expected, keep checking isRunning
                    }
                }
            } catch (IOException e) {
                if (isRunning && !isInterrupted) {
                    System.out.println(PROMPT_PREFIX + "Connection to server was lost.");
                }
            }
        });
        serverListener.setDaemon(true);
        serverListener.start();

        // :: Process user commands after welcome sequence
        try {
            Thread.sleep(500); // Wait for welcome sequence to complete

            String input;
            while (isRunning && (input = userInput.readLine()) != null) {
                String trimmedInput = input.trim();
                if ("exit".equalsIgnoreCase(trimmedInput)) {
                    exitCommandIssued = true;  // Mark that we're exiting normally
                    System.out.println(PROMPT_PREFIX + "I am now exiting the café");
                    isRunning = false;
                    handleShutdown(false);
                    break;
                } else if ("collect".equalsIgnoreCase(trimmedInput)) {
                    System.out.println(PROMPT_PREFIX + "I am now about to collect my order");
                    out.println(trimmedInput);
                } else {
                    out.println(trimmedInput);
                }
            }
        } catch (IOException | InterruptedException e) {
            if (isRunning && !isInterrupted) {
                System.out.println(PROMPT_PREFIX + "Error: " + e.getMessage());
            }
        }
    }

    public static void main(String[] args) {
        try {
            Customer client = new Customer();
            client.start();
        } catch (IOException e) {
            System.err.println(PROMPT_PREFIX + "Failed to start client: " + e.getMessage());
        }
    }
}