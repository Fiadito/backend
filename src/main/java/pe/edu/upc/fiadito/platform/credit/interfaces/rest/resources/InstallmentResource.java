package pe.edu.upc.fiadito.platform.credit.interfaces.rest.resources;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cuota de una venta. estado: PENDIENTE, PAGADA, EN_MORA o GRACIA; gracia = true en las quincenas de gracia total;
 * diasAtraso: días desde el vencimiento si está vencida y sin pagar (0 en otro caso).
 */
public record InstallmentResource(Long id, Long idVenta, Long idSocio, Integer numero, Integer nCuotas, LocalDate fechaVencimiento,
                                  BigDecimal saldoInicial, BigDecimal interes, BigDecimal amortizacion, BigDecimal montoCuota,
                                  BigDecimal saldoFinal, String estado, boolean gracia, Integer diasAtraso) {
}
