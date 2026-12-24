package com.sakshambaranwal.expense_service.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakshambaranwal.expense_service.entity.Investment;
import com.sakshambaranwal.expense_service.service.InvestmentService;

@RestController
@RequestMapping("/investment")
public class InvestmentController {

    @Autowired
    private InvestmentService investmentService;

    private String getAuthenticatedUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : null;
    }

    private boolean isOwner(String ownerUsername, String authUsername) {
        return authUsername != null && ownerUsername != null && authUsername.equalsIgnoreCase(ownerUsername);
    }

    @PostMapping
    public ResponseEntity<Object> addInvestment(@RequestBody Investment investment) {
        String authUser = getAuthenticatedUsername();
        if (investment.getUsername() != null && !investment.getUsername().isBlank() && !isOwner(investment.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: cannot create investment for another user");
        }
        investment.setUsername(authUser);
        Investment created = investmentService.addInvestment(investment);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> getInvestmentById(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Investment investment = investmentService.getInvestmentById(id);
        if (investment == null) {
            return ResponseEntity.notFound().build();
        }
        if (!isOwner(investment.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(investment);
    }

    @GetMapping("/user/{username}")
    public ResponseEntity<Object> getInvestmentsByUsername(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        List<Investment> list = investmentService.getInvestmentsByUsername(authUser);
        return ResponseEntity.ok(list);
    }

    @PutMapping
    public ResponseEntity<Object> updateInvestment(@RequestBody Investment investment) {
        String authUser = getAuthenticatedUsername();
        if (investment.getId() == null) {
            return ResponseEntity.badRequest().body("Investment id is required");
        }
        Investment existing = investmentService.getInvestmentById(investment.getId());
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        if (!isOwner(existing.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        investment.setUsername(existing.getUsername());
        Investment updated = investmentService.updateInvestment(investment);
        if (updated != null) {
            return ResponseEntity.ok(updated);
        }
        return ResponseEntity.notFound().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Object> deleteInvestment(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Investment existing = investmentService.getInvestmentById(id);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Investment not found");
        }
        if (!isOwner(existing.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        boolean deleted = investmentService.deleteInvestment(id);
        if (deleted) {
            return ResponseEntity.ok("Investment deleted successfully");
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Investment not found");
    }
}

