package bh.beyonmoney.cardsystem.staff;

/** What the payment processor will do with a held payment. The simulator chooses it; a real processor would tell us. */
public enum ProcessorOutcome {
    RETURNS,
    NOT_RETURNED
}
