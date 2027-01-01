package in.petitionflow;

import jakarta.persistence.*;
import java.io.IOException;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Entity @Table(name = "documents", indexes = @Index(columnList = "petitionId"))
class Document {
    @Id @GeneratedValue public UUID id;
    public UUID petitionId;
    public String filename, contentType, category, applicantName, subject;
    public Double confidence;
    @Column(length = 600) public String summary;
    @Column(length = 4000) public String extractedText;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(length = 5242880) public byte[] data;
}

interface Documents extends JpaRepository<Document, UUID> {
    List<Document> findByPetitionId(UUID id);
}

record Analysis(String text, String name, String subject, String category, Double confidence, String summary) {}
record Match(String id, double score) {}

@RestController @RequestMapping("/api")
class Docs {
    private final Documents documents; private final Petitions petitions; private final RestClient ai;

    Docs(Documents d, Petitions p, @Value("${app.ai-url}") String url) {
        documents = d; petitions = p; ai = RestClient.create(url);
    }

    @PostMapping("/petitions/{pid}/documents")
    Document upload(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid,
                    @RequestParam MultipartFile file) throws IOException {
        visible(me, pid);
        var type = file.getContentType();
        if (type == null || !List.of("application/pdf", "image/png", "image/jpeg").contains(type))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PDF, PNG or JPEG");
        var d = new Document();
        d.petitionId = pid; d.contentType = type; d.data = file.getBytes();
        d.filename = Objects.requireNonNullElse(file.getOriginalFilename(), "document");
        try {
            var body = new LinkedMultiValueMap<String, Object>();
            body.add("file", new ByteArrayResource(d.data) {
                @Override public String getFilename() { return "upload"; }
            });
            var a = ai.post().uri("/analyze").contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body).retrieve().body(Analysis.class);
            d.extractedText = a.text(); d.category = a.category(); d.confidence = a.confidence();
            d.summary = a.summary(); d.applicantName = limit(a.name()); d.subject = limit(a.subject());
        } catch (Exception e) {
            d.summary = "AI analysis unavailable. The document was saved.";
        }
        return documents.save(d);
    }

    @GetMapping("/petitions/{pid}/documents")
    List<Document> list(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid) {
        visible(me, pid);
        return documents.findByPetitionId(pid);
    }

    @GetMapping("/documents/{id}")
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt me, @PathVariable UUID id) {
        var d = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        visible(me, d.petitionId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(d.contentType))
            .header("Content-Disposition", "attachment").body(d.data);
    }

    @GetMapping("/petitions/{pid}/duplicates")
    List<Match> duplicates(@AuthenticationPrincipal Jwt me, @PathVariable UUID pid) {
        if (!"ADMIN".equals(me.getClaimAsString("role"))) throw new AccessDeniedException("Admin only");
        var p = visible(me, pid);
        var others = petitions.findAll().stream().filter(o -> !o.id.equals(pid))
            .map(o -> Map.of("id", o.trackingId, "text", o.subject + " " + o.description)).toList();
        return List.of(ai.post().uri("/duplicate-check").contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("target", p.subject + " " + p.description, "others", others))
            .retrieve().body(Match[].class));
    }

    private Petition visible(Jwt me, UUID pid) {
        var p = petitions.findById(pid).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var user = UUID.fromString(me.getSubject());
        if (!"ADMIN".equals(me.getClaimAsString("role")) && !user.equals(p.citizenId) && !user.equals(p.officerId))
            throw new AccessDeniedException("Not your petition");
        return p;
    }
    private static String limit(String s) { return s == null || s.length() <= 250 ? s : s.substring(0, 250); }
}
