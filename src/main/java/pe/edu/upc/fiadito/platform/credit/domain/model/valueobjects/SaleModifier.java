package pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects;

import pe.edu.upc.fiadito.platform.catalog.domain.model.aggregates.Product;
import pe.edu.upc.fiadito.platform.credit.domain.model.aggregates.CreditSale;
import pe.edu.upc.fiadito.platform.credit.domain.model.entities.Installment;
import pe.edu.upc.fiadito.platform.membership.domain.model.aggregates.Member;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.EffectiveRate;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.RatePeriod;
import pe.edu.upc.fiadito.platform.shared.domain.model.valueobjects.Rounding;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Servicio de dominio: simula el cambio de una venta ya registrada antes de aplicarlo (ModificarVenta).
 * - Sin cuotas pagadas: todo se puede cambiar (producto y cantidad = capital, fecha de compra, modalidad, número de
 *   cuotas, periodo de gracia y tasa); se vuelve a validar como una venta nueva, sin contar la deuda de esta misma venta.
 * - Con cuotas pagadas: las pagadas no cambian; se pueden cambiar la tasa y el número de cuotas, y las pendientes se
 *   recalculan con el método francés sobre su saldo de capital. Capital, fecha, modalidad y gracia ya no se pueden cambiar.
 * - Una venta pagada no se modifica.
 */
public final class SaleModifier {

    private SaleModifier() {
    }

    /**
     * @param otherDebt capital pendiente del socio en sus otras ventas (sin esta)
     */
    public static SaleChangeSimulation simulate(CreditSale sale, SaleRequest request, Member member, Product product, BigDecimal otherDebt,
                                                LocalDate today) {
        if (sale.isPaid()) return invalid(sale, request, otherDebt, member, "La venta ya está pagada; no se puede modificar.");
        var paid = sale.getInstallments().stream().filter(Installment::isPaid).toList();
        if (paid.isEmpty()) {
            var plan = SaleSimulator.simulate(request, member, product, otherDebt, today);
            return new SaleChangeSimulation(plan, true, Set.of());
        }
        return partial(sale, request, member, otherDebt);
    }

    private static SaleChangeSimulation partial(CreditSale sale, SaleRequest request, Member member, BigDecimal otherDebt) {
        var errors = new ArrayList<String>();
        var lock = "Ya hay cuotas pagadas: ";
        if (request.productId() != null && !request.productId().equals(sale.getProductId()))
            errors.add(lock + "el producto ya no se puede cambiar.");
        if (request.quantity() != null && !request.quantity().equals(sale.getQuantity()))
            errors.add(lock + "la cantidad (capital) ya no se puede cambiar.");
        if (request.purchaseDateTime() != null && !request.purchaseDateTime().equals(sale.getPurchaseDateTime()))
            errors.add(lock + "la fecha de compra ya no se puede cambiar.");
        if (request.paymentMode() != null && request.paymentMode() != sale.getPaymentMode())
            errors.add(lock + "la modalidad ya no se puede cambiar.");
        if (request.grace() != sale.grace()) errors.add(lock + "el periodo de gracia ya no se puede cambiar.");
        var rateError = CreditPolicy.saleRateError(request.ratePeriod(), request.rateValue());
        if (rateError != null) errors.add(rateError);

        var kept = sale.getInstallments().stream().filter(Installment::isSettled)
                .sorted(Comparator.comparing(Installment::getNumber)).toList();
        var keptNumbers = new TreeSet<Integer>();
        kept.forEach(i -> keptNumbers.add(i.getNumber()));
        int lastKept = keptNumbers.isEmpty() ? 0 : keptNumbers.last();
        int count = request.installmentCount() == null ? 0 : request.installmentCount();
        int max = Math.min(member == null ? CreditPolicy.MAX_INSTALLMENTS : member.getMaxInstallments(), CreditPolicy.MAX_INSTALLMENTS);
        if (count <= lastKept || count > max)
            errors.add("Número de cuotas no permitido: de " + (lastKept + 1) + " a " + max + " (ya hay " + paidCount(sale) + " cuota(s) pagada(s)).");

        if (!errors.isEmpty()) return new SaleChangeSimulation(base(sale, errors, request, count, otherDebt, member), false, keptNumbers);

        var rate = new EffectiveRate(request.ratePeriod(), request.rateValue());
        var periodRate = rate.toPeriod(RatePeriod.TEQ);
        var allDates = InstallmentSchedule.dueDates(sale.getPaymentDate(), count);
        var positions = new ArrayList<Integer>();
        var dates = new ArrayList<LocalDate>();
        for (int k = 1; k <= count; k++) {
            if (keptNumbers.contains(k)) continue;
            positions.add(k);
            dates.add(allDates.get(k - 1));
        }
        var balance = sale.getInstallments().stream().filter(i -> !i.isSettled()).map(Installment::getAmortization)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var fresh = InstallmentSchedule.build(balance, periodRate, dates);
        var rows = new ArrayList<ScheduleRow>();
        kept.forEach(i -> rows.add(new ScheduleRow(i.getNumber(), i.getDueDate(), i.getOpeningBalance(), i.getInterest(), i.getAmortization(),
                i.getAmount(), i.getClosingBalance(), i.isGrace())));
        for (int k = 0; k < fresh.size(); k++) {
            var r = fresh.get(k);
            rows.add(new ScheduleRow(positions.get(k), r.dueDate(), r.openingBalance(), r.interest(), r.amortization(), r.amount(),
                    r.closingBalance(), false));
        }
        rows.sort(Comparator.comparing(ScheduleRow::number));
        var installment = fresh.getFirst().amount();
        var interest = rows.stream().map(ScheduleRow::interest).reduce(BigDecimal.ZERO, BigDecimal::add);
        var total = rows.stream().map(ScheduleRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        var plan = new SaleSimulation(List.of(), sale.getListPrice(), sale.getAmount(), sale.getPaymentMode(), count,
                PaymentCalendar.cutoffOf(sale.getPurchaseDateTime()), sale.getPaymentDate(), rate.period(), rate.value(), periodRate,
                rate.toAnnual(), installment, interest, total, rows, otherDebt, available(member, otherDebt), sale.grace());
        return new SaleChangeSimulation(plan, false, keptNumbers);
    }

    private static long paidCount(CreditSale sale) {
        return sale.getInstallments().stream().filter(Installment::isPaid).count();
    }

    private static SaleChangeSimulation invalid(CreditSale sale, SaleRequest request, BigDecimal otherDebt, Member member, String error) {
        return new SaleChangeSimulation(base(sale, List.of(error), request, sale.getInstallmentCount(), otherDebt, member), false, Set.of());
    }

    private static SaleSimulation base(CreditSale sale, List<String> errors, SaleRequest request, int count, BigDecimal otherDebt, Member member) {
        return new SaleSimulation(errors, sale.getListPrice(), sale.getAmount(), sale.getPaymentMode(), count,
                PaymentCalendar.cutoffOf(sale.getPurchaseDateTime()), sale.getPaymentDate(), request.ratePeriod(), request.rateValue(),
                null, null, null, null, null, List.of(), otherDebt, available(member, otherDebt), sale.grace());
    }

    private static BigDecimal available(Member member, BigDecimal otherDebt) {
        return member == null ? null : Rounding.money(member.getCreditLimit().subtract(otherDebt));
    }
}
