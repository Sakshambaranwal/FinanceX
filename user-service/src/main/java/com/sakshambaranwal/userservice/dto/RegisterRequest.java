package com.sakshambaranwal.userservice.dto;

import java.util.List;

import com.sakshambaranwal.userservice.entity.Address;

import lombok.Data;

@Data
public class RegisterRequest {
    private String username;
    private String password;
    private String email;
    private String phone;
    private String firstname;
    private String lastname;
    private String currency;
    private List<Address> addresses;
}
