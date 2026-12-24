package com.sakshambaranwal.financex_core;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "jwt.secret=test-jwt-secret-key-that-is-at-least-32-bytes-long",
        "app.cors.allowed-origins=https://financex.publicvm.com,http://localhost:5173",
        "app.cookie.secure=true",
        "app.cookie.max-age-seconds=36000",
        "services.user.url=http://127.0.0.1:8081",
        "services.expense.url=http://127.0.0.1:8082",
        "services.p2p.url=http://127.0.0.1:8084",
        "services.creditcard.url=http://127.0.0.1:8086"
})
class GatewaySecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RestTemplate restTemplate;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private String mintJwt(String username) {
        return Jwts.builder()
                .setSubject(username)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void loginSetsHttpOnlyCookieAndStripsRawJwtFromBody() throws Exception {
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        String fakeJwt = "header.payload.signature";
        server.expect(requestTo("http://127.0.0.1:8081/login"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(req -> assertNull(req.getHeaders().getFirst("X-Authenticated-User")))
                .andRespond(withSuccess(fakeJwt, MediaType.TEXT_PLAIN));

        mockMvc.perform(get("/login")
                        .header("X-Authenticated-User", "spoofed_admin")
                        .header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"authenticated\":true}"))
                .andExpect(content().string(not(containsString(fakeJwt))))
                .andExpect(header().string("Set-Cookie", containsString("financeX_jwt=" + fakeJwt)))
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(header().string("Set-Cookie", containsString("Secure")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=36000")));

        server.verify();
    }

    @Test
    void deleteUserClearsJwtCookieAndStripsSpoofedHeader() throws Exception {
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        String aliceJwt = mintJwt("alice");
        server.expect(requestTo("http://127.0.0.1:8081/user"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(req -> assertEquals("alice", req.getHeaders().getFirst("X-Authenticated-User")))
                .andRespond(withSuccess("User deleted successfully", MediaType.TEXT_PLAIN));

        mockMvc.perform(delete("/user")
                        .cookie(new Cookie("financeX_jwt", aliceJwt))
                        .header("X-Authenticated-User", "bob")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"pass123\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("financeX_jwt=;")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));

        server.verify();
    }
}
