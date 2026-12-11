package CasaCulturaAPI.feature.pagos.dto;

import CasaCulturaAPI.shared.entity.TipoPago;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
public record PaymentConfirmationEmailData(
        Long pagoId,
        String recipientEmail,
        String recipientName,
        String matricula,
        String tallerNombre,
        TipoPago tipoPago,
        String periodo,
        Double monto,
        LocalDate fechaPago,
        LocalDateTime fechaHoraRegistro,
        String referencia,
        String metodoPago
) {
}
