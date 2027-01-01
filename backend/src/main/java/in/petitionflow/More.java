package in.petitionflow;

import jakarta.persistence.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.context.annotation.Configuration;

@Entity @Table(name = "audit_logs")
class Audit {
    @Id @GeneratedValue public UUID id;
    public String userId, action;
    public Instant createdAt = Instant.now();
}

interface Audits extends JpaRepository<Audit, UUID> {
    List<Audit> findTop50ByOrderByCreatedAtDesc();
}

@Configuration
class AuditConfig implements WebMvcConfigurer {
    private final Audits audits;
    AuditConfig(Audits a) { audits = a; }

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public void afterCompletion(HttpServletRequest req, HttpServletResponse res,
                                                  Object handler, Exception ex) {
                var user = req.getUserPrincipal();
                if (user == null || req.getMethod().equals("GET") || res.getStatus() >= 400) return;
                var a = new Audit();
                a.userId = user.getName(); a.action = req.getMethod() + " " + req.getRequestURI();
                audits.save(a);
            }
        });
    }
}

record Reason(@NotBlank @Size(max = 200) String reason) {}
record Deadline(@NotNull @FutureOrPresent LocalDate deadline) {}
record Correction(@Size(max = 250) String applicantName, @Size(max = 250) String subject) {}

@RestController @RequestMapping("/api")
class MoreApi {
    private final Petitions petitions; private final Users users; private final Documents documents;
    private final Audits audits; private final Notes notes;
    MoreApi(Petitions p, Users u, Documents d, Audits a, Notes n) {
        petitions = p; users = u; documents = d; audits = a; notes = n;
    }

    @PostMapping("/petitions/{pid}/reassign-request")
    Map<String, String> reassign(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid, @Valid @RequestBody Reason r) {
        var p = find(pid);
        if (p.officerId == null || !p.officerId.toString().equals(me.getSubject()))
            throw new AccessDeniedException("Not assigned to you");
        for (var admin : users.findByRole(Role.ADMIN))
            notes.send(admin.id, p.trackingId + " reassignment requested: " + r.reason());
        return Map.of("result", "sent");
    }

    @PatchMapping("/petitions/{pid}/deadline")
    Petition deadline(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid, @Valid @RequestBody Deadline r) {
        admin(me);
        var p = find(pid);
        p.deadline = r.deadline();
        return petitions.save(p);
    }

    @PatchMapping("/documents/{id}")
    Document correct(@AuthenticationPrincipal Jwt me, @PathVariable UUID id, @Valid @RequestBody Correction r) {
        var d = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var p = find(d.petitionId);
        var user = UUID.fromString(me.getSubject());
        if (!"ADMIN".equals(me.getClaimAsString("role")) && !user.equals(p.citizenId) && !user.equals(p.officerId))
            throw new AccessDeniedException("Not your petition");
        d.applicantName = r.applicantName(); d.subject = r.subject();
        return documents.save(d);
    }

    @GetMapping("/audit-logs")
    List<Audit> logs(@AuthenticationPrincipal Jwt me) {
        admin(me);
        return audits.findTop50ByOrderByCreatedAtDesc();
    }

    private Petition find(UUID id) {
        return petitions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private void admin(Jwt me) {
        if (!"ADMIN".equals(me.getClaimAsString("role"))) throw new AccessDeniedException("Admin only");
    }
}
