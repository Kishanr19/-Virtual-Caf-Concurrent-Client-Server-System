# Virtual Café System

A concurrent client-server application simulating a café environment where customers can order beverages (tea/coffee) through a terminal interface while a virtual barista processes these orders and manages their preparation states.

## Notable Features

- Comprehensive multi-client support enabling multiple customers to interact simultaneously
- Real-time order tracking system across three distinct areas: waiting, brewing, and tray
- Thread-safe order processing with synchronized data structures to prevent race conditions
- Realistic beverage preparation simulation (30 seconds for tea, 45 seconds for coffee)
- Bonus Features:
    - Graceful handling of SIGINT (Ctrl-C) interruptions
    - Asynchronous server notifications
    - Order repurposing system for disconnected clients
    - JSON-based logging with timestamps for all café events

## Setup and Running Instructions (Windows)

### Prerequisites
- Java Development Kit (JDK) 8 or higher
- GSON library (included in src folder as gson.jar)
- ## Project Structure

The project is organized into the following directory structure:
Virtual Cafe Assignment/
├── .idea/                    # IntelliJ IDEA configuration files
├── build/                    # Build output directory
├── src/                      # Source code directory
│   ├── helpers/              # Helper classes package
│   │   ├── CafeLogger.java
│   │   └── CafeLogger.class
│   ├── Barista.java          # Main server implementation
│   ├── ClientHandler.java    # Handles individual client connections
│   ├── Customer.java         # Main client implementation
│   └── gson-2.11.0.jar       # GSON library for JSON processing
├── server.log                # Server activity log file
├── server_logs.json          # JSON-formatted detailed logs
└── Virtual Cafe Assignment.iml  # IntelliJ project file

## System Features

The system implements several sophisticated features:

- Concurrent order processing with dedicated brewing slots (2 for tea, 2 for coffee)
- Real-time status updates across waiting, brewing, and tray areas
- Thread-safe data structures for order management
- Comprehensive logging system using both text and JSON formats
- Graceful handling of client connections and disconnections
- Asynchronous message handling for server notifications

## Running the Application

### Prerequisites
- Java Development Kit (JDK) 8 or higher
- GSON library (included in src directory as gson-2.11.0.jar)

### Compilation Instructions
Navigate to the project directory:
```bash
cd "C:\Comp Sci\Year 3\CE303\Virtual Cafe Assignment"

Compile the project:
 javac -cp "src/gson-2.11.0.jar" -d build src/*.java src/helpers/*.java


Start the Barista server in one terminal:
 java -cp "build;src/gson-2.11.0.jar" Barista

Start Customer clients in separate terminals:
Navigate to the project directory:
```bash
cd "C:\Comp Sci\Year 3\CE303\Virtual Cafe Assignment"

Compile the project:
 javac -cp "src/gson-2.11.0.jar" -d build src/*.java src/helpers/*.java


Start Customer client
 java -cp "build;gson-2.11.0.jar" Customer

Note for Windows Users: Use a semicolon (;) for classpath separators. On macOS/Linux, use a colon (:).

## Usage Guide

### After connecting, customers can use the following commands:

### Ordering Beverages
```bash
order 1 tea
order 1 coffee
order 1 tea and 1 coffee
order 2 teas and 3 coffees

Order beverages:

`order 1 tea`
`order 1 coffee` 
`order 1 tea and 1 coffee` 
`order 2 teas and 3 coffees`

Check order status:

`order status`

Collect completed order:

`collect`

Leave the café:

`exit`

## Research and Implementation References

1. **Java Socket Programming Documentation**  
   - Used for implementing client-server communication.

2. **Java Concurrency Utilities Framework**  
   - Applied for thread management and synchronization.

3. **Google GSON Documentation**  
   - Implemented for structured JSON logging.

4. **Java Collections Framework**  
   - Utilized for thread-safe data structures.

---

## Known Issues and Limitations

### Operational Requirements:
- The server must be initiated before any client connections.
- Proper file permissions are required for logging operations.

### Processing Constraints:
- Orders cannot be modified after submission (only additions are allowed).

### System Boundaries:
- All connections are restricted to **localhost**.
- JSON logs grow continuously without automatic cleanup.

---

## Important Notes

- **Compilation**:  
  Must be performed in the `src` directory with the `gson.jar` file present.

- **Execution**:  
  - The server and clients must be run in **separate terminals**.
  - Ensure the directory structure matches the provided project structure.

- **Logging**:  
  - Check `server.log` and `server_logs.json` in the root directory for operation logs.






