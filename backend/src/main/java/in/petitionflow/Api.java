package in.petitionflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

record Register(@NotBlank String name, @Email @NotBlank String email,
                @Pattern(regexp = "\\d{10}") String phone, @Size(min = 8, max = 64) String password) {}
record Login(@NotBlank String email, @NotBlank String password) {}
record NewPetition(@NotBlank String category, @NotBlank String district,
                   @NotBlank @Size(max = 200) String subject, @NotBlank @Size(max = 4000) String description) {}
record Assign(@NotNull UUID officerId) {}
record Change(@NotNull Status status, @NotBlank @Size(max = 250) String remarks) {}

@RestController @RequestMapping("/api") @Transactional
class Api {
    private final Users users; private final Petitions petitions; private final Histories histories;
    private final BCryptPasswordEncoder enc; private final JwtEncoder jwt; private final int deadlineDays;

    private final Notes notes;

    Api(Notes n, Users u, Petitions p, Histories h, BCryptPasswordEncoder e, JwtEncoder j,
        @Value("${app.deadline-days}") int days) {
        notes = n; users = u; petitions = p; histories = h; enc = e; jwt = j; deadlineDays = days;
    }

    @PostMapping("/auth/register")
    Map<String, String> register(@Valid @RequestBody Register r) {
        if (users.findByEmail(r.email()).isPresent()) throw fail(HttpStatus.CONFLICT, "Email already registered");
        var u = new User();
        u.name = r.name(); u.email = r.email(); u.phone = r.phone();
        u.password = enc.encode(r.password()); u.role = Role.CITIZEN;
        return token(users.save(u));
    }

    @PostMapping("/auth/login")
    Map<String, String> login(@Valid @RequestBody Login r) {
        return users.findByEmail(r.email()).filter(u -> enc.matches(r.password(), u.password))
            .map(this::token).orElseThrow(() -> fail(HttpStatus.UNAUTHORIZED, "Wrong email or password"));
    }

    @PostMapping("/petitions")
    Petition create(@AuthenticationPrincipal Jwt me, @Valid @RequestBody NewPetition r) {
        require(me, Role.CITIZEN);
        var p = new Petition();
        p.trackingId = "PF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        p.citizenId = id(me); p.category = r.category(); p.district = r.district();
        p.subject = r.subject(); p.description = r.description();
        p.deadline = LocalDate.now().plusDays(deadlineDays);
        move(p, Status.RECEIVED, id(me), "Petition submitted");
        return p;
    }

    @GetMapping("/petitions")
    List<Petition> list(@AuthenticationPrincipal Jwt me) {
        return switch (role(me)) {
            case ADMIN -> petitions.findAll();
            case OFFICER -> petitions.findByOfficerId(id(me));
            case CITIZEN -> petitions.findByCitizenId(id(me));
        };
    }

    @GetMapping("/officers")
    List<User> officers(@AuthenticationPrincipal Jwt me) {
        require(me, Role.ADMIN);
        return users.findByRole(Role.OFFICER);
    }

    @PostMapping("/petitions/{pid}/assign")
    Petition assign(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid, @Valid @RequestBody Assign r) {
        require(me, Role.ADMIN);
        var p = find(pid);
        var officer = users.findById(r.officerId()).filter(u -> u.role == Role.OFFICER)
            .orElseThrow(() -> fail(HttpStatus.BAD_REQUEST, "Not an officer"));
        if (EnumSet.of(Status.RESOLVED, Status.REJECTED, Status.CLOSED).contains(p.status))
            throw fail(HttpStatus.CONFLICT, "Petition is already finished");
        p.officerId = officer.id;
        move(p, Status.ASSIGNED, id(me), "Assigned to " + officer.name);
        return p;
    }

    @PatchMapping("/petitions/{pid}/status")
    Petition status(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid, @Valid @RequestBody Change r) {
        var p = find(pid);
        boolean allowed = switch (role(me)) {
            case OFFICER -> id(me).equals(p.officerId) && (
                p.status == Status.ASSIGNED && r.status() == Status.UNDER_ENQUIRY
                || p.status == Status.UNDER_ENQUIRY && r.status() == Status.ACTION_TAKEN);
            case ADMIN -> switch (r.status()) {
                case UNDER_REVIEW -> p.status == Status.RECEIVED;
                case RESOLVED -> p.status == Status.ACTION_TAKEN;
                case REJECTED -> p.status == Status.UNDER_REVIEW;
                case CLOSED -> p.status == Status.RESOLVED || p.status == Status.REJECTED;
                default -> false;
            };
            case CITIZEN -> false;
        };
        if (!allowed) throw fail(HttpStatus.FORBIDDEN, "This status change is not allowed");
        move(p, r.status(), id(me), r.remarks());
        return p;
    }

    @GetMapping("/petitions/{pid}/history")
    List<History> history(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid) {
        var p = find(pid);
        if (role(me) != Role.ADMIN && !id(me).equals(p.citizenId) && !id(me).equals(p.officerId))
            throw new AccessDeniedException("Not your petition");
        return histories.findByPetitionIdOrderByAt(pid);
    }

    @GetMapping("/public/track")
    Map<String, Object> track(@RequestParam String trackingId, @RequestParam String phone) {
        var p = petitions.findByTrackingId(trackingId)
            .filter(x -> users.findById(x.citizenId).map(u -> u.phone.equals(phone)).orElse(false))
            .orElseThrow(() -> fail(HttpStatus.NOT_FOUND, "No matching petition"));
        return Map.of("trackingId", p.trackingId, "status", p.status, "deadline", p.deadline);
    }

    private void move(Petition p, Status next, UUID by, String remarks) {
        var h = new History();
        h.previousStatus = p.status; h.newStatus = next; h.changedBy = by; h.remarks = remarks;
        p.status = next;
        h.petitionId = petitions.save(p).id;
        histories.save(h);
        notes.changed(p);
    }
    private Map<String, String> token(User u) {
        var claims = JwtClaimsSet.builder().subject(u.id.toString()).claim("role", u.role.name())
            .expiresAt(Instant.now().plus(Duration.ofHours(8))).build();
        var t = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return Map.of("token", t.getTokenValue(), "role", u.role.name());
    }
    private Petition find(UUID pid) {
        return petitions.findById(pid).orElseThrow(() -> fail(HttpStatus.NOT_FOUND, "Petition not found"));
    }
    private static UUID id(Jwt j) { return UUID.fromString(j.getSubject()); }
    private static Role role(Jwt j) { return Role.valueOf(j.getClaimAsString("role")); }
    private static void require(Jwt j, Role r) { if (role(j) != r) throw new AccessDeniedException("Forbidden"); }
    private static ResponseStatusException fail(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
}
