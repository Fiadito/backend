package pe.edu.upc.fiadito.platform.credit.interfaces.rest.resources;

import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.PaymentMode;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.SaleRequest;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.EffectiveRate;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.RatePeriod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Cambios a simular o aplicar en una venta registrada (los campos que no se envían se mantienen).
 * idProducto y cantidad definen el capital. fechaPagoSimulada, periodoTasaMora y valorTasaMora solo sirven para ver la mora
 * que tendría cada cuota si se pagara en esa fecha (no se guardan: la tasa moratoria real se coloca en Registrar pago).
 */
public record SaleChangeResource(Long idProducto, Integer cantidad, LocalDateTime fechaHoraCompra, PaymentMode modalidad,
                                 Integer nCuotas, Integer nGracia, RatePeriod periodoTasa, BigDecimal valorTasa,
                                 LocalDate fechaPagoSimulada, RatePeriod periodoTasaMora, BigDecimal valorTasaMora) {
    public SaleRequest toRequest() {
        return new SaleRequest(null, idProducto, cantidad, fechaHoraCompra, modalidad, nCuotas, periodoTasa, valorTasa, nGracia);
    }

    /** Tasa moratoria de la simulación (TEA 60 % si no se envía). */
    public EffectiveRate lateRate() {
        if (valorTasaMora == null) return new EffectiveRate(RatePeriod.TEA, new BigDecimal("0.60"));
        return new EffectiveRate(periodoTasaMora == null ? RatePeriod.TEA : periodoTasaMora, valorTasaMora);
    }
}
