package com.household.manager.tesla;

import com.household.manager.tesla.climate.TeslaClimateCommand;
import com.household.manager.tesla.dto.TeslaCommandRequest;
import com.household.manager.tesla.dto.TeslaNavigationRequest;
import com.household.manager.tesla.navigation.TeslaNavigationService;
import com.household.manager.tesla.dto.TeslaStatusResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * Dashboard-Kachel: Lesen KIOSK über die generische GET-Regel, Befehle MEMBER
 * ({@code anyRequest}; das Wandtablet-Konto ist MEMBER).
 */
@RestController
@RequestMapping("/v1/tesla/vehicle")
@RequiredArgsConstructor
public class TeslaController {

    private final TeslaVehicleService vehicleService;
    private final TeslaVehicleImageService imageService;
    private final TeslaNavigationService navigationService;

    /** Letzter Stand aus dem Speicher, fragt Tessie nicht. */
    @GetMapping
    public TeslaStatusResponse status() {
        return withImage(vehicleService.status());
    }

    /**
     * Fahrzeugbild (eigene Adresse oder Teslas Konfigurator), vom Backend geladen und
     * zwischengespeichert. 404 ohne Adresse, 502 wenn die Adresse kein Bild liefert —
     * die Kachel zeigt dann die Zeichnung. {@code view=side} liefert die Seitenansicht
     * (immer aus dem Konfigurator) für die Türen-und-Fenster-Karte.
     */
    @GetMapping("/image")
    public ResponseEntity<byte[]> image(@RequestParam(name = "view", required = false) String view) {
        TeslaCompositorImage.View imageView = "side".equalsIgnoreCase(view)
                ? TeslaCompositorImage.View.SIDE
                : TeslaCompositorImage.View.THREE_QUARTER;
        return imageService.image(imageView)
                .map(img -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(img.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)))
                        .body(img.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/commands")
    public TeslaStatusResponse command(@Valid @RequestBody TeslaCommandRequest request) {
        return withImage(vehicleService.execute(request.command(), request.value()));
    }

    /** Wakes the sleeping car (billed wake with the Fleet API) and returns the fresh state. */
    @PostMapping("/wake")
    public TeslaStatusResponse wake() {
        return withImage(vehicleService.wakeUp());
    }

    /** One climate setting (Fleet API only); 400 when incomplete or out of range. */
    @PostMapping("/climate")
    public TeslaStatusResponse climate(@Valid @RequestBody TeslaClimateCommand command) {
        return withImage(vehicleService.executeClimate(command));
    }

    /** Sends a destination (address, saved place or coordinates) to the car's navigation; 400 when invalid. */
    @PostMapping("/navigation")
    public TeslaStatusResponse navigate(@RequestBody TeslaNavigationRequest request) {
        return withImage(navigationService.send(request.address(), request.placeId(),
                request.latitude(), request.longitude(), request.name()));
    }

    private TeslaStatusResponse withImage(TeslaStatusResponse status) {
        return status != null && status.configured()
                ? status.withImageVersions(imageService.version(),
                        imageService.version(TeslaCompositorImage.View.SIDE))
                : status;
    }
}
