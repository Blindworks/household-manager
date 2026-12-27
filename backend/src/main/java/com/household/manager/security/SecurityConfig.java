package com.household.manager.security;

import tools.jackson.databind.ObjectMapper;
import com.household.manager.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Zentrale Security-Konfiguration: Session-Login fuer Menschen,
 * X-API-Token fuer Maschinen, Rollenmatrix laut Spec
 * docs/superpowers/specs/2026-07-25-user-management-design.md.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@Slf4j
public class SecurityConfig {

    /** Zusatz-Authority aller Service-Token-Requests (Maschinen-Endpunkte). */
    public static final String SERVICE_AUTHORITY = "SERVICE";

    private final ServiceTokenAuthFilter serviceTokenAuthFilter;
    private final DisabledUserSessionFilter disabledUserSessionFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("""
                ROLE_ADMIN > ROLE_MEMBER
                ROLE_MEMBER > ROLE_KIOSK
                """);
    }

    @Bean
    public AuthenticationManager authenticationManager(AppUserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public TokenBasedRememberMeServices rememberMeServices(
            @Value("${auth.remember-me-key:}") String configuredKey,
            AppUserDetailsService userDetailsService) {
        String key = configuredKey;
        if (!StringUtils.hasText(key)) {
            key = UUID.randomUUID().toString();
            log.warn("auth.remember-me-key ist nicht gesetzt — Remember-Me-Logins "
                    + "ueberleben den naechsten Neustart nicht. REMEMBER_ME_KEY setzen!");
        }
        TokenBasedRememberMeServices services = new TokenBasedRememberMeServices(key, userDetailsService);
        services.setAlwaysRemember(true);
        services.setTokenValiditySeconds((int) Duration.ofDays(90).toSeconds());
        services.setCookieName("HM_REMEMBER");
        return services;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           SecurityContextRepository securityContextRepository,
                                           TokenBasedRememberMeServices rememberMeServices) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        // Default waere der Kontextpfad (/api) — dann sieht document.cookie der
        // unter / laufenden Angular-App das XSRF-TOKEN-Cookie nicht und jeder
        // POST scheitert mit 403 (Angulars XSRF-Interceptor sendet keinen Header)
        csrfTokenRepository.setCookiePath("/");
        http
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        // Token-Requests haben keinen Cookie-Kontext -> kein CSRF-Risiko
                        .ignoringRequestMatchers(
                                request -> request.getHeader(ServiceTokenAuthFilter.TOKEN_HEADER) != null)
                        // Login needs no CSRF token: it sends credentials, not a session, and
                        // a missing or stale XSRF cookie (seen on iPhones behind Cloudflare
                        // Access) otherwise ends every login attempt in a silent 403
                        .ignoringRequestMatchers(PathPatternRequestMatcher.withDefaults()
                                .matcher(HttpMethod.POST, "/v1/auth/login"))
                        // The door key in the header is the credential, cookies play no part
                        .ignoringRequestMatchers(PathPatternRequestMatcher.withDefaults()
                                .matcher(HttpMethod.POST, "/v1/door-keys/open")))
                .cors(Customizer.withDefaults())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .rememberMe(remember -> remember.rememberMeServices(rememberMeServices))
                .addFilterBefore(serviceTokenAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(disabledUserSessionFilter, SecurityContextHolderFilter.class)
                .addFilterBefore(new LegacyCsrfCookieCleanupFilter(), CsrfFilter.class)
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, "Unauthorized",
                                        "Anmeldung erforderlich."))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, HttpStatus.FORBIDDEN, "Forbidden",
                                        "Keine Berechtigung fuer diese Aktion.")))
                .authorizeHttpRequests(auth -> auth
                        // Login/Logout und Actuator-Health bleiben offen
                        .requestMatchers("/v1/auth/login", "/v1/auth/logout").permitAll()
                        // Only redirects to "/": a top-level navigation here lets Cloudflare Access
                        // renew its expired session, which a cached PWA shell never triggers
                        .requestMatchers(HttpMethod.GET, "/v1/auth/reauth").permitAll()
                        .requestMatchers("/management/**").permitAll()
                        // Dokumentierter oeffentlicher Monitoring-Endpunkt, siehe backend/README
                        .requestMatchers("/v1/health/**").permitAll()
                        // Public half of the Tesla fleet key; Tesla and the car fetch it without login
                        .requestMatchers(HttpMethod.GET, "/v1/tesla/fleet/public-key.pem").permitAll()
                        // NFC tag at the front door: DoorOpenController checks the door key itself
                        .requestMatchers(HttpMethod.POST, "/v1/door-keys/open").permitAll()
                        // Maschinen-Endpunkte: beliebiger gueltiger Service-Token
                        .requestMatchers(HttpMethod.POST,
                                "/v1/vision/recognitions", "/v1/vision/heartbeat",
                                "/v1/blink/motion", "/v1/blink/ring").hasAuthority(SERVICE_AUTHORITY)
                        .requestMatchers(HttpMethod.GET, "/v1/vision/embeddings").hasAuthority(SERVICE_AUTHORITY)
                        .requestMatchers("/v1/tablet-presence/**").hasAuthority(SERVICE_AUTHORITY)
                        // Bluetooth-Thermometer: Sammelmeldung des Wandtablets (Muster tablet-presence)
                        .requestMatchers(HttpMethod.POST, "/v1/ble-sensors/readings").hasAuthority(SERVICE_AUTHORITY)
                        // Remote MCP endpoint for voice assistants (Grok in the car): service token only
                        .requestMatchers("/v1/mcp").hasAuthority(SERVICE_AUTHORITY)
                        // Admin-Bereiche (inkl. bestehender /v1/admin/*-Polling-Controller)
                        // /v1/tractive/home-settings MUSS vor der generischen GET-Regel weiter
                        // unten stehen, sonst duerfte das Kiosk-Tablet die Home-Definition lesen.
                        // Faellige Schnellzugriffe fuer das Wandtablet: MUSS vor dem ADMIN-Matcher
                        // auf /v1/mode-quick-access/** stehen, sonst waere der Knopf am Tablet tot.
                        .requestMatchers(HttpMethod.GET, "/v1/mode-quick-access/due").hasRole("KIOSK")
                        // Hausverstand-Kachel am Wandtablet: nur die Zusammenfassung. MUSS vor dem
                        // ADMIN-Matcher auf /v1/agent/** stehen, sonst waere die Kachel dort tot.
                        .requestMatchers(HttpMethod.GET, "/v1/agent/summary").hasRole("KIOSK")
                        .requestMatchers("/v1/flows/**", "/v1/admin/**", "/v1/vision/**",
                                "/v1/alexa/auth/**", "/v1/tractive/login", "/v1/tractive/logout",
                                "/v1/tractive/home-settings", "/v1/presence/settings",
                                // Gasfaktor: liegt unter /v1/utility-prices/**, dessen GET weiter unten
                                // KIOSK ist — muss deshalb hier vor dieser Regel stehen.
                                "/v1/utility-prices/settings",
                                // Zeitfenster der Schnellzugriffe: auch LESEN ist ADMIN.
                                // Das Wandtablet braucht die Konfiguration nie, es bekommt die
                                // faelligen Helfer fertig ueber GET /v1/mode-quick-access/due,
                                // das direkt davor als KIOSK freigegeben ist. Die Position vor
                                // der generischen GET-Regel weiter unten ist deshalb tragend.
                                // Beide Formen, damit auch der Pfad ohne Unterpfad sicher trifft.
                                "/v1/mode-quick-access", "/v1/mode-quick-access/**",
                                // Ladesaeulen: Zuhause/Radius/Mindestleistung nur ADMIN, auch lesen -
                                // methodenlos, VOR der generischen GET-Regel (Muster tractive/home-settings).
                                "/v1/charging/settings",
                                // Hausverstand: Notizen enthalten Gewohnheiten des Haushalts, daher ist auch
                                // LESEN ADMIN. Methodenlos und beide Formen, VOR der generischen GET-Regel;
                                // nur /summary ist davor fuer KIOSK freigegeben.
                                // Bluetooth-Thermometer: die Liste traegt MACs fremder Geraete in Funkreichweite,
                                // auch LESEN ist ADMIN. Methodenlos, beide Formen, VOR der generischen GET-Regel.
                                "/v1/ble-sensors", "/v1/ble-sensors/**",
                                // Dirigera-Hub: Verbindungsdaten und Kopplung, auch LESEN ist ADMIN.
                                "/v1/dirigera", "/v1/dirigera/**",
                                "/v1/agent", "/v1/agent/**",
                                // Systemprotokoll: Fehlertexte und Flow-Details sind Admin-Daten, auch LESEN.
                                // Methodenlos, VOR der generischen GET-Regel.
                                "/v1/admin/system-log", "/v1/admin/system-log/**",
                                // Supermarkt-Angebote: Einstellungen, Maerkte, Quellenstatus, Laeufe - auch LESEN ADMIN.
                                "/v1/admin/groceries", "/v1/admin/groceries/**",
                                // Tesla: Tessie-Token und Fahrzeugwahl, auch LESEN ADMIN. Die Kachel liest
                                // /v1/tesla/vehicle ueber die generische GET-Regel (KIOSK).
                                "/v1/tesla/settings", "/v1/tesla/settings/**").hasRole("ADMIN")
                        // Kategorien: lesen darf jeder Angemeldete ueber die generische
                        // GET-Regel weiter unten, aendern nur ADMIN. Die Regeln muessen
                        // methodenspezifisch sein — ein methodenloser Matcher wuerde das
                        // Lesen fuer das Wandtablet mitsperren.
                        .requestMatchers(HttpMethod.POST, "/v1/calendar/categories").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/v1/calendar/categories/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/calendar/categories/*").hasRole("ADMIN")
                        // Netzwerkgeraete pflegen ist ADMIN, lesen darf jeder Angemeldete ueber die
                        // generische GET-Regel weiter unten. Methodenspezifisch aus demselben Grund
                        // wie bei den Kalender-Kategorien: das Wandtablet soll weiter lesen duerfen.
                        .requestMatchers(HttpMethod.POST, "/v1/network/devices").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/v1/network/devices/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/network/devices/*").hasRole("ADMIN")
                        // Anwesenheits-Geraete pflegen ist ADMIN. Anders als bei den
                        // Netzwerk-Geraeten (dort liest die Wandtablet-Netzwerkansicht die Liste)
                        // ist hier auch das LESEN ADMIN: keine Tablet-Ansicht braucht die
                        // Geraeteliste (die Dashboard-Kachel spricht nur GET /status), und die
                        // Zeilen tragen die privaten Handy-IPs der Haushaltsmitglieder — die
                        // Matcher-Reihenfolge (vor der generischen GET-Regel) ist hier deshalb
                        // tragend, nicht nur Stil.
                        .requestMatchers(HttpMethod.GET, "/v1/presence/devices").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/v1/presence/devices").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/v1/presence/devices/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/presence/devices/*").hasRole("ADMIN")
                        // Zigbee-Geraeteverwaltung (Anlernen, Umbenennen, Interview, Entfernen) ist
                        // ADMIN. Methodenspezifisch, weil GET /v1/zigbee/devices/*/measurements unter
                        // demselben Praefix liegt und KIOSK bleiben muss (Muster Kalender-Kategorien).
                        .requestMatchers(HttpMethod.POST, "/v1/zigbee/bridge/permit-join").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/zigbee/bridge/permit-join").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/v1/zigbee/devices/*/name").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/v1/zigbee/devices/*/interview",
                                "/v1/zigbee/devices/*/configure").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/zigbee/devices/*",
                                "/v1/zigbee/devices/local/*").hasRole("ADMIN")
                        // Flow-Namen sind Admin-Daten wie /v1/flows/**
                        .requestMatchers(HttpMethod.GET, "/v1/zigbee/flow-references").hasRole("ADMIN")
                        // Manueller Abruf lebt bewusst NICHT in der KIOSK-POST-Whitelist weiter
                        // unten (anders als /v1/tractive/pets/refresh oder /v1/network/speedtest):
                        // er sitzt nur auf der Admin-Seite und kann als sequentielle Probe aller
                        // aktiven Geraete mehrere Sekunden des Request-Threads belegen.
                        .requestMatchers(HttpMethod.POST, "/v1/presence/refresh").hasRole("ADMIN")
                        // Hell/Dunkel des Dashboards gilt global fuer alle Geraete. Lesen bleibt
                        // ueber die generische GET-Regel KIOSK (das Wandtablet muss es wissen),
                        // Umstellen nur im Admin-Menue - ohne diese Zeile waere es MEMBER.
                        .requestMatchers(HttpMethod.PUT, "/v1/appearance").hasRole("ADMIN")
                        // Geraeteplaetze im Grundriss des Digitalen Zwillings: Lesen KIOSK (generische
                        // GET-Regel), Setzen und Entfernen nur ADMIN.
                        .requestMatchers(HttpMethod.PUT, "/v1/house/device-positions/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/house/device-positions/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/v1/house/openings").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/v1/house/openings/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/v1/house/openings/*").hasRole("ADMIN")
                        // Hub-Pflege der Heizung (Hub-IP setzen, Thermostat umbenennen, Raumfuehler
                        // zuordnen) ist ADMIN.
                        // Methodenspezifisch und VOR der KIOSK-Whitelist weiter unten: lesen und
                        // bedienen (target/mode/bulk) soll das Wandtablet weiter koennen. "/hub"
                        // steht ausdruecklich vor "/*": ein literales Segment darf nie als {id}
                        // einer weniger strengen Regel durchrutschen.
                        .requestMatchers(HttpMethod.PUT, "/v1/thermostats/hub", "/v1/thermostats/*",
                                "/v1/thermostats/*/room-sensor", "/v1/thermostats/*/group")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/v1/utility-prices/**").hasRole("KIOSK")
                        .requestMatchers("/v1/utility-prices/**").hasRole("ADMIN")
                        // Finanzdaten sind privat — nicht fuers Kiosk-Tablet
                        .requestMatchers("/v1/finance/**").hasRole("MEMBER")
                        // Supermarkt-Angebote: nur die Zusammenfassung fuer die Hub-Karte ist KIOSK; Produkte,
                        // Schnaeppchen und Urteile sind MEMBER, auch LESEN. Methodenlos, VOR der generischen
                        // GET-Regel; /summary steht ausdruecklich davor.
                        .requestMatchers(HttpMethod.GET, "/v1/groceries/summary").hasRole("KIOSK")
                        .requestMatchers("/v1/groceries", "/v1/groceries/**").hasRole("MEMBER")
                        // KIOSK-Whitelist: Dashboard lesen + Schalter/Modi/Nuki
                        // (LOCK-only fuer KIOSK erzwingt der NukiController)
                        // /v1/tractive/pets/refresh schaltet nichts, es zieht nur Daten —
                        // ohne KIOSK waere der Aktualisieren-Knopf auf dem Wandtablet tot.
                        // /v1/network/speedtest ebenso: zieht nur Daten, schaltet nichts —
                        // sonst waere der Speedtest-Knopf auf dem Wandtablet tot.
                        // /v1/blink/cameras/*/snapshot zieht nur ein Standbild.
                        // Scharf/Unscharf ist seit der Revision 2026-08-27 ebenfalls
                        // KIOSK (Nutzerentscheidung, Spec blink-bewegung-und-tablet-
                        // schalten): der Schutz gegen Versehen ist der Bestaetigungs-
                        // dialog der Tablet-Ansicht, nicht mehr der Server.
                        // /v1/pet-supplies/*/purchases und /*/corrections: der Erfassungs-
                        // Dialog der Vorrats-Kachel laeuft auf dem Wandtablet; ohne KIOSK
                        // oeffnet er sich dort, das Speichern liefert aber 403. Der Ziel-
                        // bestand (PUT /target) bleibt bewusst MEMBER.
                        .requestMatchers(HttpMethod.POST, "/v1/switches/*/toggle",
                                "/v1/modes/*/toggle", "/v1/nuki/locks/*/actions",
                                "/v1/auth/password", "/v1/tractive/pets/refresh",
                                "/v1/system/reboot", "/v1/network/speedtest",
                                // Lifts/restores the night rest of the wall tablet's own display
                                "/v1/tablet-night/pause", "/v1/tablet-night/resume",
                                "/v1/blink/cameras/*/snapshot",
                                "/v1/blink/cameras/*/arm", "/v1/blink/cameras/*/disarm",
                                "/v1/blink/system/*/arm", "/v1/blink/system/*/disarm",
                                "/v1/pet-supplies/*/purchases", "/v1/pet-supplies/*/corrections",
                                // Ladesaeulen-Refresh zieht nur Daten - sonst waere der Knopf am Tablet tot.
                                "/v1/charging/refresh",
                                // Fragen am Wandtablet (Spec Waeschetrocknung): aufgehaengt/trocken/abgenommen.
                                "/v1/laundry/answers/*", "/v1/laundry/removed",
                                // Hub card "Trommelreinigung fällig" on the wall tablet: tap = done
                                "/v1/washer/drum-cleaned",
                                // Sammelaktion der Heizung; der Schutz ist der Bestaetigungsdialog
                                // der Tablet-Ansicht, keine serverseitige Sperre (Spec Heizungssteuerung).
                                "/v1/thermostats/bulk")
                        .hasRole("KIOSK")
                        // Solltemperatur und Modus je Thermostat: das Wandtablet ist der Nutzen.
                        .requestMatchers(HttpMethod.PUT, "/v1/thermostats/*/target", "/v1/thermostats/*/mode")
                        .hasRole("KIOSK")
                        // Lichtzustand am Wandtablet (Nutzerentscheidung 2026-11-05, Digitaler Zwilling):
                        // jeder vor dem Tablet darf dimmen wie schalten. Der Endpunkt nimmt von KIOSK
                        // Helligkeit, Farbe UND Farbtemperatur an - dass die Hausansicht nur Helligkeit
                        // anbietet, ist eine reine UI-Grenze. Nur /light; /address und das Aendern eines
                        // Geraets bleiben MEMBER.
                        .requestMatchers(HttpMethod.PUT, "/devices/*/light").hasRole("KIOSK")
                        // Ladesaeulen-Favoriten per Stern am Wandtablet (Nutzerentscheidung 2026-11-02):
                        // jeder vor dem Tablet darf sie aendern, die Historie bleibt beim Entfernen erhalten.
                        .requestMatchers(HttpMethod.PUT, "/v1/charging/favorites/*").hasRole("KIOSK")
                        .requestMatchers(HttpMethod.DELETE, "/v1/charging/favorites/*").hasRole("KIOSK")
                        // "Benachrichtigen, wenn frei" am Wandtablet (Spec 2026-11-23): nur ein Push-Auftrag.
                        .requestMatchers(HttpMethod.PUT, "/v1/charging/watches/*/*").hasRole("KIOSK")
                        .requestMatchers(HttpMethod.DELETE, "/v1/charging/watches/*/*").hasRole("KIOSK")
                        .requestMatchers(HttpMethod.GET, "/v1/**", "/energy/**", "/devices/**",
                                "/kasa/**", "/tapo/**", "/meross/**", "/shelly/**").hasRole("KIOSK")
                        // Alles Uebrige (Geraete schalten, Kalender/Zaehler pflegen, Ansagen ...)
                        .anyRequest().hasRole("MEMBER"));
        return http.build();
    }

    private void writeError(HttpServletResponse response, HttpStatus status,
                            String error, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(error)
                .message(message)
                .build());
    }
}
