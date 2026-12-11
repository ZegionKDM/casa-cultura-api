package CasaCulturaAPI.feature.ai.controller;

import CasaCulturaAPI.feature.ai.dto.AiChatRequest;
import CasaCulturaAPI.feature.ai.dto.AiChatResponse;
import CasaCulturaAPI.feature.ai.dto.AiExportSummaryRequest;
import CasaCulturaAPI.feature.ai.service.AiAssistantService;
import CasaCulturaAPI.shared.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiAssistantController {

    private final AiAssistantService aiAssistantService;

    @GetMapping("/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> status() {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Estado del Asistente de IA obtenido correctamente.",
                aiAssistantService.getStatus()
        ));
    }

    @PostMapping("/chat")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<AiChatResponse>> chat(@Valid @RequestBody AiChatRequest request) {
        AiChatResponse response = aiAssistantService.chat(request);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Respuesta generada correctamente.",
                response
        ));
    }

    @DeleteMapping("/memory")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> clearMemory() {
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                "Memoria conversacional limpiada correctamente.",
                aiAssistantService.clearCurrentUserMemory()
        ));
    }

    @PostMapping("/export-summary")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')")
    public ResponseEntity<byte[]> exportSummary(@Valid @RequestBody AiExportSummaryRequest request) {
        byte[] pdfBytes = aiAssistantService.exportSummaryPdf(request);
        String filename = "resumen-casa-cultura-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".pdf";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setContentLength(pdfBytes.length);

        return ResponseEntity.ok()
                .headers(headers)
                .body(pdfBytes);
    }
}
