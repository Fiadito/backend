package pe.edu.upc.fiadito.platform.credit.domain.model.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.DebtStatus;
import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.ScheduleRow;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Entidad CUOTA: una cuota quincenal del plan de pagos de una venta (interés + amortización).
 * Las quincenas de gracia total se guardan con estado GRACIA y cuota 0.
 */
@Entity
@Table(name = "cuota", uniqueConstraints = @UniqueConstraint(name = "uk_cuota_venta_numero", columnNames = {"id_venta", "numero"}))
@Getter
@NoArgsConstructor
public class Installment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cuota")
    private Long id;

    @Column(name = "id_venta", nullable = false, insertable = false, updatable = false)
    private Long saleId;

    @Column(name = "numero", nullable = false)
    private Integer number;

    @Column(name = "fecha_vencimiento", nullable = false)
    private LocalDate dueDate;

    @Column(name = "saldo_inicial", nullable = false, precision = 10, scale = 2)
    private BigDecimal openingBalance;

    /** Interés compensatorio de la cuota: I = SI × TEQ. */
    @Column(name = "interes", nullable = false, precision = 10, scale = 2)
    private BigDecimal interest;

    @Column(name = "amortizacion", nullable = false, precision = 10, scale = 2)
    private BigDecimal amortization;

    @Column(name = "monto_cuota", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "saldo_final", nullable = false, precision = 10, scale = 2)
    private BigDecimal closingBalance;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "estado", nullable = false, length = 10)
    private DebtStatus status;

    public Installment(ScheduleRow row) {
        this.number = row.number();
        this.dueDate = row.dueDate();
        this.status = row.grace() ? DebtStatus.GRACIA : DebtStatus.PENDIENTE;
        reschedule(row);
    }

    /** Reprograma la cuota con una fila nueva del plan, incluida su fecha (ModificarVenta). */
    public void replan(ScheduleRow row) {
        this.dueDate = row.dueDate();
        reschedule(row);
    }

    /** Aplica los montos de una fila del plan (al crear la cuota o al recalcularla por cambio de tasa). */
    public void reschedule(ScheduleRow row) {
        if (row.grace() != isGrace()) this.status = row.grace() ? DebtStatus.GRACIA : DebtStatus.PENDIENTE;
        this.openingBalance = row.openingBalance();
        this.interest = row.interest();
        this.amortization = row.amortization();
        this.amount = row.amount();
        this.closingBalance = row.closingBalance();
    }

    public boolean isPaid() {
        return status == DebtStatus.PAGADA;
    }

    /** Quincena de gracia total: no se paga (cuota 0) y no es una obligación. */
    public boolean isGrace() {
        return status == DebtStatus.GRACIA;
    }

    /** Pagada o de gracia: no queda nada por pagar en esta cuota. */
    public boolean isSettled() {
        return isPaid() || isGrace();
    }

    /** Días de atraso a una fecha (0 si está pagada, es de gracia o aún no vence). */
    public int lateDaysOn(LocalDate today) {
        if (isSettled() || !dueDate.isBefore(today)) return 0;
        return (int) java.time.temporal.ChronoUnit.DAYS.between(dueDate, today);
    }

    public void markPaid() {
        this.status = DebtStatus.PAGADA;
    }

    /** PENDIENTE, PAGADA, GRACIA o EN_MORA (vencida y sin pagar) a una fecha. */
    public DebtStatus statusOn(LocalDate today) {
        if (isPaid()) return DebtStatus.PAGADA;
        if (isGrace()) return DebtStatus.GRACIA;
        return dueDate.isBefore(today) ? DebtStatus.EN_MORA : DebtStatus.PENDIENTE;
    }
}
