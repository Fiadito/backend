package pe.edu.upc.fiadito.platform.credit.infrastructure.persistence.jpa;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Corrige una sola vez los planes guardados antes de que la cuota fuera constante: en esos planes la última cuota
 * pendiente absorbía el redondeo (p. ej. 116.88 en vez de 116.86). Aquí la última cuota toma el mismo monto que la
 * cuota anterior, amortiza todo su saldo inicial y el redondeo pasa al interés (I = C − SI), igual que el cálculo actual.
 * Es idempotente: si la última cuota ya es igual a la anterior, no hace nada. No toca cuotas pagadas ni de gracia.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LastInstallmentRoundingFixer {

    /** Diferencia máxima que se considera redondeo (céntimos), para no tocar planes con otras diferencias. */
    private static final BigDecimal MAX_ROUNDING = new BigDecimal("0.10");

    private final JdbcTemplate jdbc;

    @Order(10)
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public int fix() {
        List<Long> saleIds = jdbc.queryForList("SELECT DISTINCT id_venta FROM cuota", Long.class);
        int fixed = 0;
        for (Long saleId : saleIds) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id_cuota, saldo_inicial, interes, monto_cuota, estado FROM cuota WHERE id_venta = ? ORDER BY numero DESC",
                    saleId);
            if (rows.size() < 2) continue;
            var last = rows.get(0);
            var previous = rows.get(1);
            if ("PAGADA".equals(last.get("estado")) || "GRACIA".equals(previous.get("estado"))) continue;
            var lastAmount = (BigDecimal) last.get("monto_cuota");
            var fixedAmount = (BigDecimal) previous.get("monto_cuota");
            if (lastAmount.compareTo(fixedAmount) == 0) continue;
            if (lastAmount.subtract(fixedAmount).abs().compareTo(MAX_ROUNDING) > 0) continue;
            var opening = (BigDecimal) last.get("saldo_inicial");
            var newInterest = fixedAmount.subtract(opening);
            if (newInterest.signum() < 0) continue;
            var interestDelta = newInterest.subtract((BigDecimal) last.get("interes"));
            var amountDelta = fixedAmount.subtract(lastAmount);
            jdbc.update("UPDATE cuota SET monto_cuota = ?, interes = ?, amortizacion = saldo_inicial, saldo_final = 0 WHERE id_cuota = ?",
                    fixedAmount, newInterest, last.get("id_cuota"));
            jdbc.update("UPDATE venta SET interes_total = interes_total + ?, total_a_pagar = total_a_pagar + ? WHERE id_venta = ?",
                    interestDelta, amountDelta, saleId);
            fixed++;
        }
        if (fixed > 0) log.info("Cuota constante: se corrigió la última cuota de {} venta(s) guardadas con el cálculo anterior.", fixed);
        return fixed;
    }
}
