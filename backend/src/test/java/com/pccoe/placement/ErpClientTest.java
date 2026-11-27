package com.pccoe.placement;

import com.pccoe.placement.erp.HttpErpClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** The real ERP connector: a wrong password is a normal failed login, an ERP outage is a clear 503. */
class ErpClientTest {
    private HttpServer server;

    private HttpErpClient erp(int status, String body) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth/student", ex -> {
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
        return new HttpErpClient("http://127.0.0.1:" + server.getAddress().getPort() + "/api", "/auth/student", "/students/{prn}", "k");
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    @Test
    void validLogin() throws Exception {
        var p = erp(200, "{\"prn\":\"23CE1001\",\"name\":\"Test Student\",\"cgpa\":8.1}").authenticate("23CE1001", "pw");
        assertTrue(p.isPresent());
        assertEquals("Test Student", p.get().name());
    }

    @Test
    void wrongPasswordIsAFailedLogin() throws Exception {
        assertTrue(erp(401, "{}").authenticate("23CE1001", "bad").isEmpty());
    }

    @Test
    void erpErrorIsReportedAsUnavailable() throws Exception {
        var e = assertThrows(ResponseStatusException.class, () -> erp(500, "oops").authenticate("23CE1001", "pw"));
        assertEquals(503, e.getStatusCode().value());
    }

    @Test
    void erpDownIsReportedAsUnavailable() {
        var client = new HttpErpClient("http://127.0.0.1:1/api", "/auth/student", "/students/{prn}", "k");
        var e = assertThrows(ResponseStatusException.class, () -> client.authenticate("23CE1001", "pw"));
        assertEquals(503, e.getStatusCode().value());
    }
}
