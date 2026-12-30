import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

public class DashboardServer {
    public static void main(String[] args) throws IOException {
        int port = 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);

        // Serves dashboard/index.html at http://localhost:8080/
        server.createContext("/", exchange -> {
            if (!"/".equals(exchange.getRequestURI().getPath())) {
                send(exchange, 404, "text/plain; charset=utf-8", "Not Found");
                return;
            }
            Path html = Paths.get("dashboard", "index.html");
            if (!Files.exists(html)) {
                send(exchange, 404, "text/plain; charset=utf-8", "Missing dashboard/index.html");
                return;
            }
            byte[] content = Files.readAllBytes(html);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, content.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(content);
            }
        });

        // Returns real files inside test_folder/
        server.createContext("/api/files", exchange -> {
            Path folder = Paths.get("test_folder");
            StringBuilder json = new StringBuilder("[");
            if (Files.isDirectory(folder)) {
                try (Stream<Path> stream = Files.list(folder)) {
                    List<Path> files = stream.filter(Files::isRegularFile).toList();
                    for (int i = 0; i < files.size(); i++) {
                        Path p = files.get(i);
                        if (i > 0) json.append(",");
                        String name = p.getFileName().toString()
                            .replace("\\", "\\\\").replace("\"", "\\\"");
                        json.append("{\"name\":\"").append(name)
                            .append("\",\"size\":").append(Files.size(p)).append("}");
                    }
                }
            }
            json.append("]");
            send(exchange, 200, "application/json; charset=utf-8", json.toString());
        });

        // Returns real baseline.txt content
        server.createContext("/api/baseline", exchange -> {
            Path baseline = Paths.get("baseline.txt");
            String text = Files.exists(baseline)
                ? Files.readString(baseline, StandardCharsets.UTF_8)
                : "";
            send(exchange, 200, "text/plain; charset=utf-8", text);
        });

        server.setExecutor(null);
        server.start();
        System.out.println("Dashboard running at http://localhost:" + port);
    }

    private static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}