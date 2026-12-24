package com.yourapp.expenseinvoice.user;

import com.yourapp.expenseinvoice.billing.QuotaService;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yourapp.expenseinvoice.auth.CurrentUserProvider;
import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class UserService {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserProvider currentUser;
    private final QuotaService quota;

    public List<UserResponse> listUsers() {
    	return appUserRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest req) {
    	if (appUserRepository.existsByEmail(req.email())) {
            throw new ConflictException("Email already in use for this tenant: " + req.email());
        }
    	
        AppUser user = new AppUser();
        
        user.setEmail(req.email());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(req.role());
        user.setEnabled(true);
        quota.checkNewUser(); // after hashing, so the lock is held only briefly
        return toResponse(appUserRepository.save(user));
    }

    @Transactional
    public UserResponse updateUser(UUID id, UpdateUserRequest req) {
    	AppUser user = appUserRepository.findById(id)
    	        .orElseThrow(() -> new ResourceNotFoundException("User", id));
        if (req.role() != null) {
            user.setRole(req.role());
        }
        if (req.enabled() != null) {
            if (req.enabled() && !user.isEnabled()) {
                quota.checkNewUser();
            }
            user.setEnabled(req.enabled());
        }
        return toResponse(appUserRepository.save(user));
    }

    private UserResponse toResponse(AppUser u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getRole(), u.isEnabled());
    }
}