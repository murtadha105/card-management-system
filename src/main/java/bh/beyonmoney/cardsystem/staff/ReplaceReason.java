package bh.beyonmoney.cardsystem.staff;

/** Why a card is closed and replaced. Theft and fraud are free for the customer. */
public enum ReplaceReason {
    LOST("Lost", false),
    STOLEN("Stolen", true),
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
