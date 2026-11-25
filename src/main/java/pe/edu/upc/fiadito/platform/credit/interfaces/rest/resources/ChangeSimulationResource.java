package pe.edu.upc.fiadito.platform.credit.interfaces.rest.resources;

import pe.edu.upc.fiadito.platform.credit.domain.model.aggregates.CreditSale;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.CreditPolicy;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.DebtStatus;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.LatePreview;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.SaleChangeSimulation;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.EffectiveRate;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.Rounding;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Resultado de POST /ventas/{id}/simulacion: la venta actual, cómo quedaría con los cambios (plan completo) y, si se envía una
 * fecha de pago, los días de atraso y la mora de cada cuota a esa fecha con la tasa moratoria indicada.
 *
 * @param cambioCompleto  true si aún no hay pagos (todo se puede cambiar); false si ya hay cuotas pagadas
 * @param cuotasPagadas   cuántas cuotas ya se pagaron (no cambian)
 * @param errorTasaMora   error de la tasa moratoria de la simulación (TEA equivalente mínima 40 %), o null
 */
public record ChangeSimulationResource(List<String> errores, boolean cambioCompleto, long cuotasPagadas, Actual actual,
                                       SimulationResource nuevo, List<Row> cronograma, LocalDate fechaPagoSimulada,
                                       String periodoTasaMora, BigDecimal valorTasaMora, BigDecimal tasaMoraDiaria,
                                       String errorTasaMora, BigDecimal moraTotal, BigDecimal exigibleALaFecha) {

    public record Actual(BigDecimal monto, String modalidad, Integer nCuotas, Integer nGracia, String periodoTasa, BigDecimal valorTasa,
                         BigDecimal cuota, BigDecimal interesTotal, BigDecimal totalAPagar) {
    }

    /** Fila del plan simulado con su estado y la mora a la fecha simulada. */
    public record Row(Integer numero, LocalDate fechaVencimiento, BigDecimal saldoInicial, BigDecimal interes, BigDecimal amortizacion,
                      BigDecimal montoCuota, BigDecimal saldoFinal, boolean gracia, boolean pagada, String estado, Integer diasAtraso,
                      BigDecimal mora, BigDecimal totalConMora) {
    }

    public static ChangeSimulationResource from(CreditSale sale, SaleChangeSimulation change, LocalDate today, LocalDate simulatedDate,
                                                EffectiveRate lateRate) {
        var date = simulatedDate == null ? today : simulatedDate;
        var lateError = CreditPolicy.lateRateError(lateRate);
        var rate = lateError == null ? lateRate : null;
        var paidNumbers = sale.getInstallments().stream().filter(i -> i.isPaid()).map(i -> i.getNumber()).toList();
        var plan = change.plan();
        var rows = new ArrayList<Row>();
        var zero = Rounding.money(BigDecimal.ZERO);
        var lateTotal = zero;
        var due = zero;
        if (plan.isValid()) {
            if (plan.schedule().isEmpty() && plan.installmentAmount() != null) {
                // Pago único: una sola obligación por el total en la fecha de pago
                var p = LatePreview.of(plan.totalToPay(), plan.paymentDate(), date, rate);
                var overdue = plan.paymentDate().isBefore(date);
                rows.add(new Row(1, plan.paymentDate(), plan.amount(), plan.interestTotal(), plan.amount(), plan.totalToPay(), zero, false, false,
                        overdue ? DebtStatus.EN_MORA.name() : DebtStatus.PENDIENTE.name(), p.lateDays(), p.lateInterest(), p.total()));
                lateTotal = p.lateInterest();
                if (!plan.paymentDate().isAfter(date)) due = p.total();
            }
            for (var r : plan.schedule()) {
                boolean paid = !change.fullRebuild() && paidNumbers.contains(r.number());
                if (paid || r.grace()) {
                    rows.add(new Row(r.number(), r.dueDate(), r.openingBalance(), r.interest(), r.amortization(), r.amount(), r.closingBalance(),
                            r.grace(), paid, paid ? DebtStatus.PAGADA.name() : DebtStatus.GRACIA.name(), 0, zero, r.amount()));
                    continue;
                }
                var p = LatePreview.of(r.amount(), r.dueDate(), date, rate);
                var overdue = r.dueDate().isBefore(date);
                rows.add(new Row(r.number(), r.dueDate(), r.openingBalance(), r.interest(), r.amortization(), r.amount(), r.closingBalance(),
                        false, false, overdue ? DebtStatus.EN_MORA.name() : DebtStatus.PENDIENTE.name(), p.lateDays(), p.lateInterest(), p.total()));
                lateTotal = lateTotal.add(p.lateInterest());
                if (!r.dueDate().isAfter(date)) due = due.add(p.total());
            }
        }
        var actual = new Actual(sale.getAmount(), sale.getPaymentMode().name(), sale.getInstallmentCount(), sale.grace(),
                sale.getRatePeriod().name(), sale.getRateValue(), sale.getInstallmentAmount(), sale.getInterestTotal(), sale.getTotalToPay());
        return new ChangeSimulationResource(change.errors(), change.fullRebuild(), paidNumbers.size(), actual, SimulationResource.from(plan),
                rows, date, lateRate.period().name(), lateRate.value(), rate == null ? null : rate.toDaily(), lateError,
                Rounding.money(lateTotal), Rounding.money(due));
    }
}
