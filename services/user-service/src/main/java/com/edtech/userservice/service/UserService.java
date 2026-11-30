package com.edtech.userservice.service;

import com.edtech.userservice.domain.User;
import com.edtech.userservice.domain.UserRole;
import com.edtech.userservice.dto.RegisterUserRequest;
import com.edtech.userservice.dto.UpdateUserRequest;
import com.edtech.userservice.dto.UserResponse;
import com.edtech.userservice.exception.UserAlreadyExistsException;
import com.edtech.userservice.exception.InvalidUserRoleException;
import com.edtech.userservice.exception.UserNotFoundException;
import com.edtech.userservice.repository.UserRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public UserResponse registerUser(RegisterUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new UserAlreadyExistsException(email);
        }
        if (request.role() != UserRole.STUDENT && request.role() != UserRole.TEACHER) {
            throw new InvalidUserRoleException();
        }

        User user = User.register(
                email,
                request.fullName(),
                request.phoneNumber(),
                request.role() == null ? UserRole.STUDENT : request.role(),
                request.profileImage()
        );

        User savedUser = userRepository.save(user);
        return toResponse(savedUser);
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
        if (request.profileImage() != null) {
            user.setProfileImage(request.profileImage());
        }

        return toResponse(userRepository.save(user));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getProfileImage(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
