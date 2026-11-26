package com.edtech.userservice.controller;

import com.edtech.userservice.dto.RegisterUserRequest;
import com.edtech.userservice.dto.UpdateUserRequest;
import com.edtech.userservice.dto.UserResponse;
import com.edtech.userservice.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class UserController {

    private final UserService userService;

    // Constructor injection for UserService
    public UserController(UserService userService) {
        this.userService = userService;
    }

    // @Valid checks the request body against the constraints defined in the RegisterUserRequest class.
    // If any constraint is violated, a MethodArgumentNotValidException will be thrown, and Spring will return a 400 Bad Request response with details about the validation errors.
    @PostMapping("/users")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody RegisterUserRequest request) {
        UserResponse createdUser = userService.registerUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdUser);
    }

    @GetMapping("/users")
    public List<UserResponse> listUsers() {
        return userService.getUsers();
    }

    @GetMapping("/users/{userId}")
    public UserResponse getUser(@PathVariable UUID userId) {
        return userService.getUserById(userId);
    }

    @PutMapping("/users/{userId}")
    public UserResponse updateUser(@PathVariable UUID userId, @RequestBody UpdateUserRequest request) {
        return userService.updateUser(userId, request);
    }
}
