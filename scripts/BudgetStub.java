import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local demonstration fixture for the required budget check.
 * Run with Java 21: java scripts/BudgetStub.java success
 * Other modes: unavailable, rejected, timeout. Stop with Ctrl+C.
 */
public class BudgetStub {
    public static void main(String[] args) throws IOException {
        Mode mode = modeFrom(args);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 9090), 0);
        ExecutorService executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/budget-checks", exchange -> respond(exchange, mode));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(0);
            executor.shutdownNow();
        }, "budget-stub-shutdown"));
        server.start();
        System.out.println("Local budget fixture listening on 127.0.0.1:9090; mode=" + mode.label);
        System.out.println("Stop with Ctrl+C.");
    }

    private static Mode modeFrom(String[] args) {
        if (args.length > 1) {
            throw usage();
        }
        String value = args.length == 0 ? "success" : args[0].toLowerCase(Locale.ROOT);
        return switch (value) {
            case "success" -> new Mode("success", 204, 0);
            case "unavailable" -> new Mode("unavailable", 503, 0);
            case "rejected" -> new Mode("rejected", 400, 0);
            case "timeout" -> new Mode("timeout", 204, 3000);
            default -> throw usage();
        };
    }

    private static IllegalArgumentException usage() {
        return new IllegalArgumentException(
                "Usage: java scripts/BudgetStub.java [success|unavailable|rejected|timeout]");
    }

    private static void respond(HttpExchange exchange, Mode mode) throws IOException {
        try {
            if (!"/budget-checks".equals(exchange.getRequestURI().getPath())) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "POST");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            exchange.getRequestBody().transferTo(OutputStream.nullOutputStream());
            System.out.printf("correlationId=%s budget-check mode=%s status=%d%n",
                    correlationId(exchange), mode.label, mode.status);
            if (mode.delayMillis > 0) {
                Thread.sleep(mode.delayMillis);
            }
            exchange.sendResponseHeaders(mode.status, -1);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            exchange.close();
        }
    }

    private static String correlationId(HttpExchange exchange) {
        String value = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
        if (value == null || value.isBlank() || value.length() > 64
                || value.chars().anyMatch(Character::isWhitespace)) {
            return "missing";
        }
        return value;
    }

    private record Mode(String label, int status, int delayMillis) {}
}
