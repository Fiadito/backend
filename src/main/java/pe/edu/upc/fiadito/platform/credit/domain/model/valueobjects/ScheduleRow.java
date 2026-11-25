package pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Fila del plan de pagos: n_cuota, fecha_vencimiento, saldo_inicial, interés, amortización, cuota y saldo_final.
 * grace = true en las quincenas de gracia total (cuota 0, el interés se suma al saldo).
 */
public record ScheduleRow(int number, LocalDate dueDate, BigDecimal openingBalance, BigDecimal interest, BigDecimal amortization,
                          BigDecimal amount, BigDecimal closingBalance, boolean grace) {
}
