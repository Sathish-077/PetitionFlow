package in.petitionflow;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Entity @Table(name = "notifications", indexes = @Index(columnList = "userId"))
class Notification {
    @Id @GeneratedValue public UUID id;
    public UUID userId;
    public String message;
    public boolean seen;
    public Instant createdAt = Instant.now();
}

interface Notifications extends JpaRepository<Notification, UUID> {
    List<Notification> findTop20ByUserIdOrderByCreatedAtDesc(UUID userId);
    boolean existsByUserIdAndMessage(UUID userId, String message);
}

@Component
class Notes {
    private final Notifications notes; private final Petitions petitions; private final Users users;
    Notes(Notifications n, Petitions p, Users u) { notes = n; petitions = p; users = u; }

    void send(UUID userId, String message) {
        var n = new Notification();
        n.userId = userId; n.message = message;
        notes.save(n);
    }

    void changed(Petition p) {
        send(p.citizenId, p.trackingId + ": " + p.status);
        if (p.status == Status.ASSIGNED) send(p.officerId, p.trackingId + " assigned to you");
    }

    @Scheduled(initialDelay = 10000, fixedDelay = 3600000)
    void overdue() {
        var done = EnumSet.of(Status.RESOLVED, Status.REJECTED, Status.CLOSED);
        for (var p : petitions.findAll()) {
            if (done.contains(p.status) || !p.deadline.isBefore(LocalDate.now())) continue;
            var targets = new ArrayList<UUID>(users.findByRole(Role.ADMIN).stream().map(u -> u.id).toList());
            if (p.officerId != null) targets.add(p.officerId);
            var message = p.trackingId + " is overdue";
            for (var id : targets) if (!notes.existsByUserIdAndMessage(id, message)) send(id, message);
        }
    }
}

record NewOfficer(@NotBlank String name, @Email @NotBlank String email, @Size(min = 8, max = 64) String password) {}

@RestController @RequestMapping("/api")
class ExtrasApi {
    private final Notifications notes; private final Users users; private final BCryptPasswordEncoder enc;
    ExtrasApi(Notifications n, Users u, BCryptPasswordEncoder e) { notes = n; users = u; enc = e; }

    @GetMapping("/notifications")
    List<Notification> mine(@AuthenticationPrincipal Jwt me) {
        return notes.findTop20ByUserIdOrderByCreatedAtDesc(UUID.fromString(me.getSubject()));
    }

    @PatchMapping("/notifications/{id}/read")
    Notification read(@AuthenticationPrincipal Jwt me, @PathVariable UUID id) {
        var n = notes.findById(id).filter(x -> x.userId.toString().equals(me.getSubject()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        n.seen = true;
        return notes.save(n);
    }

    @PostMapping("/officers")
    User addOfficer(@AuthenticationPrincipal Jwt me, @Valid @RequestBody NewOfficer r) {
        if (!"ADMIN".equals(me.getClaimAsString("role"))) throw new AccessDeniedException("Admin only");
        if (users.findByEmail(r.email()).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already used");
        var u = new User();
        u.name = r.name(); u.email = r.email(); u.password = enc.encode(r.password()); u.role = Role.OFFICER;
        return users.save(u);
    }
}
