package bh.beyonmoney.cardsystem.staff;

/**
 * Why a card is closed and replaced. A lost, stolen or damaged card pays the fee, because the customer asks for the
 * replacement; only a fraud case (the card was used or flagged) is free. STOLEN is no longer offered in the forms
 * (lost and stolen are one case), and stays only so that older requests can still be read.
 */
public enum ReplaceReason {
    LOST("Lost", false),
    STOLEN("Stolen", false),
    DAMAGED("Damaged", false),
    FRAUD("Fraud", true);

    private final String label;
    private final boolean feeFree;

    ReplaceReason(String label, boolean feeFree) {
        this.label = label;
        this.feeFree = feeFree;
    }

    public String getLabel() { return label; }
    public boolean isFeeFree() { return feeFree; }
}
