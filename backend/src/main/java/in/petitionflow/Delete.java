package in.petitionflow;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api") @Transactional
class DeleteApi {
    private final Petitions petitions; private final Documents documents; private final Histories histories;
    DeleteApi(Petitions p, Documents d, Histories h) { petitions = p; documents = d; histories = h; }

    @DeleteMapping("/documents/{id}")
    Map<String, String> document(@AuthenticationPrincipal Jwt me, @PathVariable UUID id) {
        var d = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        allow(me, find(d.petitionId));
        documents.delete(d);
        return Map.of("result", "deleted");
    }

    @DeleteMapping("/petitions/{id}")
    Map<String, String> petition(@AuthenticationPrincipal Jwt me, @PathVariable UUID id) {
        var p = find(id);
        allow(me, p);
        documents.deleteAll(documents.findByPetitionId(id));
        histories.deleteAll(histories.findByPetitionIdOrderByAt(id));
        petitions.delete(p);
        return Map.of("result", "deleted");
    }

    // Admin can delete anything; a citizen only their own petition while it is still RECEIVED
    private void allow(Jwt me, Petition p) {
        boolean admin = "ADMIN".equals(me.getClaimAsString("role"));
        boolean owner = me.getSubject().equals(p.citizenId.toString()) && p.status == Status.RECEIVED;
        if (!admin && !owner) throw new AccessDeniedException("Delete is not allowed");
    }

    private Petition find(UUID id) {
        return petitions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
