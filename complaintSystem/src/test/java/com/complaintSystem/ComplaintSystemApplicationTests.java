package com.complaintSystem;

import static org.junit.jupiter.api.Assertions.*;

import com.complaintSystem.repo.ComplaintRepository;
import com.complaintSystem.service.EscalationService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import tools.jackson.databind.*;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.Map;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.upload-dir=target/test-evidence", "app.escalation-delay=PT12H"})
@ActiveProfiles("demo")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ComplaintSystemApplicationTests {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired ComplaintRepository complaints;
    @Autowired EscalationService escalation;
    private final HttpClient client = HttpClient.newHttpClient();
    private String citizen, officer, admin, senior, outsider;
    private final String base = "/api/complaints";

    private HttpResponse<byte[]> call(
            String method, String path, String token, byte[] body, String mime) throws Exception {
        var req =
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .timeout(Duration.ofSeconds(20))
                        .method(method, HttpRequest.BodyPublishers.ofByteArray(body));
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (mime != null) req.header("Content-Type", mime);
        return client.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private JsonNode request(String method, String path, String token, Object data, int code)
            throws Exception {
        var res =
                call(
                        method,
                        path,
                        token,
                        data == null ? new byte[0] : json.writeValueAsBytes(data),
                        "application/json");
        assertEquals(code, res.statusCode(), method + " " + path + " " + new String(res.body()));
        return res.body().length == 0 ? null : json.readTree(res.body());
    }

    private String login(String identifier) throws Exception {
        return request(
                        "POST",
                        "/api/auth/login",
                        null,
                        Map.of("identifier", identifier, "password", "Demo-local-2026"),
                        200)
                .get("token")
                .asText();
    }

    @BeforeAll
    void setup() throws Exception {
        citizen = login("citizen@demo.test");
        officer = login("officer@demo.test");
        admin = login("admin@demo.test");
        senior = login("senior@demo.test");
        var account =
                Map.of(
                        "name",
                        "Guest",
                        "email",
                        "guest@example.com",
                        "mobileNumber",
                        "9990001112",
                        "district",
                        "Patna",
                        "password",
                        "Demo-local-2026");
        var response = request("POST", "/api/auth/register", null, account, 201);
        assertEquals("CITIZEN", response.get("role").asText());
        assertFalse(response.toString().toLowerCase().contains("password"));
        request("POST", "/api/auth/register", null, account, 409);
        outsider = login("9990001112");
    }

    private long create(String location) throws Exception {
        var result =
                request(
                        "POST",
                        base,
                        citizen,
                        Map.of(
                                "title",
                                "Road repair",
                                "description",
                                "Pothole near the school",
                                "category",
                                "ROADS",
                                "district",
                                location),
                        201);
        assertEquals("PENDING", result.get("status").asText());
        if ("Buxar".equals(location)) assertEquals("Officer", result.get("officer").asText());
        return result.get("id").asLong();
    }

    @Test
    void publicDocsAndAuthentication() throws Exception {
        var spec = request("GET", "/v3/api-docs", null, null, 200);
        assertTrue(spec.get("paths").has(base));
        request("GET", base, null, null, 401);
        request(
                "POST",
                "/api/auth/login",
                null,
                Map.of("identifier", "citizen@demo.test", "password", "wrong"),
                401);
        request(
                "POST",
                "/api/auth/register",
                null,
                Map.of(
                        "name",
                        "Sam",
                        "email",
                        "a@a.com",
                        "role",
                        "ADMIN",
                        "district",
                        "Delhi",
                        "password",
                        "MyPassword012"),
                400);
        request("GET", "/api/staff", citizen, null, 403);
        request("GET", base + "?size=100", citizen, null, 400);
        request("POST", base, citizen, Map.of("title", "oops"), 400);
    }

    @Test
    void privacyAndSearch() throws Exception {
        long id = create("Buxar");
        request("GET", base + "/" + id, outsider, null, 404);
        request("GET", base + "/" + id, senior, null, 404);
        assertEquals(0, request("GET", base, outsider, null, 200).get("total").asInt());
        var query = base + "?q=school&status=PENDING&size=1";
        var result = request("GET", query, officer, null, 200);
        assertEquals(1, result.get("items").size());
        assertEquals(0, request("GET", base + "?q=wombat", admin, null, 200).get("total").asInt());
        assertFalse(result.toString().contains("@demo"));
    }

    @Test
    void assignmentByDepartmentAndDistrict() throws Exception {
        long id = create("Delhi");
        String url = base + "/" + id;
        request("GET", url, officer, null, 404);
        long dept =
                request("GET", url, admin, null, 200).get("ticket").get("departmentId").asLong();
        var request =
                Map.of(
                        "account",
                        Map.of(
                                "email",
                                "staff@example.com",
                                "district",
                                "Delhi",
                                "name",
                                "Arun",
                                "password",
                                "Demo-local-2026"),
                        "role",
                        "OFFICER",
                        "departmentId",
                        dept);
        request("POST", "/api/staff", citizen, request, 403);
        long staff = request("POST", "/api/staff", admin, request, 201).get("id").asLong();
        request("PATCH", url + "/assignment", admin, Map.of("officerId", staff), 200);
        request("GET", url, login("staff@example.com"), null, 200);
        request(
                "PATCH",
                base + "/" + create("Buxar") + "/assignment",
                admin,
                Map.of("officerId", staff),
                400);
    }

    @Test
    void resolutionAndFeedback() throws Exception {
        long id = create("Buxar");
        String url = base + "/" + id;
        var feedback = Map.of("stars", 5, "feedback", "Thank you");
        var work = Map.of("status", "IN_PROGRESS", "note", "Repair crew sent");
        var done = Map.of("status", "RESOLVED", "note", "Pothole filled");
        request("POST", url + "/rating", citizen, feedback, 409);
        request("PATCH", url + "/status", citizen, work, 403);
        request("PATCH", url + "/status", officer, done, 409);
        request("PATCH", url + "/status", officer, work, 200);
        request("PATCH", url + "/status", officer, done, 200);
        request("POST", url + "/rating", citizen, Map.of("stars", 6, "feedback", "bad input"), 400);
        request("POST", url + "/rating", outsider, feedback, 404);
        request("POST", url + "/rating", citizen, feedback, 201);
        request("POST", url + "/rating", citizen, feedback, 409);
        age(id, 16);
        escalation.run();
        var detail = request("GET", url, citizen, null, 200);
        assertEquals(5, detail.get("history").size());
        assertEquals(0, detail.get("ticket").get("escalation").asInt());
    }

    private void age(long id, int days) {
        var c = complaints.findById(id).orElseThrow();
        c.setCreatedAt(Instant.now().minus(Duration.ofDays(days)));
        complaints.saveAndFlush(c);
    }

    @Test
    void escalationIsIdempotent() throws Exception {
        long id = create("Buxar");
        String url = base + "/" + id;
        age(id, 6);
        escalation.run();
        request("GET", url, senior, null, 404);
        age(id, 7);
        escalation.run();
        escalation.run();
        assertEquals(
                1, request("GET", url, senior, null, 200).get("ticket").get("escalation").asInt());
        assertTrue(
                request("GET", "/api/notifications", senior, null, 200)
                        .toString()
                        .contains("#" + id + ":"));
        age(id, 15);
        escalation.run();
        escalation.run();
        var detail = request("GET", url, admin, null, 200);
        assertEquals(2, detail.get("ticket").get("escalation").asInt());
        assertEquals(4, detail.get("history").size());
    }

    @Test
    void evidenceIsPrivate() throws Exception {
        String url = base + "/" + create("Buxar") + "/attachments";
        String type = "multipart/form-data; boundary=boundary";
        String header =
                "--boundary\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"sample.pdf\"\r\n"
                    + "Content-Type: application/pdf\r\n\r\n";
        String footer = "\r\n--boundary--\r\n";
        String payload = "%PDF-1.4\n%%EOF";
        assertEquals(
                415,
                call("POST", url, citizen, (header + "invalid" + footer).getBytes(), type)
                        .statusCode());
        var res = call("POST", url, citizen, (header + payload + footer).getBytes(), type);
        assertEquals(201, res.statusCode());
        String path = url + "/" + json.readTree(res.body()).get("id").asLong();
        assertEquals(404, call("GET", path, outsider, new byte[0], null).statusCode());
        assertArrayEquals(payload.getBytes(), call("GET", path, officer, new byte[0], null).body());
    }
}
