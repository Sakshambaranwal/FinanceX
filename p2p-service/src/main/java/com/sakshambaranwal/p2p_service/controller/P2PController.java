package com.sakshambaranwal.p2p_service.controller;

import java.util.Map;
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
import org.springframework.web.bind.annotation.RestController;

import com.sakshambaranwal.p2p_service.entity.P2PContact;
import com.sakshambaranwal.p2p_service.entity.P2PTransaction;
import com.sakshambaranwal.p2p_service.service.P2PService;

@RestController
@RequestMapping("/p2p")
public class P2PController {

    @Autowired
    private P2PService p2pService;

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

    @GetMapping("/summary/user/{username}")
    public ResponseEntity<Object> getOverallSummary(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(p2pService.getOverallSummary(authUser));
    }

    @GetMapping("/contacts/user/{username}")
    public ResponseEntity<Object> getContactsWithSummary(@PathVariable String username) {
        String authUser = getAuthenticatedUsername();
        if (!isOwner(username, authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(p2pService.getContactsWithSummary(authUser));
    }

    @PostMapping("/contacts")
    public ResponseEntity<Object> addContact(@RequestBody P2PContact contact) {
        String authUser = getAuthenticatedUsername();
        if (contact.getUsername() != null && !contact.getUsername().isBlank() && !isOwner(contact.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: cannot create contact for another user");
        }
        contact.setUsername(authUser);
        try {
            P2PContact created = p2pService.addContact(contact);
            return new ResponseEntity<>(created, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>("Error: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/contacts/{id}")
    public ResponseEntity<Object> getContactById(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Optional<P2PContact> contactOpt = p2pService.getContact(id);
        if (contactOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (!isOwner(contactOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(contactOpt.get());
    }

    @PutMapping("/contacts/{id}")
    public ResponseEntity<Object> updateContact(@PathVariable String id, @RequestBody P2PContact contact) {
        String authUser = getAuthenticatedUsername();
        Optional<P2PContact> existingOpt = p2pService.getContact(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
        }
        if (!isOwner(existingOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        try {
            P2PContact updated = p2pService.updateContact(id, contact);
            if (updated != null) {
                return ResponseEntity.ok(updated);
            }
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
        } catch (Exception e) {
            return new ResponseEntity<>("Error: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @DeleteMapping("/contacts/{id}")
    public ResponseEntity<Object> deleteContact(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Optional<P2PContact> existingOpt = p2pService.getContact(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
        }
        if (!isOwner(existingOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        boolean deleted = p2pService.deleteContact(id);
        if (deleted) {
            return ResponseEntity.ok("Contact and its transactions deleted successfully");
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
    }

    @GetMapping("/transactions/contact/{contactId}")
    public ResponseEntity<Object> getTransactionsForContact(@PathVariable String contactId) {
        String authUser = getAuthenticatedUsername();
        Optional<P2PContact> contactOpt = p2pService.getContact(contactId);
        if (contactOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
        }
        if (!isOwner(contactOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return ResponseEntity.ok(p2pService.getTransactionsForContact(contactId));
    }

    @PostMapping("/transactions")
    public ResponseEntity<Object> addTransaction(@RequestBody P2PTransaction transaction) {
        String authUser = getAuthenticatedUsername();
        if (transaction.getUsername() != null && !transaction.getUsername().isBlank() && !isOwner(transaction.getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden: cannot create transaction for another user");
        }
        if (transaction.getContactId() == null || transaction.getContactId().isBlank()) {
            return ResponseEntity.badRequest().body("Contact ID is required");
        }
        Optional<P2PContact> contactOpt = p2pService.getContact(transaction.getContactId());
        if (contactOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
        }
        if (!isOwner(contactOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        transaction.setUsername(authUser);
        try {
            P2PTransaction created = p2pService.addTransaction(transaction);
            return new ResponseEntity<>(created, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>("Error: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @DeleteMapping("/transactions/{id}")
    public ResponseEntity<Object> deleteTransaction(@PathVariable String id) {
        String authUser = getAuthenticatedUsername();
        Optional<P2PTransaction> txOpt = p2pService.getTransaction(id);
        if (txOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Transaction not found");
        }
        if (!isOwner(txOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        boolean deleted = p2pService.deleteTransaction(id);
        if (deleted) {
            return ResponseEntity.ok("Transaction deleted successfully");
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Transaction not found");
    }

    @PostMapping("/settle/{contactId}")
    public ResponseEntity<Object> settleUp(@PathVariable String contactId, @RequestBody(required = false) Map<String, String> payload) {
        String authUser = getAuthenticatedUsername();
        Optional<P2PContact> contactOpt = p2pService.getContact(contactId);
        if (contactOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Contact not found");
        }
        if (!isOwner(contactOpt.get().getUsername(), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        if (payload != null && payload.get("username") != null && !payload.get("username").isBlank()
                && !isOwner(payload.get("username"), authUser)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        try {
            String paymentMode = payload != null ? payload.get("paymentMode") : "Cash";
            P2PTransaction settlingTx = p2pService.settleUp(contactId, authUser, paymentMode);
            return ResponseEntity.ok(settlingTx);
        } catch (IllegalStateException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>("Error settling balance: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}

