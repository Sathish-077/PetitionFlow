package in.petitionflow;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

enum Role { CITIZEN, OFFICER, ADMIN }
enum Status { RECEIVED, UNDER_REVIEW, ASSIGNED, UNDER_ENQUIRY, ACTION_TAKEN, RESOLVED, REJECTED, CLOSED }

@Entity @Table(name = "users")
class User {
    @Id @GeneratedValue public UUID id;
    public String name;
    @Column(unique = true, nullable = false) public String email;
    public String phone;
    @com.fasterxml.jackson.annotation.JsonIgnore public String password;
    @Enumerated(EnumType.STRING) public Role role;
}

@Entity @Table(name = "petitions")
class Petition {
    @Id @GeneratedValue public UUID id;
    @Column(unique = true) public String trackingId;
    public UUID citizenId, officerId;
    public String category, district, subject;
    @Column(length = 4000) public String description;
    @Enumerated(EnumType.STRING) public Status status;
    public Instant createdAt = Instant.now();
    public LocalDate deadline;
}

@Entity @Table(name = "status_history", indexes = @Index(columnList = "petitionId"))
class History {
    @Id @GeneratedValue public UUID id;
    public UUID petitionId, changedBy;
    @Enumerated(EnumType.STRING) public Status previousStatus, newStatus;
    public String remarks;
    public Instant at = Instant.now();
}

interface Users extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    List<User> findByRole(Role role);
}
interface Petitions extends JpaRepository<Petition, UUID> {
    List<Petition> findByCitizenId(UUID id);
    List<Petition> findByOfficerId(UUID id);
    Optional<Petition> findByTrackingId(String trackingId);
}
interface Histories extends JpaRepository<History, UUID> {
    List<History> findByPetitionIdOrderByAt(UUID id);
}
