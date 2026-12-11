package CasaCulturaAPI.feature.realtime.service;

import CasaCulturaAPI.feature.realtime.dto.RealtimeEvent;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

@Slf4j
@Service
public class RealtimeEventService {

    private final CopyOnWriteArrayList<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<Consumer<RealtimeEvent>> listeners = new CopyOnWriteArrayList<>();
    private final AtomicLong eventSequence = new AtomicLong(0);
    private final long sseTimeoutMs;
    private final ScheduledExecutorService heartbeatScheduler;

    public RealtimeEventService(
            @Value("${app.realtime.sse-timeout-ms:1800000}") long sseTimeoutMs,
            @Value("${app.realtime.heartbeat-seconds:25}") long heartbeatSeconds) {
        this.sseTimeoutMs = sseTimeoutMs;
        this.heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "sigec-sse-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        if (heartbeatSeconds > 0) {
            this.heartbeatScheduler.scheduleAtFixedRate(
                    this::sendHeartbeat,
                    heartbeatSeconds,
                    heartbeatSeconds,
                    TimeUnit.SECONDS
            );
        }
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(sseTimeoutMs);
        emitters.add(emitter);

        Runnable cleanup = () -> emitters.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // El emitter ya pudo haber sido completado
            }
        });
        emitter.onError(ex -> emitters.remove(emitter));

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of(
                            "status", "CONNECTED",
                            "timestamp", Instant.now().toString()
                    ), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            emitters.remove(emitter);
            log.debug("No se pudo enviar evento inicial SSE: {}", ex.getMessage());
        }

        return emitter;
    }

    public void publish(String modulo, String accion, String actor) {
        if (modulo == null || modulo.isBlank()) {
            return;
        }
        publish(RealtimeEvent.of(modulo, accion != null ? accion : "UPDATED", actor));
    }

    public void publish(RealtimeEvent event) {
        if (event == null) {
            return;
        }

        for (Consumer<RealtimeEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception ex) {
                log.debug("Error en listener interno de eventos en tiempo real: {}", ex.getMessage());
            }
        }

        if (emitters.isEmpty()) {
            return;
        }

        String eventId = String.valueOf(eventSequence.incrementAndGet());
        List<SseEmitter> deadEmitters = new CopyOnWriteArrayList<>();

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .id(eventId)
                        .name("mutation")
                        .data(event, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                deadEmitters.add(emitter);
            }
        }

        if (!deadEmitters.isEmpty()) {
            emitters.removeAll(deadEmitters);
        }
    }

    public void sendHeartbeat() {
        if (emitters.isEmpty()) {
            return;
        }
        List<SseEmitter> deadEmitters = new CopyOnWriteArrayList<>();
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().comment("heartbeat"));
            } catch (IOException | IllegalStateException ex) {
                deadEmitters.add(emitter);
            }
        }
        if (!deadEmitters.isEmpty()) {
            emitters.removeAll(deadEmitters);
        }
    }

    public Runnable registerListener(Consumer<RealtimeEvent> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public int getActiveConnectionsCount() {
        return emitters.size();
    }

    @PreDestroy
    public void shutdown() {
        heartbeatScheduler.shutdownNow();
        for (SseEmitter emitter : emitters) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // Ignorar en apagado
            }
        }
        emitters.clear();
        listeners.clear();
    }
}
