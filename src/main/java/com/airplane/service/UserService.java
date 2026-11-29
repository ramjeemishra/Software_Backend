package com.airplane.service;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.UserView;
import com.airplane.model.Role;
import com.airplane.model.User;
import com.airplane.repo.UserRepository;
import com.airplane.security.CurrentUser;
import com.airplane.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserService(UserRepository users, PasswordEncoder encoder, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.audit = audit;
    }

    public User get(Long id) { return users.findById(id).orElseThrow(() -> ApiException.notFound("User")); }

    public List<UserView> list(Role role) {
        return (role == null ? users.findAllByOrderByCreatedAtDesc() : users.findByRoleOrderByFullName(role))
                .stream().map(UserView::of).toList();
    }

    @Transactional
    public UserView create(Requests.CreateStaff req, CurrentUser actor) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) throw ApiException.conflict("An account with this email already exists");
        User u = users.save(new User(req.fullName().trim(), email, encoder.encode(req.password()), req.phone(), req.role()));
        audit.log(actor.email(), "USER_CREATE", "Created " + req.role() + " account " + email);
        return UserView.of(u);
    }

    @Transactional
    public UserView setActive(Long id, boolean active, CurrentUser actor) {
        User u = get(id);
        if (u.getId().equals(actor.id())) throw ApiException.badRequest("You cannot deactivate your own account");
        u.setActive(active);
        audit.log(actor.email(), active ? "USER_ACTIVATE" : "USER_DEACTIVATE", u.getEmail());
        return UserView.of(u);
    }
}
