// Save as java/Server.java
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

public class Server {

    // --- In-Memory "Database" ---
    // In a real app, this would be a SQL or NoSQL database.
    private static List<Map<String, String>> students = new ArrayList<>();
    private static List<Map<String, String>> events = new ArrayList<>();
    private static Map<String, String> admins = new HashMap<>();

    public static void main(String[] args) throws IOException {
        // Add a default admin user
        admins.put("admin@club.com", "password123");

        // Add a default event
        Map<String, String> defaultEvent = new HashMap<>();
        defaultEvent.put("title", "Welcome Event");
        defaultEvent.put("club", "All Clubs");
        defaultEvent.put("description", "A default event to show the system is working!");
        events.add(defaultEvent);

        // --- Server Setup ---
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        
        // --- API Endpoints ---
        server.createContext("/api/register", new RegisterHandler());
        server.createContext("/api/login", new LoginHandler());
        server.createContext("/api/events", new EventHandler());

        server.start();
        System.out.println("Server is running on port 8080");
    }

    // --- Utility Methods ---
    
    /**
     * Reads the body of a request (like a form submission) and returns it as a String.
     */
    private static String getRequestBody(InputStream is) throws IOException {
        return new java.io.BufferedReader(new java.io.InputStreamReader(is, StandardCharsets.UTF_8))
                .lines()
                .collect(Collectors.joining("\n"));
    }

    /**
     * A very simple JSON parser to get key-value pairs from the request body.
     * Note: This is a basic parser for this demo. A real app would use a library like Gson or Jackson.
     */
    private static Map<String, String> parseJson(String json) {
        Map<String, String> data = new HashMap<>();
        try {
            json = json.replaceAll("[{}\"]", ""); // Remove brackets and quotes
            String[] pairs = json.split(",");
            for (String pair : pairs) {
                String[] keyValue = pair.split(":", 2); // Split on the first colon
                if (keyValue.length == 2) {
                    data.put(keyValue[0].trim(), keyValue[1].trim());
                }
            }
        } catch (Exception e) {
            System.err.println("Error parsing JSON: " + json);
        }
        return data;
    }

    /**
     * Sends a simple JSON response back to the client.
     */
    private static void sendResponse(HttpExchange exchange, int statusCode, String jsonResponse) throws IOException {
        // --- IMPORTANT: Set CORS headers ---
        // This allows your HTML file (on a different "origin") to talk to your Java server.
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*"); // Allow all origins (for demo)
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type,Authorization");

        exchange.sendResponseHeaders(statusCode, jsonResponse.getBytes().length);
        OutputStream os = exchange.getResponseBody();
        os.write(jsonResponse.getBytes());
        os.close();
    }

    /**
     * Handles pre-flight OPTIONS requests (required for CORS).
     */
    private static void handleOptions(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type,Authorization");
        exchange.sendResponseHeaders(204, -1); // 204 No Content
    }

    // --- Handlers for each API endpoint ---

    static class RegisterHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleOptions(exchange);
                return;
            }

            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                String body = getRequestBody(exchange.getRequestBody());
                Map<String, String> studentData = parseJson(body);
                
                // "Save" the student
                students.add(studentData);
                
                System.out.println("New Registration: " + studentData.get("name"));
                System.out.println("Total Students: " + students.size());
                
                // Send success response
                String jsonResponse = "{\"message\": \"Registration successful!\"}";
                sendResponse(exchange, 201, jsonResponse); // 201 Created
            } else {
                sendResponse(exchange, 405, "{\"error\": \"Method not allowed\"}"); // 405 Method Not Allowed
            }
        }
    }

    static class LoginHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleOptions(exchange);
                return;
            }

            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                String body = getRequestBody(exchange.getRequestBody());
                Map<String, String> loginData = parseJson(body);

                String email = loginData.get("email");
                String password = loginData.get("password");
                String userType = loginData.get("type"); // We'll get "admin" or "student"

                String jsonResponse;
                int statusCode = 401; // 401 Unauthorized

                if ("admin".equals(userType)) {
                    if (admins.containsKey(email) && admins.get(email).equals(password)) {
                        jsonResponse = "{\"message\": \"Admin login successful!\", \"userType\": \"admin\"}";
                        statusCode = 200;
                    } else {
                        jsonResponse = "{\"error\": \"Invalid admin credentials\"}";
                    }
                } else {
                    // Simple student login: just check if they are registered
                    boolean studentFound = false;
                    for (Map<String, String> student : students) {
                        if (student.get("email").equals(email)) {
                            studentFound = true;
                            break;
                        }
                    }
                    if (studentFound) {
                        jsonResponse = "{\"message\": \"Student login successful!\", \"userType\": \"student\"}";
                        statusCode = 200;
                    } else {
                        jsonResponse = "{\"error\": \"Student not found. Please register for an event first.\"}";
                    }
                }
                sendResponse(exchange, statusCode, jsonResponse);
            } else {
                sendResponse(exchange, 405, "{\"error\": \"Method not allowed\"}");
            }
        }
    }

    static class EventHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleOptions(exchange);
                return;
            }

            // GET /api/events - Fetch all events for the homepage
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                // Convert List<Map> to a JSON array string
                StringBuilder jsonBuilder = new StringBuilder();
                jsonBuilder.append("[");
                for (int i = 0; i < events.size(); i++) {
                    Map<String, String> event = events.get(i);
                    jsonBuilder.append("{");
                    jsonBuilder.append("\"title\": \"").append(event.get("title")).append("\",");
                    jsonBuilder.append("\"club\": \"").append(event.get("club")).append("\",");
                    jsonBuilder.append("\"description\": \"").append(event.get("description")).append("\"");
                    jsonBuilder.append("}");
                    if (i < events.size() - 1) {
                        jsonBuilder.append(",");
                    }
                }
                jsonBuilder.append("]");
                
                sendResponse(exchange, 200, jsonBuilder.toString());
            } 
            // POST /api/events - Admin posts a new event
            else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                String body = getRequestBody(exchange.getRequestBody());
                Map<String, String> eventData = parseJson(body);
                
                // "Save" the event
                events.add(eventData);
                
                System.out.println("New Event Posted: " + eventData.get("title"));
                System.out.println("Total Events: " + events.size());
                
                String jsonResponse = "{\"message\": \"Event posted successfully!\"}";
                sendResponse(exchange, 201, jsonResponse);
            } else {
                sendResponse(exchange, 405, "{\"error\": \"Method not allowed\"}");
            }
        }
    }
}