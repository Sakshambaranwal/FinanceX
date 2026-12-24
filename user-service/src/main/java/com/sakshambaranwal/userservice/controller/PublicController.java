package com.sakshambaranwal.userservice.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.sakshambaranwal.userservice.dto.RegisterRequest;
import com.sakshambaranwal.userservice.entity.Role;
import com.sakshambaranwal.userservice.entity.User;
import com.sakshambaranwal.userservice.service.UserService;


@RestController
public class PublicController {

    @Autowired
    UserService userService;
    
    @PostMapping("/register")
    public ResponseEntity<Object> register(@RequestBody RegisterRequest request) {
        try {
            User user = new User();
            user.setUsername(request.getUsername());
            user.setPassword(request.getPassword());
            user.setEmail(request.getEmail());
            user.setPhone(request.getPhone());
            user.setFirstname(request.getFirstname());
            user.setLastname(request.getLastname());
            user.setCurrency(request.getCurrency());
            user.setAddresses(request.getAddresses());
            // Enforce default non-privileged state regardless of payload
            user.setRole(Role.USER);
            user.setPremium(false);
            user.setEmailVerified(false);
            user.setPhoneVerified(false);
            user.setAuthProvider("LOCAL");

            String jwt = userService.addUser(user);
            return new ResponseEntity<>(jwt, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }


    @GetMapping("/login")
    public ResponseEntity<Object> login(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Basic ")) {
            return new ResponseEntity<>("Missing or invalid Authorization header", HttpStatus.UNAUTHORIZED);
        }
        try {
            String token = userService.login(authHeader);
            return new ResponseEntity<>(token, HttpStatus.OK);
        } catch (org.springframework.security.core.AuthenticationException e) {
            return new ResponseEntity<>("Invalid credentials", HttpStatus.UNAUTHORIZED);
        } catch (Exception e) {
            return new ResponseEntity<>("Login error: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/auth/google")
    public ResponseEntity<Object> googleAuth(@RequestBody java.util.Map<String, String> payload) {
        String idToken = payload != null ? payload.get("idToken") : null;
        if (idToken == null || idToken.isBlank()) {
            return new ResponseEntity<>("Missing Google ID token", HttpStatus.BAD_REQUEST);
        }
        try {
            String jwt = userService.loginWithGoogle(idToken);
            return ResponseEntity.ok(jwt);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>("Google authentication failed: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/ping")
    public ResponseEntity<String> ping() {
        return new ResponseEntity<>("pong", HttpStatus.OK);
    }
}
