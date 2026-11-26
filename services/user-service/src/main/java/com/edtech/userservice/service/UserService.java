package com.edtech.userservice.service;

import com.edtech.userservice.domain.User;
import com.edtech.userservice.domain.UserRole;
import com.edtech.userservice.dto.RegisterUserRequest;
import com.edtech.userservice.dto.UpdateUserRequest;
import com.edtech.userservice.dto.UserResponse;
import com.edtech.userservice.exception.UserAlreadyExistsException;
import com.edtech.userservice.exception.UserNotFoundException;
import com.edtech.userservice.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // Constructor injection for UserRepository and PasswordEncoder these are dependencies that the UserService needs to perform its operations. 
    // Spring will automatically inject the appropriate beans when creating an instance of UserService.
    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse registerUser(RegisterUserRequest request) {
        String email = request.email().trim();
        if (userRepository.existsByEmail(email)) {
            throw new UserAlreadyExistsException(email);
        }

        User user = User.register(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName(),
                request.phoneNumber(),
                request.role() == null ? UserRole.STUDENT : request.role(),
                request.instituteId()
        );

        User savedUser = userRepository.save(user);
        return toResponse(savedUser);
    }

    public List<UserResponse> getUsers() {
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    public UserResponse getUserById(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));
        return toResponse(user);
    }

    @Transactional
    public UserResponse updateUser(UUID userId, UpdateUserRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName());
        }
        if (request.phoneNumber() != null) {
            user.setPhoneNumber(request.phoneNumber());
        }
        if (request.role() != null) {
            user.setRole(request.role());
        }
        if (request.status() != null) {
            user.setStatus(request.status());
        }
        if (request.instituteId() != null) {
            user.setInstituteId(request.instituteId());
        }

        return toResponse(userRepository.save(user));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getStatus(),
                user.getInstituteId(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
