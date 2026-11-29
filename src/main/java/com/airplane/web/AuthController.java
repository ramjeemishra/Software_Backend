package com.airplane.web;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.*;
import com.airplane.repo.NotificationRepository;
import com.airplane.security.CurrentUser;
import com.airplane.service.AuthService;
import com.airplane.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AuthService auth;
    private final UserService users;
    private final NotificationRepository notifications;

    public AuthController(AuthService auth, UserService users, NotificationRepository notifications) {
        this.auth = auth;
        this.users = users;
        this.notifications = notifications;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody Requests.Register req) { return auth.register(req); }

    @PostMapping("/auth/login")
    public AuthResponse login(@Valid @RequestBody Requests.Login req) { return auth.login(req); }

    @GetMapping("/auth/me")
    public UserView me(@AuthenticationPrincipal CurrentUser me) { return UserView.of(users.get(me.id())); }

    @GetMapping("/notifications/my")
    public List<NotificationView> myNotifications(@AuthenticationPrincipal CurrentUser me) {
        return notifications.findByRecipientIdOrderByCreatedAtDesc(me.id()).stream().map(NotificationView::of).toList();
    }
}
