package in.petitionflow;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.LocalDate;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class App {
    public static void main(String[] args) { SpringApplication.run(App.class, args); }

    @Bean BCryptPasswordEncoder encoder() { return new BCryptPasswordEncoder(); }

    @Bean JwtEncoder jwtEncoder(@Value("${app.jwt-secret}") String s) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(s.getBytes()));
    }

    @Bean JwtDecoder jwtDecoder(@Value("${app.jwt-secret}") String s) {
        return NimbusJwtDecoder.withSecretKey(new SecretKeySpec(s.getBytes(), "HmacSHA256")).build();
    }

    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return http.csrf(c -> c.disable())
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/**", "/api/public/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/error").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)))
            .build();
    }

    @Bean CommandLineRunner seed(Users users, Petitions petitions, BCryptPasswordEncoder enc,
                                 @Value("${app.demo-password}") String password) {
        return args -> {
            if (users.count() > 0) return;
            String hash = enc.encode(password);
            String[][] demo = {{"admin", "ADMIN"}, {"officer1", "OFFICER"}, {"officer2", "OFFICER"},
                               {"officer3", "OFFICER"}, {"citizen", "CITIZEN"}};
            User citizen = null;
            for (var d : demo) {
                var u = new User();
                u.name = "Demo " + d[0]; u.email = d[0] + "@demo.test"; u.phone = "0000000000";
                u.password = hash; u.role = Role.valueOf(d[1]);
                citizen = users.save(u);
            }
            String[] cats = {"Land", "Road", "Water", "Electricity", "Welfare"};
            for (int i = 1; i <= 20; i++) {
                var p = new Petition();
                p.trackingId = "PF-DEMO-" + i; p.citizenId = citizen.id;
                p.category = cats[i % 5]; p.district = "Demo District";
                p.subject = "[DEMO] " + p.category + " grievance " + i;
                p.description = "Synthetic demonstration petition.";
                p.status = Status.RECEIVED; p.deadline = LocalDate.now().plusDays(i - 5);
                petitions.save(p);
            }
        };
    }
}
