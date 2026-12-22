package com.household.manager.controller;

import com.household.manager.blink.BlinkCameraService;
import com.household.manager.blink.BlinkMotionService;
import com.household.manager.blink.BlinkSidecarClient.SidecarClip;
import com.household.manager.blink.DoorbellService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * REST-API des Blink-Kamera-Dashboards. Medien (Standbilder, Clips) werden vom
 * Sidecar durchgestreamt — das Frontend spricht nie direkt mit ihm.
 * Rollen (SecurityConfig): Lesen, Schnappschuss und — seit der Revision
 * 2026-08-27 — auch Scharf/Unscharf sind KIOSK; der Schutz gegen ein
 * versehentliches Unscharfschalten ist der Bestaetigungsdialog der
 * Tablet-Ansicht, nicht mehr der Server. {@code POST /motion} und {@code POST /ring} sind
 * dagegen reine Maschinen-Endpunkte (SERVICE-Authority, Sidecar-Token).
 */
@RestController
@RequestMapping("/v1/blink")
@RequiredArgsConstructor
@Slf4j
public class BlinkController {

    private final BlinkCameraService cameraService;
    private final BlinkMotionService motionService;
    private final DoorbellService doorbellService;

    @GetMapping("/cameras")
    public List<BlinkCameraService.CameraResponse> getCameras() {
        return cameraService.listCameras();
    }

    /** Maschinen-Endpunkt: Bewegungsmeldungen des Sidecars (SERVICE-Authority). */
    @PostMapping("/motion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reportMotion(@RequestBody List<BlinkMotionService.MotionReport> motions) {
        motionService.processMotions(motions);
    }

    /** Machine endpoint: a doorbell press reported by the sidecar (SERVICE authority). */
    @PostMapping("/ring")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reportRing(@RequestBody DoorbellService.RingReport ring) {
        doorbellService.processRing(ring);
    }

    /** Polled by the wall tablet; answers from memory. */
    @GetMapping("/ring")
    public DoorbellService.RingResponse currentRing() {
        return doorbellService.currentRing();
    }

    /**
     * Live video of a camera. Copied on the request thread instead of a StreamingResponseBody,
     * whose async timeout would cut the video off after 30 s.
     */
    @GetMapping("/cameras/{cameraId}/live")
    public void live(@PathVariable String cameraId, HttpServletResponse response) {
        try (InputStream video = cameraService.live(cameraId)) {
            response.setContentType("video/mp4");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            // nginx would otherwise hold the video back until its buffers are full.
            response.setHeader("X-Accel-Buffering", "no");
            OutputStream out = response.getOutputStream();
            byte[] buffer = new byte[16 * 1024];
            for (int read = video.read(buffer); read >= 0; read = video.read(buffer)) {
                out.write(buffer, 0, read);
                out.flush();
            }
        } catch (IOException ex) {
            log.debug("Live video of camera {} ended: {}", cameraId, ex.getMessage());
        }
    }

    @PostMapping("/cameras/{cameraId}/arm")
    public void armCamera(@PathVariable String cameraId) {
        cameraService.setCameraArmed(cameraId, true);
    }

    @PostMapping("/cameras/{cameraId}/disarm")
    public void disarmCamera(@PathVariable String cameraId) {
        cameraService.setCameraArmed(cameraId, false);
    }

    @PostMapping("/system/{syncName}/arm")
    public void armSystem(@PathVariable String syncName) {
        cameraService.setSystemArmed(syncName, true);
    }

    @PostMapping("/system/{syncName}/disarm")
    public void disarmSystem(@PathVariable String syncName) {
        cameraService.setSystemArmed(syncName, false);
    }

    @PostMapping(value = "/cameras/{cameraId}/snapshot", produces = MediaType.IMAGE_JPEG_VALUE)
    public byte[] snapshot(@PathVariable String cameraId) {
        return cameraService.snapshot(cameraId);
    }

    @GetMapping(value = "/cameras/{cameraId}/thumbnail", produces = MediaType.IMAGE_JPEG_VALUE)
    public byte[] thumbnail(@PathVariable String cameraId) {
        return cameraService.thumbnail(cameraId);
    }

    @GetMapping("/cameras/{cameraId}/clips")
    public List<SidecarClip> clips(@PathVariable String cameraId) {
        return cameraService.listClips(cameraId);
    }

    /**
     * Rueckgabetyp Resource, nicht byte[]: Spring beantwortet damit auch
     * HTTP-Range-Anfragen — Safari (iPhone-PWA) spielt ein <video> sonst nicht ab.
     * Real gelernter Punkt, kein Stilwunsch.
     */
    @GetMapping("/cameras/{cameraId}/clips/{clipId}")
    public ResponseEntity<Resource> clip(@PathVariable String cameraId, @PathVariable String clipId) {
        byte[] data = cameraService.clip(cameraId, clipId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("video/mp4"))
                .body(new ByteArrayResource(data));
    }
}
