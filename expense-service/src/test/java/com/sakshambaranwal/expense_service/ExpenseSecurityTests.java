package com.sakshambaranwal.expense_service;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.sakshambaranwal.expense_service.entity.Expense;
import com.sakshambaranwal.expense_service.repository.ExpenseRepository;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@AutoConfigureMockMvc
class ExpenseSecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExpenseRepository expenseRepository;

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
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/expense/user/alice"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossUserAccessIsForbiddenAndOwnerAllowed() throws Exception {
        Expense aliceExpense = new Expense();
        aliceExpense.setUsername("alice");
        aliceExpense.setCategory("Food");
        aliceExpense.setAmount(120.0);
        aliceExpense = expenseRepository.save(aliceExpense);

        String bobJwt = mintJwt("bob");
        String aliceJwt = mintJwt("alice");

        mockMvc.perform(get("/expense/user/alice")
                        .header("Authorization", "Bearer " + bobJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/expense/" + aliceExpense.getId())
                        .header("Authorization", "Bearer " + bobJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/expense/" + aliceExpense.getId())
                        .header("Authorization", "Bearer " + bobJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/expense")
                        .header("Authorization", "Bearer " + bobJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"category\":\"Food\",\"amount\":50}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/expense/" + aliceExpense.getId())
                        .header("Authorization", "Bearer " + aliceJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"));
    }
}
