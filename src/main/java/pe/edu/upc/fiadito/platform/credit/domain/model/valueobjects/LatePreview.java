package pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects;

import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.EffectiveRate;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.Rounding;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Mora simulada de una cuota si se pagara en una fecha dada (solo para ver; la mora real se cobra en Registrar pago).
 * dm = Fpago − Fvencimiento; TED = (1 + TEP_mor)^(1/N) − 1; Imor = D × ((1 + TED)^dm − 1).
 */
public record LatePreview(int lateDays, BigDecimal lateInterest, BigDecimal total) {

    public static LatePreview of(BigDecimal amount, LocalDate dueDate, LocalDate paymentDate, EffectiveRate lateRate) {
        var d = Rounding.money(amount);
        int days = (int) Math.max(0, ChronoUnit.DAYS.between(dueDate, paymentDate));
        if (days == 0 || lateRate == null || d.signum() == 0) return new LatePreview(days, Rounding.money(BigDecimal.ZERO), d);
        var factor = BigDecimal.ONE.add(lateRate.toDaily()).pow(days, MathContext.DECIMAL128).subtract(BigDecimal.ONE);
        var late = Rounding.money(d.multiply(factor));
        return new LatePreview(days, late, Rounding.money(d.add(late)));
    }
}
