package com.sakshambaranwal.creditcard_service.controller;

import java.util.Optional;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sakshambaranwal.creditcard_service.entity.CreditCard;
import com.sakshambaranwal.creditcard_service.entity.CreditCardSpend;
import com.sakshambaranwal.creditcard_service.service.CreditCardService;

@RestController
@RequestMapping("/creditcard")
public class CreditCardController {

    @Autowired
    private CreditCardService creditCardService;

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

    @GetMapping("/catalog")
    public ResponseEntity<Object> getCatalog() {
        return ResponseEntity.ok(creditCardService.getCatalog());
    }

    // ==========================================
    // Cards Endpoints
    // ==========================================

    @GetMapping("/cards/user/{username}")
    public ResponseEntity<Object> getCardsByUser(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(creditCardService.getCardsWithSummary(authUser));
    }

    @GetMapping("/cards/{id}")
    public ResponseEntity<Object> getCardById(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Optional<CreditCard> cardOpt = creditCardService.getCard(id);
        if (cardOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (!isOwner(cardOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        try {
            return ResponseEntity.ok(creditCardService.getCardSummaryById(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/cards")
    public ResponseEntity<Object> addCard(@RequestBody CreditCard card) {
        String authUser = getAuthenticatedUsername();
        if (card.getUsername() != null && !card.getUsername().isBlank() && !isOwner(card.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: cannot create card for another user");
        }
        card.setUsername(authUser);
        try {
            CreditCard created = creditCardService.addCard(card);
            return new ResponseEntity<>(created, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage());
        }
    }

    @PutMapping("/cards/{id}")
    public ResponseEntity<Object> updateCard(@PathVariable String id, @RequestBody CreditCard card) {
        String authUser = getAuthenticatedUsername();
        Optional<CreditCard> existingOpt = creditCardService.getCard(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (!isOwner(existingOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        try {
            CreditCard updated = creditCardService.updateCard(id, card);
            return ResponseEntity.ok(updated);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage());
        }
    }

    @DeleteMapping("/cards/{id}")
    public ResponseEntity<Object> deleteCard(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Optional<CreditCard> existingOpt = creditCardService.getCard(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Card not found");
        }
        if (!isOwner(existingOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        boolean deleted = creditCardService.deleteCard(id);
        if (deleted) {
            return ResponseEntity.ok("Card and its spends deleted successfully");
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Card not found");
    }

    @GetMapping("/summary/user/{username}")
    public ResponseEntity<Object> getOverallSummary(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(creditCardService.getOverallSummary(authUser));
    }

    // ==========================================
    // Spends Endpoints
    // ==========================================

    @PostMapping("/spends")
    public ResponseEntity<Object> addSpend(@RequestBody CreditCardSpend spend) {
        String authUser = getAuthenticatedUsername();
        if (spend.getUsername() != null && !spend.getUsername().isBlank() && !isOwner(spend.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: cannot add spend for another user");
        }
        if (spend.getCardId() == null || spend.getCardId().isBlank()) {
            return ResponseEntity.badRequest().body("Card ID is required");
        }
        Optional<CreditCard> cardOpt = creditCardService.getCard(spend.getCardId());
        if (cardOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Credit card not found");
        }
        if (!isOwner(cardOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        spend.setUsername(authUser);
        try {
            CreditCardSpend created = creditCardService.addSpend(spend);
            return new ResponseEntity<>(created, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/spends/card/{cardId}")
    public ResponseEntity<Object> getSpendsForCard(@PathVariable String cardId) {
        String authUser = getAuthenticatedUsername();
        Optional<CreditCard> cardOpt = creditCardService.getCard(cardId);
        if (cardOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Credit card not found");
        }
        if (!isOwner(cardOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(creditCardService.getSpendsForCard(cardId));
    }

    @GetMapping("/spends/user/{username}")
    public ResponseEntity<Object> getSpendsForUser(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(creditCardService.getAllSpendsForUser(authUser));
    }

    @DeleteMapping("/spends/{id}")
    public ResponseEntity<Object> deleteSpend(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Optional<CreditCardSpend> spendOpt = creditCardService.getSpend(id);
        if (spendOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Spend not found");
        }
        if (!isOwner(spendOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        boolean deleted = creditCardService.deleteSpend(id);
        if (deleted) {
            return ResponseEntity.ok("Spend record deleted successfully");
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Spend not found");
    }

    // ==========================================
    // Smart Card Recommender Endpoint
    // ==========================================

    @GetMapping("/recommend")
    public ResponseEntity<Object> recommendCard(
            @RequestParam String username,
            @RequestParam double amount,
            @RequestParam(required = false) String merchant,
            @RequestParam(required = false) String category) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(creditCardService.recommendCard(authUser, amount, merchant, category));
    }
}

