package com.airplane.service;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.AuthResponse;
import com.airplane.dto.Views.UserView;
import com.airplane.model.Role;
import com.airplane.model.User;
import com.airplane.repo.UserRepository;
import com.airplane.security.JwtService;
import com.airplane.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AuditService audit;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.audit = audit;
    }

    @Transactional
    public AuthResponse register(Requests.Register req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) throw ApiException.conflict("An account with this email already exists");
        User u = users.save(new User(req.fullName().trim(), email, encoder.encode(req.password()), req.phone(), Role.CUSTOMER));
        audit.log(email, "REGISTER", "Customer account created");
        return new AuthResponse(jwt.issue(u.getEmail(), u.getRole().name()), UserView.of(u));
    }

    @Transactional
    public AuthResponse login(Requests.Login req) {
        User u = users.findByEmailIgnoreCase(req.email().trim())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!u.isActive()) throw new ApiException(HttpStatus.FORBIDDEN, "This account has been deactivated");
        audit.log(u.getEmail(), "LOGIN", "Signed in as " + u.getRole());
        return new AuthResponse(jwt.issue(u.getEmail(), u.getRole().name()), UserView.of(u));
    }
}
