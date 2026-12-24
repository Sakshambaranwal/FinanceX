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

import com.sakshambaranwal.expense_service.entity.Expense;
import com.sakshambaranwal.expense_service.service.ExpenseService;

@RestController
@RequestMapping("/expense")
public class ExpenseController {

    @Autowired
    private ExpenseService expenseService;

    private String getAuthenticatedUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : null;
    }

    private boolean isOwner(String ownerUsername, String authUsername) {
        return authUsername != null && ownerUsername != null && authUsername.equalsIgnoreCase(ownerUsername);
    }

    @GetMapping("/ping")
    public ResponseEntity<String> ping() {
        return ResponseEntity.ok("pong");
    }

    @PostMapping
    public ResponseEntity<Object> addExpense(@RequestBody Expense expense) {
        String authUser = getAuthenticatedUsername();
        if (expense.getUsername() != null && !expense.getUsername().isBlank() && !isOwner(expense.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: cannot create expense for another user");
        }
        expense.setUsername(authUser);
        boolean success = expenseService.addExpense(expense);
        if (success) {
            return new ResponseEntity<>(expense, HttpStatus.CREATED);
        }
        return new ResponseEntity<>("Failed to add expense", HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> getExpenseById(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Expense expense = expenseService.getExpenseById(id);
        if (expense == null) {
            return new ResponseEntity<>("Expense not found", HttpStatus.NOT_FOUND);
        }
        if (!isOwner(expense.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(expense);
    }

    @GetMapping("/user/{username}")
    public ResponseEntity<Object> getExpensesByUsername(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        List<Expense> expenses = expenseService.getAllExpensesByUsername(authUser);
        return ResponseEntity.ok(expenses);
    }

    @PutMapping
    public ResponseEntity<Object> updateExpense(@RequestBody Expense expense) {
        String authUser = getAuthenticatedUsername();
        if (expense.getId() == null) {
            return ResponseEntity.badRequest().body("Expense id is required");
        }
        Expense existing = expenseService.getExpenseById(expense.getId());
        if (existing == null) {
            return new ResponseEntity<>("Expense not found or update failed", HttpStatus.NOT_FOUND);
        }
        if (!isOwner(existing.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        expense.setUsername(existing.getUsername());
        boolean success = expenseService.updateExpense(expense);
        if (success) {
            return ResponseEntity.ok(expense);
        }
        return new ResponseEntity<>("Expense not found or update failed", HttpStatus.NOT_FOUND);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Object> deleteExpense(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Expense existing = expenseService.getExpenseById(id);
        if (existing == null) {
            return new ResponseEntity<>("Expense not found or delete failed", HttpStatus.NOT_FOUND);
        }
        if (!isOwner(existing.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        boolean success = expenseService.deleteExpense(id);
        if (success) {
            return ResponseEntity.ok("Expense deleted successfully");
        }
        return new ResponseEntity<>("Expense not found or delete failed", HttpStatus.NOT_FOUND);
    }
}
